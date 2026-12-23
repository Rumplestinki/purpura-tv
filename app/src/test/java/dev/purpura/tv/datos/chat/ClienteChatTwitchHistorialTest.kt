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
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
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

    private fun cliente(
        activado: () -> Boolean = { true },
        ahoraMs: () -> Long = { 0L },
    ) = ClienteChatTwitch(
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
            ahoraMs = ahoraMs,
        ),
        urlIrc = servidorIrc.url("/").toString().replaceFirst("http://", "ws://"),
        esperaTrasCorteMs = 0L,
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

    private val historialConRegaloMultiple = """
        {"messages":["@id=mg-1;login=generoso;display-name=Generoso;msg-id=submysterygift;msg-param-community-gift-id=g1;msg-param-mass-gift-count=50;msg-param-sub-plan=1000;tmi-sent-ts=1700000001000 :tmi.twitch.tv USERNOTICE #canalprueba"],"error":null}
    """.trimIndent()

    private fun regaloVivo(id: String) =
        "@id=$id;login=generoso;display-name=Generoso;msg-id=subgift;msg-param-community-gift-id=g1;" +
            "msg-param-recipient-display-name=Persona;msg-param-sub-plan=1000;tmi-sent-ts=1700000002000 " +
            ":tmi.twitch.tv USERNOTICE #canalprueba"

    @Test
    fun unRegaloEnVivoDeUnGrupoVistoEnElHistorialNoSeRepite() = runTest(timeout = 20.seconds) {
        servidorHistorial.enqueue(MockResponse(code = 200, body = historialConRegaloMultiple))
        val socket = AtomicReference<WebSocket>()
        encolarSocket { socket.set(it); it.send(roomState) }

        val eventos = cliente().mensajes("canalprueba")
            .transformWhile {
                emit(it)
                if (it is EventoChat.Historial) {
                    socket.get().send(regaloVivo("sg-1"))
                    socket.get().send(lineaViva)
                }
                it !is EventoChat.Mensaje
            }
            .toList()

        assertEquals(
            listOf("mg-1"),
            eventos.filterIsInstance<EventoChat.Historial>().single().mensajes.map { it.id },
        )
        assertEquals("id-vivo-1", (eventos.last() as EventoChat.Mensaje).mensaje.id)
    }

    @Test
    fun losGruposDelHistorialCuentanAntesDeQueLleguenLosEmotes() = runTest(timeout = 20.seconds) {
        servidorHistorial.enqueue(MockResponse(code = 200, body = historialConRegaloMultiple))
        val socket = AtomicReference<WebSocket>()
        var pareja = 0
        fun enviarRegaloYMarca() {
            pareja++
            socket.get().send(regaloVivo("sg-$pareja"))
            socket.get().send(lineaViva.replace("id-vivo-1", "marca-$pareja"))
        }
        // Sin ROOMSTATE no hay emotes del canal: el historial espera su límite antes de salir
        encolarSocket { socket.set(it) }

        var ultimoRegalo = ""
        val suprimidoAntesDelHistorial = cliente().mensajes("canalprueba")
            .transformWhile { evento ->
                val id = (evento as? EventoChat.Mensaje)?.mensaje?.id.orEmpty()
                when {
                    evento == EventoChat.Conectado -> {
                        while (socket.get() == null) Thread.sleep(5)
                        enviarRegaloYMarca()
                    }
                    evento is EventoChat.Historial -> emit(false)
                    id.startsWith("sg-") -> ultimoRegalo = id
                    id.startsWith("marca-") -> if (ultimoRegalo == "sg-$pareja") {
                        Thread.sleep(20)
                        enviarRegaloYMarca()
                    } else {
                        emit(true)
                    }
                }
                true
            }
            .first()

        assertTrue("Los regalos siguieron saliendo hasta que llegó el historial", suprimidoAntesDelHistorial)
    }

    private fun linea(id: String, hora: Long, extra: String = "") =
        "@id=$id;display-name=Ana;${extra}tmi-sent-ts=$hora :ana!ana@ana.tmi.twitch.tv PRIVMSG #canalprueba :texto $id"

    private fun cuerpo(vararg lineas: String) =
        lineas.joinToString(prefix = """{"messages":[""", postfix = """],"error":null}""") { "\"$it\"" }

    @Test
    fun alReconectarRecuperaLoQueSeDijoDuranteElCorte() = runTest(timeout = 20.seconds) {
        val reloj = AtomicLong(0L)
        servidorHistorial.enqueue(MockResponse(code = 200, body = cuerpo()))
        servidorHistorial.enqueue(
            MockResponse(code = 200, body = cuerpo(linea("m1", 1L), linea("m2", 2L), linea("m3", 3L, "rm-deleted=1;"))),
        )
        val primerSocket = AtomicReference<WebSocket>()
        encolarSocket { primerSocket.set(it); it.send(roomState); it.send(linea("m1", 1L)) }
        encolarSocket { it.send(roomState) }

        var historialVisto = false
        var mensajeVisto = false
        val eventos = cliente(ahoraMs = reloj::get).mensajes("canalprueba")
            .transformWhile {
                emit(it)
                if (it is EventoChat.Historial) historialVisto = true
                if (it is EventoChat.Mensaje) mensajeVisto = true
                if (historialVisto && mensajeVisto) {
                    reloj.set(HistorialChat.INTERVALO_MINIMO_MS)
                    primerSocket.get().close(1000, "corte")
                }
                it !is EventoChat.Recuperados
            }
            .toList()

        val recuperados = eventos.last() as EventoChat.Recuperados
        assertEquals(listOf("m1", "m2"), recuperados.mensajes.map { it.id })
        assertEquals(setOf("m3"), recuperados.idsBorrados)
        assertEquals(2, servidorHistorial.requestCount)
        assertEquals(1, eventos.count { it is EventoChat.Historial })
    }

    @Test
    fun conElInterruptorApagadoTampocoPideAlReconectar() = runTest(timeout = 20.seconds) {
        encolarSocket { it.send(roomState); it.close(1000, "fin") }
        encolarSocket { it.send(roomState); it.send(lineaViva) }

        val eventos = cliente(activado = { false }).mensajes("canalprueba")
            .transformWhile { emit(it); it !is EventoChat.Mensaje }
            .toList()

        assertEquals(2, eventos.count { it == EventoChat.Conectado })
        assertTrue(eventos.none { it is EventoChat.Recuperados })
        assertEquals(0, servidorHistorial.requestCount)
    }
}
