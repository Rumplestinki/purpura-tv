package dev.purpura.tv.datos.chat

import dev.purpura.tv.datos.auth.EstadoSesion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class EnviadorChatTest {

    private lateinit var servidor: MockWebServer
    private val peticionesUsuarios = AtomicInteger()
    private val peticionesEnvio = AtomicInteger()
    private val autorizacionesEnvio = java.util.Collections.synchronizedList(mutableListOf<String?>())
    private val cuerposEnvio = java.util.Collections.synchronizedList(mutableListOf<String>())
    private val respuestasEnvio = java.util.concurrent.ConcurrentLinkedQueue<MockResponse>()
    private var clientIdRecibido: String? = null
    private var bloqueoEnvio: CountDownLatch? = null
    private var envioRecibido: CountDownLatch? = null

    private var estado: EstadoSesion = EstadoSesion.Conectado("yo", "99", puedeEscribir = true)
    private var tokenActual: String? = "tok-secreto-1"
    private var tokenRenovado: String? = "tok-secreto-2"
    private var alRenovar: () -> Unit = {}
    private val renovaciones = AtomicInteger()
    private var clienteHttp = OkHttpClient()

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.url.encodedPath) {
                    "/users" -> {
                        peticionesUsuarios.incrementAndGet()
                        MockResponse(code = 200, body = """{"data":[{"id":"555","login":"canal"}]}""")
                    }

                    "/chat/messages" -> {
                        peticionesEnvio.incrementAndGet()
                        clientIdRecibido = request.headers["Client-Id"]
                        autorizacionesEnvio.add(request.headers["Authorization"])
                        cuerposEnvio.add(request.body?.utf8().orEmpty())
                        envioRecibido?.countDown()
                        bloqueoEnvio?.await(10, TimeUnit.SECONDS)
                        respuestasEnvio.poll() ?: respuestaEnviado()
                    }

                    else -> MockResponse(code = 404, body = "{}")
                }
            }
        }
        servidor.start()
    }

    @After
    fun limpiar() {
        servidor.close()
    }

    private fun respuestaEnviado() =
        MockResponse(code = 200, body = """{"data":[{"message_id":"m1","is_sent":true}]}""")

    private fun crear(): EnviadorChat = EnviadorChat(
        cliente = clienteHttp,
        clientId = "client-id-prueba",
        estado = { estado },
        token = { tokenActual },
        renovarToken = {
            renovaciones.incrementAndGet()
            alRenovar()
            tokenRenovado
        },
        textos = TEXTOS,
        baseHelix = servidor.url("/"),
    )

    @Test
    fun envioCorrectoMandaLosCamposYCabecerasEsperados() = runBlocking {
        val resultado = crear().enviar("Canal", "hola")

        assertEquals(ResultadoEnvio.Enviado, resultado)
        assertEquals("client-id-prueba", clientIdRecibido)
        assertEquals(listOf("Bearer tok-secreto-1"), autorizacionesEnvio.toList())
        val cuerpo = cuerposEnvio.single()
        assertTrue(cuerpo.contains("\"broadcaster_id\":\"555\""))
        assertTrue(cuerpo.contains("\"sender_id\":\"99\""))
        assertTrue(cuerpo.contains("\"message\":\"hola\""))
    }

    @Test
    fun elIdDelCanalSeGuardaEnMemoria() = runBlocking {
        val enviador = crear()

        enviador.enviar("canal", "uno")
        enviador.enviar("CANAL", "dos")

        assertEquals(1, peticionesUsuarios.get())
        assertEquals(2, peticionesEnvio.get())
    }

    @Test
    fun isSentFalsoSeTraduceAlMotivoConocido() = runBlocking {
        respuestasEnvio.add(
            MockResponse(
                code = 200,
                body = """{"data":[{"is_sent":false,"drop_reason":{"code":"msg_duplicate","message":"x"}}]}""",
            ),
        )

        assertEquals(ResultadoEnvio.Rechazado("duplicado"), crear().enviar("canal", "hola"))
    }

    @Test
    fun isSentFalsoConCodigoDesconocidoUsaElMotivoGenerico() = runBlocking {
        respuestasEnvio.add(
            MockResponse(code = 200, body = """{"data":[{"is_sent":false,"drop_reason":{"code":"raro"}}]}"""),
        )

        assertEquals(ResultadoEnvio.Rechazado("generico"), crear().enviar("canal", "hola"))
    }

    @Test
    fun un401RenuevaElTokenYReintentaUnaVez() = runBlocking {
        respuestasEnvio.add(MockResponse(code = 401, body = "{}"))

        val resultado = crear().enviar("canal", "hola")

        assertEquals(ResultadoEnvio.Enviado, resultado)
        assertEquals(1, renovaciones.get())
        assertEquals(listOf("Bearer tok-secreto-1", "Bearer tok-secreto-2"), autorizacionesEnvio.toList())
    }

    @Test
    fun siElReintentoTambienDa401NoHayTerceraLlamada() = runBlocking {
        respuestasEnvio.add(MockResponse(code = 401, body = "{}"))
        respuestasEnvio.add(MockResponse(code = 401, body = "{}"))

        assertEquals(ResultadoEnvio.SinSesion, crear().enviar("canal", "hola"))
        assertEquals(1, renovaciones.get())
        assertEquals(2, peticionesEnvio.get())
    }

    @Test
    fun siAlRenovarSeCierraLaSesionNoSeReintenta() = runBlocking {
        tokenRenovado = null
        alRenovar = { estado = EstadoSesion.SinSesion() }
        respuestasEnvio.add(MockResponse(code = 401, body = "{}"))

        assertEquals(ResultadoEnvio.SinSesion, crear().enviar("canal", "hola"))
        assertEquals(1, peticionesEnvio.get())
    }

    @Test
    fun siAlRenovarNoHayRedEsUnErrorDeRedYNoSeReintenta() = runBlocking {
        tokenRenovado = null
        respuestasEnvio.add(MockResponse(code = 401, body = "{}"))

        assertEquals(ResultadoEnvio.Error(TEXTOS.errorRed), crear().enviar("canal", "hola"))
        assertEquals(1, peticionesEnvio.get())
    }

    @Test
    fun el403SeRechazaSinReintentar() = runBlocking {
        respuestasEnvio.add(MockResponse(code = 403, body = "{}"))

        assertEquals(ResultadoEnvio.Rechazado("prohibido"), crear().enviar("canal", "hola"))
        assertEquals(1, peticionesEnvio.get())
        assertEquals(0, renovaciones.get())
    }

    @Test
    fun el429SeNotificaSinReintentar() = runBlocking {
        respuestasEnvio.add(MockResponse(code = 429, body = "{}"))

        assertEquals(ResultadoEnvio.DemasiadosMensajes, crear().enviar("canal", "hola"))
        assertEquals(1, peticionesEnvio.get())
    }

    @Test
    fun el500NoSeReintenta() = runBlocking {
        respuestasEnvio.add(MockResponse(code = 500, body = "{}"))

        assertEquals(ResultadoEnvio.Error("servidor"), crear().enviar("canal", "hola"))
        assertEquals(1, peticionesEnvio.get())
    }

    @Test
    fun unCorteDeRedNoSeReintenta() = runBlocking {
        val intentos = AtomicInteger()
        clienteHttp = OkHttpClient.Builder()
            .addInterceptor { cadena ->
                if (cadena.request().url.encodedPath == "/chat/messages") {
                    intentos.incrementAndGet()
                    throw IOException("corte")
                }
                cadena.proceed(cadena.request())
            }
            .build()

        assertEquals(ResultadoEnvio.Error("red"), crear().enviar("canal", "hola"))
        assertEquals(1, intentos.get())
        assertEquals(0, peticionesEnvio.get())
    }

    @Test
    fun unTextoVacioOSoloEspaciosNoLlegaATwitch() = runBlocking {
        val enviador = crear()

        assertEquals(ResultadoEnvio.Rechazado("vacio"), enviador.enviar("canal", ""))
        assertEquals(ResultadoEnvio.Rechazado("vacio"), enviador.enviar("canal", "  \n \r\n "))
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun losSaltosDeLineaSeConvierteEnEspaciosYSeRecortan() = runBlocking {
        crear().enviar("canal", "  hola\nmundo\r\n!  \n")

        assertTrue(cuerposEnvio.single().contains("\"message\":\"hola mundo !\""))
    }

    @Test
    fun quinientosCaracteresSeEnvianYQuinientosUnoNo() = runBlocking {
        val enviador = crear()

        assertEquals(ResultadoEnvio.Enviado, enviador.enviar("canal", "a".repeat(500)))
        assertEquals(ResultadoEnvio.Rechazado("largo"), enviador.enviar("canal", "a".repeat(501)))
        assertEquals(1, peticionesEnvio.get())
    }

    @Test
    fun losEmojisCuentanComoUnCaracter() = runBlocking {
        val enviador = crear()

        assertEquals(ResultadoEnvio.Enviado, enviador.enviar("canal", "😀".repeat(500)))
        assertEquals(ResultadoEnvio.Rechazado("largo"), enviador.enviar("canal", "😀".repeat(501)))
    }

    @Test
    fun sinSesionOSinPermisoNoLlegaATwitch() = runBlocking {
        val enviador = crear()

        estado = EstadoSesion.SinSesion()
        assertEquals(ResultadoEnvio.SinSesion, enviador.enviar("canal", "hola"))
        estado = EstadoSesion.Conectado("yo", "99", puedeEscribir = false)
        assertEquals(ResultadoEnvio.SinPermiso, enviador.enviar("canal", "hola"))
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun sinTokenConLaSesionAbiertaEsUnErrorDeRed() = runBlocking {
        tokenActual = null

        assertEquals(ResultadoEnvio.Error(TEXTOS.errorRed), crear().enviar("canal", "hola"))
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun dosEnviosAlMismoTiempoSoloMandanUnMensaje() = runBlocking {
        bloqueoEnvio = CountDownLatch(1)
        envioRecibido = CountDownLatch(1)
        val enviador = crear()

        val primero = async(Dispatchers.Default) { enviador.enviar("canal", "uno") }
        assertTrue(envioRecibido!!.await(10, TimeUnit.SECONDS))
        val segundo = enviador.enviar("canal", "dos")
        bloqueoEnvio!!.countDown()

        assertEquals(ResultadoEnvio.EnCurso, segundo)
        assertEquals(ResultadoEnvio.Enviado, primero.await())
        assertEquals(1, peticionesEnvio.get())
        assertEquals(ResultadoEnvio.Enviado, enviador.enviar("canal", "tres"))
    }

    @Test
    fun ningunResultadoEnseniaElToken() = runBlocking {
        val resultados = mutableListOf<ResultadoEnvio>()
        val enviador = crear()
        respuestasEnvio.add(MockResponse(code = 500, body = "tok-secreto-1"))
        respuestasEnvio.add(MockResponse(code = 403, body = "tok-secreto-1"))
        respuestasEnvio.add(MockResponse(code = 200, body = "tok-secreto-1"))
        repeat(3) { resultados += enviador.enviar("canal", "hola") }

        val texto = resultados.joinToString(" ") { it.toString() }
        assertFalse(texto.contains("tok-secreto"))
    }

    private fun respuestaCortada() =
        MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build()

    @Test
    fun siLaConexionSeCortaTrasLeerElPostNoSeReenviaConConexionNueva() = runBlocking {
        respuestasEnvio.add(respuestaCortada())

        val resultado = crear().enviar("canal", "hola")

        assertTrue(resultado is ResultadoEnvio.Error)
        assertEquals(1, peticionesEnvio.get())
    }

    @Test
    fun siLaConexionYaUsadaSeCortaTrasLeerElPostNoSeReenvia() = runBlocking {
        val enviador = crear()
        assertEquals(ResultadoEnvio.Enviado, enviador.enviar("canal", "uno"))
        respuestasEnvio.add(respuestaCortada())

        val resultado = enviador.enviar("canal", "dos")

        assertTrue(resultado is ResultadoEnvio.Error)
        assertEquals(2, peticionesEnvio.get())
        assertEquals(1, peticionesUsuarios.get())
    }

    @Test
    fun losCodigosDocumentadosDeDropReasonSeTraducen() = runBlocking {
        for (codigo in listOf("user_banned", "automod_held", "slow_mode")) {
            respuestasEnvio.add(
                MockResponse(code = 200, body = """{"data":[{"is_sent":false,"drop_reason":{"code":"$codigo"}}]}"""),
            )
            assertEquals(ResultadoEnvio.Rechazado("m-$codigo"), crear().enviar("canal", "hola"))
        }
    }

    private companion object {
        val TEXTOS = TextosEnvio(
            textoVacio = "vacio",
            textoLargo = "largo",
            motivoGenerico = "generico",
            prohibido = "prohibido",
            errorRed = "red",
            errorServidor = "servidor",
            motivos = mapOf(
                "msg_duplicate" to "duplicado",
                "user_banned" to "m-user_banned",
                "automod_held" to "m-automod_held",
                "slow_mode" to "m-slow_mode",
            ),
        )
    }
}
