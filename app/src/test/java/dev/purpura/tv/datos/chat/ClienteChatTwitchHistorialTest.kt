package dev.purpura.tv.datos.chat

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class ClienteChatTwitchHistorialTest {

    private lateinit var servidorIrc: MockWebServer
    private lateinit var servidorEmotes: MockWebServer
    private lateinit var servidorHistorial: MockWebServer
    private lateinit var http: OkHttpClient

    @Before
    fun preparar() {
        servidorIrc = MockWebServer().also { it.start() }
        servidorEmotes = MockWebServer().also { it.start() }
        servidorHistorial = MockWebServer().also { it.start() }
        servidorEmotes.dispatcher = object : mockwebserver3.Dispatcher() {
            override fun dispatch(request: mockwebserver3.RecordedRequest) =
                MockResponse(code = 404, body = "sin emotes")
        }
        http = OkHttpClient()
    }

    @After
    fun limpiar() {
        http.dispatcher.executorService.shutdown()
        http.connectionPool.evictAll()
        servidorIrc.close()
        servidorEmotes.close()
        servidorHistorial.close()
    }

    private val roomState = "@room-id=555 :tmi.twitch.tv ROOMSTATE #canalprueba"
    private val lineaViva =
        "@badge-info=;badges=;color=#0000FF;display-name=Vivo;emotes=;id=id-vivo-1;room-id=555;" +
            "tmi-sent-ts=1700000009000;user-id=99 :vivo!vivo@vivo.tmi.twitch.tv PRIVMSG #canalprueba :en directo"

    private fun encolarSocket(alAbrir: (WebSocket) -> Unit) {
        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) = alAbrir(webSocket)
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(code, reason)
                    }
                })
                .build(),
        )
    }

    private fun cliente(activado: () -> Boolean = { true }) = ClienteChatTwitch(
        cliente = http,
        credenciales = { null },
        emotes = ProveedorEmotes(
            cliente = http,
            urlBase7Tv = servidorEmotes.url("/7tv").toString(),
            urlBaseBttv = servidorEmotes.url("/bttv").toString(),
            urlBaseFfz = servidorEmotes.url("/ffz").toString(),
        ),
        historial = HistorialChat(
            cliente = http,
            activado = activado,
            urlBase = servidorHistorial.url("/api/v2/recent-messages").toString(),
        ),
        urlIrc = servidorIrc.url("/").toString().replaceFirst("http://", "ws://"),
    )

    private fun cuerpoHistorial(): String =
        checkNotNull(javaClass.classLoader.getResource("chat/historial.json")).readText()

    @Test
    fun lasDosEsperasDelHistorialComparteUnSoloLimite() = runTest(timeout = 20.seconds) {
        val emotes = CompletableDeferred<Unit>()
        val bits = CompletableDeferred<Unit>()

        ClienteChatTwitch.esperarPrimerosIntentos(emotes, bits)

        assertEquals(ClienteChatTwitch.ESPERA_MAX_EMOTES_HISTORIAL_MS, currentTime)
    }

    @Test
    fun entregaElHistorialComoEventoConMensajesHistoricos() = runTest(timeout = 20.seconds) {
        servidorHistorial.enqueue(MockResponse(code = 200, body = cuerpoHistorial()))
        encolarSocket { it.send(roomState) }

        val evento = cliente().mensajes("CanalPrueba").first { it is EventoChat.Historial } as EventoChat.Historial

        assertEquals(listOf("id-hist-1", "id-hist-2"), evento.mensajes.map { it.id })
        assertTrue(evento.mensajes.all { it.esHistorico })
        val peticion = servidorHistorial.takeRequest(5, TimeUnit.SECONDS)
        assertNotNull(peticion)
        assertEquals("/api/v2/recent-messages/canalprueba", peticion!!.url.encodedPath)
    }

    @Test
    fun siElHistorialFallaEmiteHistorialVacioYElChatSigueEnDirecto() = runTest(timeout = 20.seconds) {
        servidorHistorial.enqueue(MockResponse(code = 500, body = "fallo"))
        encolarSocket { it.send(roomState); it.send(lineaViva) }

        val eventos = cliente().mensajes("canalprueba")
            .transformWhile { emit(it); !(it is EventoChat.Mensaje) }
            .toList()
        val historial = eventos.filterIsInstance<EventoChat.Historial>().firstOrNull()

        assertEquals(EventoChat.Conectando, eventos.first())
        val mensaje = eventos.last() as EventoChat.Mensaje
        assertEquals("id-vivo-1", mensaje.mensaje.id)
        assertFalse(mensaje.mensaje.esHistorico)
        assertTrue(historial == null || historial.mensajes.isEmpty())
    }

    @Test
    fun siElHistorialFallaSeEmiteHistorialVacio() = runTest(timeout = 20.seconds) {
        servidorHistorial.enqueue(MockResponse(code = 500, body = "fallo"))
        encolarSocket { it.send(roomState) }

        val evento = cliente().mensajes("canalprueba").first { it is EventoChat.Historial } as EventoChat.Historial

        assertTrue(evento.mensajes.isEmpty())
    }

    @Test
    fun canalSinMensajesEmiteHistorialVacio() = runTest(timeout = 20.seconds) {
        servidorHistorial.enqueue(MockResponse(code = 200, body = """{"messages":[],"error":null}"""))
        encolarSocket { it.send(roomState) }

        val evento = cliente().mensajes("canalprueba").first { it is EventoChat.Historial } as EventoChat.Historial

        assertTrue(evento.mensajes.isEmpty())
    }

    @Test
    fun noRepiteLaPeticionAlReconectar() = runTest(timeout = 20.seconds) {
        servidorHistorial.enqueue(MockResponse(code = 200, body = cuerpoHistorial()))
        encolarSocket { it.send(roomState); it.close(1000, "fin") }
        encolarSocket { it.send(roomState) }

        // El historial se pide en paralelo: se espera a verlo para no cortar el flujo antes de que
        // la petición llegue al servidor (con el equipo cargado el segundo Conectado llega antes).
        var conectados = 0
        var historialVisto = false
        val eventos = cliente().mensajes("canalprueba")
            .transformWhile {
                emit(it)
                if (it == EventoChat.Conectado) conectados++
                if (it is EventoChat.Historial) historialVisto = true
                conectados < 2 || !historialVisto
            }
            .toList()

        assertEquals(2, eventos.count { it == EventoChat.Conectado })
        assertNotNull(servidorHistorial.takeRequest(5, TimeUnit.SECONDS))
        assertEquals(1, servidorHistorial.requestCount)
    }

    @Test
    fun conPreferenciaApagadaNoHayPeticionPeroSiHistorialVacio() = runTest(timeout = 20.seconds) {
        encolarSocket { it.send(roomState) }

        val evento = cliente(activado = { false }).mensajes("canalprueba")
            .first { it is EventoChat.Historial } as EventoChat.Historial

        assertTrue(evento.mensajes.isEmpty())
        assertEquals(0, servidorHistorial.requestCount)
    }

    @Test
    fun historialIncluyeAvisosUserNoticeComoHistoricosYConservaParametrosUrl() = runTest(timeout = 20.seconds) {
        val cuerpoConAviso = """
            {
              "messages": [
                "@badges=;color=#FF0000;display-name=UsuarioUno;emotes=;id=id-hist-1;room-id=555;tmi-sent-ts=1700000000000 :usuariouno!usuariouno@usuariouno.tmi.twitch.tv PRIVMSG #canalprueba :hola",
                "@badges=moderator/1;color=#00FF00;display-name=Mod;emotes=;id=id-aviso-1;login=mod;msg-id=announcement;msg-param-color=BLUE;tmi-sent-ts=1700000001000 :tmi.twitch.tv USERNOTICE #canalprueba :Bienvenidos al directo",
                "@room-id=555;tmi-sent-ts=1700000002000 :tmi.twitch.tv CLEARCHAT #canalprueba :usuariotres"
              ],
              "error": null
            }
        """.trimIndent()
        servidorHistorial.enqueue(MockResponse(code = 200, body = cuerpoConAviso))
        encolarSocket { it.send(roomState) }

        val evento = cliente().mensajes("canalprueba").first { it is EventoChat.Historial } as EventoChat.Historial

        assertEquals(listOf("id-hist-1", "id-aviso-1"), evento.mensajes.map { it.id })
        assertTrue(evento.mensajes.all { it.esHistorico })
        assertEquals(AvisoChat.Anuncio(ColorAnuncio.AZUL), evento.mensajes[1].aviso)
        assertEquals(listOf(Segmento.Texto("Bienvenidos al directo")), evento.mensajes[1].segmentos)

        val peticion = servidorHistorial.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("/api/v2/recent-messages/canalprueba", peticion.url.encodedPath)
        assertEquals("80", peticion.url.queryParameter("limit"))
        assertEquals("true", peticion.url.queryParameter("hide_moderated_messages"))
        assertEquals("true", peticion.url.queryParameter("hide_moderation_messages"))
    }
}
