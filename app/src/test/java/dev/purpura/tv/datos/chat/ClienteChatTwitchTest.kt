package dev.purpura.tv.datos.chat

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class ClienteChatTwitchTest {

    private lateinit var servidorIrc: MockWebServer
    private lateinit var servidorEmotes: MockWebServer
    private lateinit var clienteHttp: OkHttpClient

    @Before
    fun preparar() {
        servidorIrc = MockWebServer()
        servidorIrc.start()
        servidorEmotes = MockWebServer()
        servidorEmotes.start()
        servidorEmotes.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse(code = 404, body = "sin emotes")
        }
        clienteHttp = OkHttpClient()
    }

    @After
    fun limpiar() {
        clienteHttp.dispatcher.executorService.shutdown()
        clienteHttp.connectionPool.evictAll()
        servidorIrc.close()
        servidorEmotes.close()
    }

    private open class ListenerServidorBase : WebSocketListener() {
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(code, reason)
        }
    }

    private fun crearProveedorEmotes(): ProveedorEmotes = ProveedorEmotes(
        cliente = clienteHttp,
        urlBase7Tv = servidorEmotes.url("/7tv").toString(),
        urlBaseBttv = servidorEmotes.url("/bttv").toString(),
        urlBaseFfz = servidorEmotes.url("/ffz").toString(),
    )

    private fun urlWsIrc(): String = servidorIrc.url("/").toString().replaceFirst("http://", "ws://")

    private fun TestScope.esperarHasta(
        timeoutMs: Long = 5_000L,
        condicion: () -> Boolean,
    ) {
        val limite = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (!condicion() && System.nanoTime() < limite) {
            runCurrent()
            if (!condicion()) {
                Thread.sleep(10)
            }
        }
        runCurrent()
        assertTrue("Se agotó el tiempo esperando la condición en el test", condicion())
    }

    private inner class ProveedorEmotesControlado(
        dispatcherIo: CoroutineDispatcher,
        private val alCargarCanal: suspend (String, MutableMap<String, Segmento.Emote>) -> Unit,
    ) : ProveedorEmotes(
        cliente = clienteHttp,
        urlBase7Tv = servidorEmotes.url("/7tv").toString(),
        urlBaseBttv = servidorEmotes.url("/bttv").toString(),
        urlBaseFfz = servidorEmotes.url("/ffz").toString(),
        dispatcherIo = dispatcherIo,
    ) {
        private val emotesCanal = ConcurrentHashMap<String, Segmento.Emote>()

        override suspend fun cargarGlobales() = Unit

        override suspend fun cargarCanal(idCanal: String) {
            alCargarCanal(idCanal, emotesCanal)
        }

        override fun buscar(nombre: String): Segmento.Emote? = emotesCanal[nombre]
    }

    @Test
    fun enviaCapPassNickJoinEnOrdenConCredenciales() = runTest(timeout = 10.seconds) {
        val recibidos = CopyOnWriteArrayList<String>()
        val handshakeCompleto = CountDownLatch(4)

        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        recibidos.add(text)
                        handshakeCompleto.countDown()
                    }
                })
                .build(),
        )

        val creds = CredencialesChat(login = "MiUsuario", accessToken = "secreto-token-123")
        assertFalse(creds.toString().contains("secreto-token-123"))

        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { creds },
            emotes = crearProveedorEmotes(),
            urlIrc = urlWsIrc(),
        )

        val eventos = cliente.mensajes("Ibai").take(2).toList()

        assertEquals(listOf(EventoChat.Conectando, EventoChat.Conectado), eventos)
        assertTrue("El servidor debe recibir los 4 comandos del handshake", handshakeCompleto.await(5, TimeUnit.SECONDS))
        assertEquals(
            listOf(
                "CAP REQ :twitch.tv/tags twitch.tv/commands",
                "PASS oauth:secreto-token-123",
                "NICK miusuario",
                "JOIN #ibai",
            ),
            recibidos.toList(),
        )
    }

    @Test
    fun enviaCapNickJustinfanYJoinSinPassEnModoAnonimo() = runTest(timeout = 10.seconds) {
        val recibidos = CopyOnWriteArrayList<String>()
        val handshakeCompleto = CountDownLatch(3)

        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        recibidos.add(text)
                        handshakeCompleto.countDown()
                    }
                })
                .build(),
        )

        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = crearProveedorEmotes(),
            urlIrc = urlWsIrc(),
            generadorAnonimo = { 54321 },
        )

        val eventos = cliente.mensajes("#IlloJuan").take(2).toList()

        assertEquals(listOf(EventoChat.Conectando, EventoChat.Conectado), eventos)
        assertTrue("El servidor debe recibir 3 comandos en modo anónimo", handshakeCompleto.await(5, TimeUnit.SECONDS))
        assertEquals(
            listOf(
                "CAP REQ :twitch.tv/tags twitch.tv/commands",
                "NICK justinfan54321",
                "JOIN #illojuan",
            ),
            recibidos.toList(),
        )
        assertTrue(recibidos.none { it.startsWith("PASS") })
    }

    @Test
    fun respondePingConPongPreservandoPayload() = runTest(timeout = 10.seconds) {
        val pongRecibido = CountDownLatch(1)
        val mensajesServidor = CopyOnWriteArrayList<String>()

        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        webSocket.send("PING :tmi.twitch.tv\r\n")
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        mensajesServidor.add(text)
                        if (text == "PONG :tmi.twitch.tv") {
                            pongRecibido.countDown()
                        }
                    }
                })
                .build(),
        )

        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = crearProveedorEmotes(),
            urlIrc = urlWsIrc(),
        )

        val trabajo = launch {
            cliente.mensajes("ibai").collect {}
        }
        runCurrent()

        assertTrue("Debe responder PONG :tmi.twitch.tv", pongRecibido.await(5, TimeUnit.SECONDS))
        assertTrue(mensajesServidor.contains("PONG :tmi.twitch.tv"))
        trabajo.cancel()
        trabajo.join()
    }

    @Test
    fun emiteConectandoConectadoMensajeConEmotesYBorradoEnClearMsgYClearChat() = runTest(timeout = 10.seconds) {
        val emotesCanalCargados = CountDownLatch(1)
        servidorEmotes.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.url.encodedPath) {
                    "/7tv/users/twitch/777" -> {
                        emotesCanalCargados.countDown()
                        MockResponse(
                            code = 200,
                            body = """{"emote_set":{"emotes":[{"id":"emote-7tv-id","name":"KEKW"}]}}""",
                        )
                    }
                    else -> MockResponse(code = 404, body = "")
                }
            }
        }

        val proveedor = crearProveedorEmotes()
        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "JOIN #canal") {
                            webSocket.send("@room-id=777 :tmi.twitch.tv ROOMSTATE #canal\r\n")
                            // Esperar a que el proveedor termine de publicar el emote del canal
                            emotesCanalCargados.await(3, TimeUnit.SECONDS)
                            var intentos = 0
                            while (proveedor.buscar("KEKW") == null && intentos < 100) {
                                Thread.sleep(20)
                                intentos++
                            }
                            webSocket.send(
                                "@id=m1;display-name=Tester;color=#9146FF;badges=moderator/1;emotes=25:5-9 :tester!tester@tester.tmi.twitch.tv PRIVMSG #canal :Hola Kappa KEKW\r\n",
                            )
                            webSocket.send(
                                "@login=spam;target-msg-id=m1 :tmi.twitch.tv CLEARMSG #canal :Hola Kappa KEKW\r\n",
                            )
                            webSocket.send(
                                "@room-id=777 :tmi.twitch.tv CLEARCHAT #canal :spam\r\n",
                            )
                        }
                    }
                })
                .build(),
        )

        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = proveedor,
            urlIrc = urlWsIrc(),
        )

        val eventos = cliente.mensajes("canal").take(5).toList()

        assertEquals(EventoChat.Conectando, eventos[0])
        assertEquals(EventoChat.Conectado, eventos[1])

        val eventoMensaje = eventos[2] as EventoChat.Mensaje
        assertEquals("m1", eventoMensaje.mensaje.id)
        assertEquals("Tester", eventoMensaje.mensaje.usuario)
        assertEquals(0xFF9146FF.toInt(), eventoMensaje.mensaje.colorUsuario)
        assertEquals(listOf("moderator/1"), eventoMensaje.mensaje.insignias)
        assertEquals(
            listOf(
                Segmento.Texto("Hola "),
                Segmento.Emote(
                    nombre = "Kappa",
                    url = "https://static-cdn.jtvnw.net/emoticons/v2/25/default/dark/2.0",
                    origen = OrigenEmote.TWITCH,
                ),
                Segmento.Texto(" "),
                Segmento.Emote(
                    nombre = "KEKW",
                    url = "https://cdn.7tv.app/emote/emote-7tv-id/2x.webp",
                    origen = OrigenEmote.SEVEN_TV,
                ),
            ),
            eventoMensaje.mensaje.segmentos,
        )

        assertEquals(EventoChat.Borrado(idMensaje = "m1", usuario = "spam"), eventos[3])
        assertEquals(EventoChat.Borrado(idMensaje = null, usuario = "spam"), eventos[4])
    }

    @Test
    fun reconnectAplicaBackoffExponencialHasta30sYReiniciaTrasReconectarBien() = runTest(timeout = 15.seconds) {
        // 1. Conexión inicial que recibe RECONNECT -> backoff 1_000L
        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "JOIN #canal") {
                            webSocket.send(":tmi.twitch.tv RECONNECT\r\n")
                        }
                    }
                })
                .build(),
        )
        // 2..7. Seis fallos consecutivos -> 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L
        repeat(6) {
            servidorIrc.enqueue(MockResponse(code = 503, body = "Service Unavailable"))
        }
        // 8. Reconexión exitosa (reinicia backoff a 1_000L) seguida de RECONNECT -> 1_000L
        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "JOIN #canal") {
                            webSocket.send(":tmi.twitch.tv RECONNECT\r\n")
                        }
                    }
                })
                .build(),
        )

        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = crearProveedorEmotes(),
            urlIrc = urlWsIrc(),
        )

        val eventos = mutableListOf<EventoChat>()
        val desconexiones = mutableListOf<Long>()
        val trabajo = launch {
            cliente.mensajes("canal").collect { evento ->
                eventos.add(evento)
                if (evento is EventoChat.Desconectado) {
                    desconexiones.add(evento.reintentoEnMs)
                    if (desconexiones.size == 8) {
                        cancel()
                    }
                }
            }
        }
        trabajo.join()

        assertEquals(
            listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L, 1_000L),
            desconexiones,
        )
        // Se reconectó 2 veces con éxito (inicial + tras los 6 fallos)
        assertEquals(2, eventos.count { it == EventoChat.Conectado })
        // El tiempo virtual avanzó 1+2+4+8+16+30+30 = 91_000 ms instantáneamente
        assertEquals(91_000L, currentTime)
    }

    @Test
    fun cancelarLaColeccionDelFlowCierraElWebSocketSinReintentar() = runTest(timeout = 10.seconds) {
        val socketCerradoEnServidor = CountDownLatch(1)
        val conectadoEnServidor = CountDownLatch(1)

        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        conectadoEnServidor.countDown()
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(code, reason)
                        socketCerradoEnServidor.countDown()
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        socketCerradoEnServidor.countDown()
                    }
                })
                .build(),
        )

        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = crearProveedorEmotes(),
            urlIrc = urlWsIrc(),
        )

        val eventos = cliente.mensajes("canal").take(2).toList()

        assertEquals(listOf(EventoChat.Conectando, EventoChat.Conectado), eventos)
        assertTrue(conectadoEnServidor.await(5, TimeUnit.SECONDS))
        assertTrue("El WebSocket debe cerrarse al cancelar el Flow", socketCerradoEnServidor.await(5, TimeUnit.SECONDS))
        assertEquals(1, servidorIrc.requestCount)
    }

    @Test
    fun noticeAutenticacionFallidaCambiaASiguienteConexionAnonima() = runTest(timeout = 10.seconds) {
        val recibidosPrimera = CopyOnWriteArrayList<String>()
        val recibidosSegunda = CopyOnWriteArrayList<String>()
        val segundaLista = CountDownLatch(3)

        // 1. Primera conexión: recibe credenciales y responde con NOTICE de autenticación fallida
        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        recibidosPrimera.add(text)
                        if (text.startsWith("JOIN ")) {
                            webSocket.send(":tmi.twitch.tv NOTICE * :Login authentication failed\r\n")
                        }
                    }
                })
                .build(),
        )
        // 2. Segunda conexión: debe entrar en modo anónimo (sin PASS y con justinfan)
        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        recibidosSegunda.add(text)
                        segundaLista.countDown()
                    }
                })
                .build(),
        )

        var llamadasCredenciales = 0
        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = {
                llamadasCredenciales++
                CredencialesChat(login = "UsuarioExp", accessToken = "token-invalido")
            },
            emotes = crearProveedorEmotes(),
            urlIrc = urlWsIrc(),
            generadorAnonimo = { 54321 },
        )

        val eventos = cliente.mensajes("canal").take(4).toList()

        assertEquals(
            listOf(
                EventoChat.Conectando,
                EventoChat.Conectado,
                EventoChat.Conectando,
                EventoChat.Conectado,
            ),
            eventos,
        )
        assertTrue("La segunda conexión debe completar el handshake anónimo", segundaLista.await(5, TimeUnit.SECONDS))
        assertEquals(1, llamadasCredenciales)
        assertTrue(recibidosPrimera.contains("PASS oauth:token-invalido"))
        assertEquals(
            listOf(
                "CAP REQ :twitch.tv/tags twitch.tv/commands",
                "NICK justinfan54321",
                "JOIN #canal",
            ),
            recibidosSegunda.toList(),
        )
        assertTrue(recibidosSegunda.none { it.startsWith("PASS") })
    }

    @Test
    fun mensajeQueLlegaDuranteLaCargaDeEmotesSaleConSuEmote() = runTest(timeout = 10.seconds) {
        val dispatcherPrueba = StandardTestDispatcher(testScheduler)
        val emoteCanal = Segmento.Emote(
            nombre = "KEKW",
            url = "https://cdn.7tv.app/emote/emote-canal/2x.webp",
            origen = OrigenEmote.SEVEN_TV,
        )
        val proveedor = ProveedorEmotesControlado(dispatcherPrueba) { _, mapa ->
            delay(1_000L)
            mapa[emoteCanal.nombre] = emoteCanal
        }

        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "JOIN #canal") {
                            webSocket.send("@room-id=777 :tmi.twitch.tv ROOMSTATE #canal\r\n")
                            webSocket.send(
                                "@id=m1;display-name=Tester :tester!tester@tester.tmi.twitch.tv PRIVMSG #canal :Hola KEKW\r\n",
                            )
                        }
                    }
                })
                .build(),
        )

        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = proveedor,
            urlIrc = urlWsIrc(),
            dispatcherIo = dispatcherPrueba,
        )

        val eventos = cliente.mensajes("canal").take(3).toList()

        val mensaje = (eventos[2] as EventoChat.Mensaje).mensaje
        assertEquals(
            listOf(Segmento.Texto("Hola "), emoteCanal),
            mensaje.segmentos,
        )
        assertEquals(1_000L, currentTime)
    }

    @Test
    fun siLaCargaDeEmotesTardaMasDe2500MsLosMensajesSalenEnOrdenYLaCargaContinuaPorDetras() = runTest(timeout = 10.seconds) {
        val dispatcherPrueba = StandardTestDispatcher(testScheduler)
        val emoteCanal = Segmento.Emote(
            nombre = "KEKW",
            url = "https://cdn.7tv.app/emote/emote-lento/2x.webp",
            origen = OrigenEmote.SEVEN_TV,
        )
        val cargaIniciada = CountDownLatch(1)
        val pongRecibido = CountDownLatch(1)
        val socketServidor = AtomicReference<WebSocket?>()

        val proveedor = ProveedorEmotesControlado(dispatcherPrueba) { _, mapa ->
            cargaIniciada.countDown()
            delay(5_000L)
            mapa[emoteCanal.nombre] = emoteCanal
        }

        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "JOIN #canal") {
                            socketServidor.set(webSocket)
                            webSocket.send("@room-id=777 :tmi.twitch.tv ROOMSTATE #canal\r\n")
                            webSocket.send("@id=m1;display-name=U1 :u1!u1@u1.tmi.twitch.tv PRIVMSG #canal :primero\r\n")
                            webSocket.send("@id=m2;display-name=U2 :u2!u2@u2.tmi.twitch.tv PRIVMSG #canal :segundo\r\n")
                            webSocket.send("@id=m3;display-name=U3 :u3!u3@u3.tmi.twitch.tv PRIVMSG #canal :tercero\r\n")
                        } else if (text == "PONG :vivo") {
                            pongRecibido.countDown()
                        }
                    }
                })
                .build(),
        )

        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = proveedor,
            urlIrc = urlWsIrc(),
            dispatcherIo = dispatcherPrueba,
        )

        val mensajes = CopyOnWriteArrayList<MensajeChat>()
        val trabajo = launch {
            cliente.mensajes("canal").collect { evento ->
                if (evento is EventoChat.Mensaje) {
                    mensajes.add(evento.mensaje)
                }
            }
        }

        esperarHasta { cargaIniciada.count == 0L }

        // Mientras espera los emotes, PING sigue respondiendo PONG de inmediato
        socketServidor.get()?.send("PING :vivo\r\n")
        assertTrue("El PONG debe enviarse sin esperar a los emotes", pongRecibido.await(5, TimeUnit.SECONDS))

        // Antes de los 2.5 s los mensajes aún esperan
        advanceTimeBy(2_499L)
        runCurrent()
        assertTrue("Los mensajes no deben salir antes del límite de 2.5 s", mensajes.isEmpty())

        // Al cumplir 2.5 s los mensajes salen sin perderse y en orden
        advanceTimeBy(1L)
        esperarHasta { mensajes.size == 3 }
        assertEquals(listOf("m1", "m2", "m3"), mensajes.map { it.id })
        assertEquals(2_500L, currentTime)

        // La carga continúa por detrás y termina a los 5 s
        advanceTimeBy(2_500L)
        runCurrent()
        socketServidor.get()?.send("@id=m4;display-name=U4 :u4!u4@u4.tmi.twitch.tv PRIVMSG #canal :ahora KEKW\r\n")
        esperarHasta { mensajes.size == 4 }
        assertEquals(
            listOf(Segmento.Texto("ahora "), emoteCanal),
            mensajes[3].segmentos,
        )

        trabajo.cancel()
        trabajo.join()
    }
}
