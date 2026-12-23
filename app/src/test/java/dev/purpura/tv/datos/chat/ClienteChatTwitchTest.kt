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
import java.util.concurrent.atomic.AtomicInteger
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

        override suspend fun cargarGlobales() = ResultadoCargaEmotes(huboFalloPasajero = false)

        override suspend fun cargarCanal(idCanal: String): ResultadoCargaEmotes {
            alCargarCanal(idCanal, emotesCanal)
            return ResultadoCargaEmotes(huboFalloPasajero = false)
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

    @Test
    fun falloPasajeroReintentaComoMuchoDosVecesALos10sY60sYLuegoPara() = runTest(timeout = 10.seconds) {
        val dispatcherPrueba = StandardTestDispatcher(testScheduler)
        val intentos7Tv = AtomicInteger(0)

        servidorEmotes.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.url.encodedPath) {
                    "/7tv/users/twitch/777" -> {
                        intentos7Tv.incrementAndGet()
                        MockResponse(code = 503, body = "Service Unavailable")
                    }
                    else -> MockResponse(code = 404, body = "")
                }
            }
        }

        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "JOIN #canal") {
                            webSocket.send("@room-id=777 :tmi.twitch.tv ROOMSTATE #canal\r\n")
                        }
                    }
                })
                .build(),
        )

        val proveedor = ProveedorEmotes(
            cliente = clienteHttp,
            urlBase7Tv = servidorEmotes.url("/7tv").toString(),
            urlBaseBttv = servidorEmotes.url("/bttv").toString(),
            urlBaseFfz = servidorEmotes.url("/ffz").toString(),
            dispatcherIo = dispatcherPrueba,
        )
        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = proveedor,
            urlIrc = urlWsIrc(),
            dispatcherIo = dispatcherPrueba,
        )

        val trabajo = launch {
            cliente.mensajes("canal").collect {}
        }

        esperarHasta { intentos7Tv.get() == 1 }
        assertEquals(0L, currentTime)

        advanceTimeBy(9_999L)
        runCurrent()
        assertEquals(1, intentos7Tv.get())

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(2, intentos7Tv.get())
        assertEquals(10_000L, currentTime)

        advanceTimeBy(59_999L)
        runCurrent()
        assertEquals(2, intentos7Tv.get())

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(3, intentos7Tv.get())
        assertEquals(70_000L, currentTime)

        advanceTimeBy(300_000L)
        runCurrent()
        assertEquals(3, intentos7Tv.get())

        trabajo.cancel()
        trabajo.join()
    }

    @Test
    fun error404EnEmotesNoSeReintenta() = runTest(timeout = 10.seconds) {
        val dispatcherPrueba = StandardTestDispatcher(testScheduler)
        val intentosCanal = AtomicInteger(0)
        val socketServidor = AtomicReference<WebSocket?>()

        servidorEmotes.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.url.encodedPath.contains("/777")) {
                    intentosCanal.incrementAndGet()
                }
                return MockResponse(code = 404, body = "")
            }
        }

        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "JOIN #canal") {
                            socketServidor.set(webSocket)
                            webSocket.send("@room-id=777 :tmi.twitch.tv ROOMSTATE #canal\r\n")
                        }
                    }
                })
                .build(),
        )

        val proveedor = ProveedorEmotes(
            cliente = clienteHttp,
            urlBase7Tv = servidorEmotes.url("/7tv").toString(),
            urlBaseBttv = servidorEmotes.url("/bttv").toString(),
            urlBaseFfz = servidorEmotes.url("/ffz").toString(),
            dispatcherIo = dispatcherPrueba,
        )
        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = proveedor,
            urlIrc = urlWsIrc(),
            dispatcherIo = dispatcherPrueba,
        )

        val trabajo = launch {
            cliente.mensajes("canal").collect {}
        }

        esperarHasta { intentosCanal.get() == 3 }

        advanceTimeBy(300_000L)
        runCurrent()
        assertEquals(3, intentosCanal.get())

        // Un ROOMSTATE adicional del mismo canal ya cargado tampoco vuelve a pedirlos
        socketServidor.get()?.send("@room-id=777 :tmi.twitch.tv ROOMSTATE #canal\r\n")
        advanceTimeBy(10_000L)
        runCurrent()
        assertEquals(3, intentosCanal.get())

        trabajo.cancel()
        trabajo.join()
    }

    @Test
    fun reintentoFallidoNoBorraLoCargadoYReintentaConNuevoRoomStateYAlReconectar() = runTest(timeout = 10.seconds) {
        val dispatcherPrueba = StandardTestDispatcher(testScheduler)
        val intentosBttv = AtomicInteger(0)
        val socketPrimera = AtomicReference<WebSocket?>()
        val socketSegunda = AtomicReference<WebSocket?>()

        servidorEmotes.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.url.encodedPath) {
                    "/7tv/users/twitch/777" -> {
                        // Solo el primer intento devuelve 200; los reintentos fallan con 500
                        if (intentosBttv.get() == 0) {
                            MockResponse(
                                code = 200,
                                body = """{"emote_set":{"emotes":[{"id":"id-kekw","name":"KEKW"}]}}""",
                            )
                        } else {
                            MockResponse(code = 500, body = "error")
                        }
                    }
                    "/bttv/users/twitch/777" -> {
                        val n = intentosBttv.incrementAndGet()
                        // Intentos 1..4 fallan con 429/500; el intento 5 (tras reconectar) devuelve 200
                        if (n < 5) {
                            MockResponse(code = if (n == 1) 429 else 500, body = "fallo")
                        } else {
                            MockResponse(
                                code = 200,
                                body = """{"channelEmotes":[{"id":"id-pepega","code":"Pepega"}],"sharedEmotes":[]}""",
                            )
                        }
                    }
                    else -> MockResponse(code = 404, body = "")
                }
            }
        }

        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "JOIN #canal") {
                            socketPrimera.set(webSocket)
                            webSocket.send("@room-id=777 :tmi.twitch.tv ROOMSTATE #canal\r\n")
                            webSocket.send("@id=m1;display-name=U1 :u1!u1@u1.tmi.twitch.tv PRIVMSG #canal :KEKW\r\n")
                        }
                    }
                })
                .build(),
        )
        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "JOIN #canal") {
                            socketSegunda.set(webSocket)
                        }
                    }
                })
                .build(),
        )

        val proveedor = ProveedorEmotes(
            cliente = clienteHttp,
            urlBase7Tv = servidorEmotes.url("/7tv").toString(),
            urlBaseBttv = servidorEmotes.url("/bttv").toString(),
            urlBaseFfz = servidorEmotes.url("/ffz").toString(),
            dispatcherIo = dispatcherPrueba,
        )
        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = proveedor,
            urlIrc = urlWsIrc(),
            dispatcherIo = dispatcherPrueba,
        )

        val mensajes = CopyOnWriteArrayList<MensajeChat>()
        val desconexiones = AtomicInteger(0)
        val trabajo = launch {
            cliente.mensajes("canal").collect { evento ->
                when (evento) {
                    is EventoChat.Mensaje -> mensajes.add(evento.mensaje)
                    is EventoChat.Desconectado -> desconexiones.incrementAndGet()
                    else -> Unit
                }
            }
        }

        // Intento 1: 7TV cargó KEKW aunque BTTV dio 429
        esperarHasta { mensajes.size == 1 && intentosBttv.get() == 1 }
        assertEquals(OrigenEmote.SEVEN_TV, (mensajes[0].segmentos.first() as? Segmento.Emote)?.origen)

        // Reintentos 1 (10s) y 2 (60s) fallan con 500 en 7TV y BTTV -> KEKW NO se borra
        advanceTimeBy(10_000L)
        runCurrent()
        assertEquals(2, intentosBttv.get())

        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(3, intentosBttv.get())

        socketPrimera.get()?.send("@id=m2;display-name=U2 :u2!u2@u2.tmi.twitch.tv PRIVMSG #canal :KEKW\r\n")
        esperarHasta { mensajes.size == 2 }
        assertEquals(OrigenEmote.SEVEN_TV, (mensajes[1].segmentos.first() as? Segmento.Emote)?.origen)

        // Siguiente ROOMSTATE dispara un nuevo intento (intento 4)
        socketPrimera.get()?.send("@room-id=777 :tmi.twitch.tv ROOMSTATE #canal\r\n")
        esperarHasta { intentosBttv.get() == 4 }

        // Al reconectar vuelve a reintentar (intento 5) y BTTV carga Pepega conservando KEKW
        socketPrimera.get()?.send(":tmi.twitch.tv RECONNECT\r\n")
        esperarHasta { desconexiones.get() == 1 }
        advanceTimeBy(1_000L)
        esperarHasta { socketSegunda.get() != null && intentosBttv.get() == 5 }

        socketSegunda.get()?.send("@id=m3;display-name=U3 :u3!u3@u3.tmi.twitch.tv PRIVMSG #canal :KEKW Pepega\r\n")
        esperarHasta { mensajes.size == 3 }
        val emotesM3 = mensajes[2].segmentos.filterIsInstance<Segmento.Emote>()
        assertEquals(listOf("KEKW", "Pepega"), emotesM3.map { it.nombre })

        trabajo.cancel()
        trabajo.join()
    }

    @Test
    fun salirDelCanalCancelaLosReintentosDeEmotes() = runTest(timeout = 10.seconds) {
        val dispatcherPrueba = StandardTestDispatcher(testScheduler)
        val intentos7Tv = AtomicInteger(0)

        servidorEmotes.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.url.encodedPath) {
                    "/7tv/users/twitch/777" -> {
                        intentos7Tv.incrementAndGet()
                        MockResponse(code = 500, body = "error")
                    }
                    else -> MockResponse(code = 404, body = "")
                }
            }
        }

        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "JOIN #canal") {
                            webSocket.send("@room-id=777 :tmi.twitch.tv ROOMSTATE #canal\r\n")
                        }
                    }
                })
                .build(),
        )

        val proveedor = ProveedorEmotes(
            cliente = clienteHttp,
            urlBase7Tv = servidorEmotes.url("/7tv").toString(),
            urlBaseBttv = servidorEmotes.url("/bttv").toString(),
            urlBaseFfz = servidorEmotes.url("/ffz").toString(),
            dispatcherIo = dispatcherPrueba,
        )
        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = proveedor,
            urlIrc = urlWsIrc(),
            dispatcherIo = dispatcherPrueba,
        )

        val trabajo = launch {
            cliente.mensajes("canal").collect {}
        }

        esperarHasta { intentos7Tv.get() == 1 }

        trabajo.cancel()
        trabajo.join()

        advanceTimeBy(120_000L)
        runCurrent()
        assertEquals(1, intentos7Tv.get())
    }

    @Test
    fun userNoticeRegaloMultipleSuprimeSubGiftsDelMismoGrupoYClearChatEmiteBorradoYAvisoEnOrden() = runTest(timeout = 10.seconds) {
        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "JOIN #canal") {
                            webSocket.send(
                                "@id=mg-1;display-name=Generoso;login=generoso;msg-id=submysterygift;msg-param-community-gift-id=cg-77;msg-param-mass-gift-count=2;msg-param-sub-plan=1000;tmi-sent-ts=1700000001000 :tmi.twitch.tv USERNOTICE #canal\r\n",
                            )
                            webSocket.send(
                                "@id=sg-1;display-name=Generoso;login=generoso;msg-id=subgift;msg-param-community-gift-id=cg-77;msg-param-recipient-display-name=Persona1;msg-param-sub-plan=1000;tmi-sent-ts=1700000001001 :tmi.twitch.tv USERNOTICE #canal\r\n",
                            )
                            webSocket.send(
                                "@id=sg-2;display-name=Generoso;login=generoso;msg-id=subgift;msg-param-community-gift-id=cg-77;msg-param-recipient-display-name=Persona2;msg-param-sub-plan=1000;tmi-sent-ts=1700000001002 :tmi.twitch.tv USERNOTICE #canal\r\n",
                            )
                            webSocket.send(
                                "@id=sg-suelto;display-name=Otro;login=otro;msg-id=subgift;msg-param-recipient-display-name=Persona3;msg-param-sub-plan=1000;tmi-sent-ts=1700000001003 :tmi.twitch.tv USERNOTICE #canal\r\n",
                            )
                            webSocket.send(
                                "@ban-duration=300;room-id=777;tmi-sent-ts=1700000002000 :tmi.twitch.tv CLEARCHAT #canal :troll\r\n",
                            )
                            webSocket.send(
                                "@room-id=777;tmi-sent-ts=1700000003000 :tmi.twitch.tv CLEARCHAT #canal :baneado\r\n",
                            )
                            webSocket.send(
                                "@room-id=777;tmi-sent-ts=1700000004000 :tmi.twitch.tv CLEARCHAT #canal\r\n",
                            )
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

        // Conectando, Conectado, mg-1, sg-suelto, Borrado(troll), Sancion(300), Borrado(baneado), Sancion(null), Borrado(null), ChatBorrado
        val eventos = cliente.mensajes("canal").take(10).toList()

        assertEquals(EventoChat.Conectando, eventos[0])
        assertEquals(EventoChat.Conectado, eventos[1])

        val msgMultiple = (eventos[2] as EventoChat.Mensaje).mensaje
        assertEquals("mg-1", msgMultiple.id)
        assertEquals(
            AvisoChat.RegaloSuscripcion(PlanSuscripcion.NIVEL_1, cantidad = 2, destinatario = null, anonimo = false),
            msgMultiple.aviso,
        )

        val msgSuelto = (eventos[3] as EventoChat.Mensaje).mensaje
        assertEquals("sg-suelto", msgSuelto.id)
        assertEquals(
            AvisoChat.RegaloSuscripcion(PlanSuscripcion.NIVEL_1, cantidad = 1, destinatario = "Persona3", anonimo = false),
            msgSuelto.aviso,
        )

        assertEquals(EventoChat.Borrado(idMensaje = null, usuario = "troll", enviadoEnMs = 1700000002000L), eventos[4])
        val avisoTimeout = (eventos[5] as EventoChat.Mensaje).mensaje
        assertEquals("troll", avisoTimeout.usuario)
        assertEquals(AvisoChat.Sancion(segundos = 300L), avisoTimeout.aviso)

        assertEquals(EventoChat.Borrado(idMensaje = null, usuario = "baneado", enviadoEnMs = 1700000003000L), eventos[6])
        val avisoBan = (eventos[7] as EventoChat.Mensaje).mensaje
        assertEquals("baneado", avisoBan.usuario)
        assertEquals(AvisoChat.Sancion(segundos = null), avisoBan.aviso)

        assertEquals(EventoChat.Borrado(idMensaje = null, usuario = null, enviadoEnMs = 1700000004000L), eventos[8])
        val avisoChatBorrado = (eventos[9] as EventoChat.Mensaje).mensaje
        assertEquals("", avisoChatBorrado.usuario)
        assertEquals(AvisoChat.ChatBorrado, avisoChatBorrado.aviso)

        assertEquals(3, setOf(avisoTimeout.id, avisoBan.id, avisoChatBorrado.id).size)
    }

    @Test
    fun roomStateCargaInsigniasDelCanalYAlCambiarDeCanalLimpiaLasAnteriores() = runTest(timeout = 10.seconds) {
        val servidorHelix = MockWebServer()
        servidorHelix.start()
        try {
            servidorHelix.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                    "/helix/chat/badges/global" -> MockResponse(
                        code = 200,
                        body = """{"data":[{"set_id":"moderator","versions":[{"id":"1","image_url_2x":"https://static-cdn.jtvnw.net/badges/v1/mod/2"}]}]}""",
                    )
                    "/helix/chat/badges" -> when (request.url.queryParameter("broadcaster_id")) {
                        "777" -> MockResponse(
                            code = 200,
                            body = """{"data":[{"set_id":"subscriber","versions":[{"id":"0","image_url_2x":"https://static-cdn.jtvnw.net/badges/v1/sub-777/2"}]}]}""",
                        )
                        else -> MockResponse(code = 500, body = "error")
                    }
                    else -> MockResponse(code = 404)
                }
            }

            val helix = dev.purpura.tv.datos.helix.ClienteHelix(
                cliente = clienteHttp,
                clientId = "cid",
                baseHelix = servidorHelix.url("/helix/"),
            )
            val proveedorInsignias = ProveedorInsignias(
                clienteHelix = helix,
                estadoSesion = {
                    dev.purpura.tv.datos.auth.EstadoSesion.Conectado("user", "1", true)
                },
                tokenVigente = { "token-valido" },
            )

            servidorIrc.enqueue(
                MockResponse.Builder()
                    .webSocketUpgrade(object : ListenerServidorBase() {
                        override fun onMessage(webSocket: WebSocket, text: String) {
                            if (text == "JOIN #canal1") {
                                webSocket.send("@room-id=777 :tmi.twitch.tv ROOMSTATE #canal1\r\n")
                                webSocket.send("@id=m1;display-name=U1 :u1!u1@u1.tmi.twitch.tv PRIVMSG #canal1 :hola\r\n")
                            }
                        }
                    })
                    .build(),
            )
            servidorIrc.enqueue(
                MockResponse.Builder()
                    .webSocketUpgrade(object : ListenerServidorBase() {
                        override fun onMessage(webSocket: WebSocket, text: String) {
                            if (text == "JOIN #canal2") {
                                webSocket.send("@room-id=888 :tmi.twitch.tv ROOMSTATE #canal2\r\n")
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
                insignias = proveedorInsignias,
            )

            val trabajo1 = launch { cliente.mensajes("canal1").collect {} }
            esperarHasta {
                proveedorInsignias.insignias.value.urls["subscriber/0"] ==
                    "https://static-cdn.jtvnw.net/badges/v1/sub-777/2"
            }
            trabajo1.cancel()
            trabajo1.join()

            // Al entrar en otro canal, las insignias de 777 desaparecen al momento y las globales siguen
            val eventosCanal2 = cliente.mensajes("canal2").take(2).toList()
            assertEquals(listOf(EventoChat.Conectando, EventoChat.Conectado), eventosCanal2)
            assertEquals(
                mapOf("moderator/1" to "https://static-cdn.jtvnw.net/badges/v1/mod/2"),
                proveedorInsignias.insignias.value.urls,
            )
        } finally {
            servidorHelix.close()
        }
    }

    @Test
    fun lasInsigniasQueFallanSeReintentanALos10sSinReconectar() = runTest(timeout = 10.seconds) {
        val dispatcherPrueba = StandardTestDispatcher(testScheduler)
        val intentosGlobales = AtomicInteger(0)
        val intentosCanal = AtomicInteger(0)
        val servidorHelix = MockWebServer()
        servidorHelix.start()
        try {
            servidorHelix.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                    // Falla al abrir el canal y también con el primer ROOMSTATE
                    "/helix/chat/badges/global" -> if (intentosGlobales.incrementAndGet() <= 2) {
                        MockResponse(code = 500, body = "error")
                    } else {
                        MockResponse(
                            code = 200,
                            body = """{"data":[{"set_id":"moderator","versions":[{"id":"1","image_url_2x":"https://static-cdn.jtvnw.net/badges/v1/mod/2"}]}]}""",
                        )
                    }
                    else -> if (intentosCanal.incrementAndGet() <= 1) {
                        MockResponse(code = 429, body = "error")
                    } else {
                        MockResponse(
                            code = 200,
                            body = """{"data":[{"set_id":"subscriber","versions":[{"id":"0","image_url_2x":"https://static-cdn.jtvnw.net/badges/v1/sub-777/2"}]}]}""",
                        )
                    }
                }
            }
            val proveedorInsignias = ProveedorInsignias(
                clienteHelix = dev.purpura.tv.datos.helix.ClienteHelix(
                    cliente = clienteHttp,
                    clientId = "cid",
                    baseHelix = servidorHelix.url("/helix/"),
                ),
                estadoSesion = { dev.purpura.tv.datos.auth.EstadoSesion.Conectado("user", "1", true) },
                tokenVigente = { "token-valido" },
                dispatcherIo = dispatcherPrueba,
            )
            servidorIrc.enqueue(
                MockResponse.Builder()
                    .webSocketUpgrade(object : ListenerServidorBase() {
                        override fun onMessage(webSocket: WebSocket, text: String) {
                            if (text == "JOIN #canal") {
                                webSocket.send("@room-id=777 :tmi.twitch.tv ROOMSTATE #canal\r\n")
                            }
                        }
                    })
                    .build(),
            )
            val cliente = ClienteChatTwitch(
                cliente = clienteHttp,
                credenciales = { null },
                emotes = ProveedorEmotesControlado(dispatcherPrueba) { _, _ -> },
                urlIrc = urlWsIrc(),
                insignias = proveedorInsignias,
                dispatcherIo = dispatcherPrueba,
            )

            val trabajo = launch { cliente.mensajes("canal").collect {} }
            esperarHasta { intentosCanal.get() == 1 }
            assertEquals(0L, currentTime)
            assertTrue(proveedorInsignias.insignias.value.urls.isEmpty())

            // Helix responde en un hilo real: el reloj virtual avanza a pasos hasta ver el reintento
            esperarHasta {
                advanceTimeBy(500L)
                proveedorInsignias.insignias.value.urls.size == 2
            }

            assertTrue("Reintentó antes de 10 s: $currentTime", currentTime >= 10_000L)
            assertEquals(3, intentosGlobales.get())
            assertEquals(2, intentosCanal.get())
            assertEquals(1, servidorIrc.requestCount)

            trabajo.cancel()
            trabajo.join()
        } finally {
            servidorHelix.close()
        }
    }

    /** Globales de las tres fuentes; la de 7TV falla las primeras [fallos7Tv] veces. */
    private fun servirGlobales(peticiones: ConcurrentHashMap<String, Int>, fallos7Tv: Int) {
        servidorEmotes.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val ruta = request.url.encodedPath
                val veces = peticiones.merge(ruta, 1, Int::plus) ?: 1
                return when (ruta) {
                    RUTA_GLOBAL_7TV -> if (veces <= fallos7Tv) {
                        MockResponse(code = 500, body = "error")
                    } else {
                        MockResponse(code = 200, body = """{"emotes":[{"id":"g7","name":"Global7Tv"}]}""")
                    }
                    RUTA_GLOBAL_BTTV ->
                        MockResponse(code = 200, body = """[{"id":"gb","code":"GlobalBttv"}]""")
                    RUTA_GLOBAL_FFZ -> MockResponse(
                        code = 200,
                        body = """{"default_sets":[3],"sets":{"3":{"emoticons":[{"name":"GlobalFfz","urls":{"1":"https://cdn.frankerfacez.com/emote/1/1"}}]}}}""",
                    )
                    else -> MockResponse(code = 404, body = "")
                }
            }
        }
    }

    private fun encolarSocketCallado(alEntrar: (WebSocket) -> Unit = {}) {
        servidorIrc.enqueue(
            MockResponse.Builder()
                .webSocketUpgrade(object : ListenerServidorBase() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text.startsWith("JOIN ")) alEntrar(webSocket)
                    }
                })
                .build(),
        )
    }

    private fun TestScope.proveedorConRelojVirtual() = ProveedorEmotes(
        cliente = clienteHttp,
        urlBase7Tv = servidorEmotes.url("/7tv").toString(),
        urlBaseBttv = servidorEmotes.url("/bttv").toString(),
        urlBaseFfz = servidorEmotes.url("/ffz").toString(),
        dispatcherIo = StandardTestDispatcher(testScheduler),
    )

    @Test
    fun losEmotesGlobalesReintentanSoloLaFuenteQueFaltaYNoSeRepitenEnOtroCanal() = runTest(timeout = 10.seconds) {
        val peticiones = ConcurrentHashMap<String, Int>()
        servirGlobales(peticiones, fallos7Tv = 1)
        repeat(2) { encolarSocketCallado() }
        val proveedor = proveedorConRelojVirtual()
        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = proveedor,
            urlIrc = urlWsIrc(),
            dispatcherIo = StandardTestDispatcher(testScheduler),
        )

        val primero = launch { cliente.mensajes("uno").collect {} }
        esperarHasta { peticiones.size == 3 }
        assertEquals(null, proveedor.buscar("Global7Tv"))
        assertEquals(OrigenEmote.BTTV, proveedor.buscar("GlobalBttv")?.origen)

        advanceTimeBy(9_999L)
        runCurrent()
        assertEquals(1, peticiones[RUTA_GLOBAL_7TV])
        advanceTimeBy(1L)
        runCurrent()
        assertEquals(OrigenEmote.SEVEN_TV, proveedor.buscar("Global7Tv")?.origen)
        primero.cancel()
        primero.join()

        val eventos = mutableListOf<EventoChat>()
        val segundo = launch { cliente.mensajes("dos").collect { eventos += it } }
        esperarHasta { EventoChat.Conectado in eventos }
        advanceTimeBy(120_000L)
        runCurrent()

        assertEquals(
            mapOf(RUTA_GLOBAL_7TV to 2, RUTA_GLOBAL_BTTV to 1, RUTA_GLOBAL_FFZ to 1),
            peticiones.toMap(),
        )
        segundo.cancel()
        segundo.join()
    }

    @Test
    fun alReconectarSePidenLosEmotesGlobalesQueFaltaban() = runTest(timeout = 10.seconds) {
        val peticiones = ConcurrentHashMap<String, Int>()
        servirGlobales(peticiones, fallos7Tv = 1)
        encolarSocketCallado { it.send(":tmi.twitch.tv RECONNECT\r\n") }
        encolarSocketCallado()
        val proveedor = proveedorConRelojVirtual()
        val cliente = ClienteChatTwitch(
            cliente = clienteHttp,
            credenciales = { null },
            emotes = proveedor,
            urlIrc = urlWsIrc(),
            esperarReintento = {},
            dispatcherIo = StandardTestDispatcher(testScheduler),
        )

        val trabajo = launch { cliente.mensajes("canal").collect {} }
        esperarHasta { proveedor.buscar("Global7Tv") != null }

        assertEquals("No debe depender del reintento de los 10 s", 0L, currentTime)
        assertEquals(
            mapOf(RUTA_GLOBAL_7TV to 2, RUTA_GLOBAL_BTTV to 1, RUTA_GLOBAL_FFZ to 1),
            peticiones.toMap(),
        )
        trabajo.cancel()
        trabajo.join()
    }

    private companion object {
        const val RUTA_GLOBAL_7TV = "/7tv/emote-sets/global"
        const val RUTA_GLOBAL_BTTV = "/bttv/emotes/global"
        const val RUTA_GLOBAL_FFZ = "/ffz/set/global"
    }
}
