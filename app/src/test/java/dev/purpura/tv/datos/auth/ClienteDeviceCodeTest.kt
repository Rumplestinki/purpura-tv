package dev.purpura.tv.datos.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URLDecoder

class ClienteDeviceCodeTest {

    private lateinit var servidor: MockWebServer
    private lateinit var clienteHttp: OkHttpClient

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
        clienteHttp = OkHttpClient()
    }

    @After
    fun limpiar() {
        servidor.close()
    }

    private fun crearCliente(
        esperar: suspend (Long) -> Unit = { delay(it) },
    ): ClienteDeviceCode = ClienteDeviceCode(
        cliente = clienteHttp,
        clientId = CLIENT_ID_PRUEBA,
        baseId = servidor.url("/"),
        esperar = esperar,
    )

    private fun leerRecurso(ruta: String): String {
        val flujo = requireNotNull(javaClass.classLoader?.getResourceAsStream(ruta)) {
            "No se encontró el fixture: $ruta"
        }
        return flujo.bufferedReader().use { it.readText() }
    }

    private fun parsearFormulario(cuerpo: String): Map<String, String> {
        if (cuerpo.isBlank()) return emptyMap()
        return cuerpo.split("&").associate { par ->
            val partes = par.split("=", limit = 2)
            val clave = URLDecoder.decode(partes[0], Charsets.UTF_8.name())
            val valor = if (partes.size > 1) {
                URLDecoder.decode(partes[1], Charsets.UTF_8.name())
            } else {
                ""
            }
            clave to valor
        }
    }

    @Test
    fun iniciarCorrectoDevuelveCodigoDispositivoYVerificaPeticion() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/device_ok.json")))
        val cliente = crearCliente()

        val resultado = cliente.iniciar(listOf("user:read:follows", "chat:read"))

        assertTrue(resultado is CodigoDispositivo)
        val codigo = resultado as CodigoDispositivo
        assertEquals("device-code-ficticio-12345", codigo.deviceCode)
        assertEquals("ABCD-EFGH", codigo.userCode)
        assertEquals("https://www.twitch.tv/activate?device-code=ABCD-EFGH", codigo.verificationUri)
        assertEquals(1800, codigo.expiraEnSeg)
        assertEquals(5, codigo.intervaloSeg)
        assertEquals(listOf("user:read:follows", "chat:read"), codigo.scopes)

        val peticion = servidor.takeRequest()
        assertEquals("POST", peticion.method)
        assertEquals("/oauth2/device", peticion.url.encodedPath)
        assertTrue(
            peticion.headers["Content-Type"].orEmpty()
                .startsWith("application/x-www-form-urlencoded"),
        )
        val cuerpo = peticion.body?.utf8().orEmpty()
        assertFalse(cuerpo.contains("client_secret"))
        val parametros = parsearFormulario(cuerpo)
        assertEquals(CLIENT_ID_PRUEBA, parametros["client_id"])
        assertEquals("user:read:follows chat:read", parametros["scopes"])
        assertFalse(parametros.containsKey("client_secret"))
    }

    @Test
    fun iniciarConErrorHttpDevuelveErrorSinFiltrarClientId() = runTest {
        servidor.enqueue(MockResponse(code = 500, body = "Internal Server Error"))
        val cliente = crearCliente()

        val resultado = cliente.iniciar(listOf("user:read:follows"))

        assertTrue(resultado is ResultadoInicio.Error)
        val error = resultado as ResultadoInicio.Error
        assertFalse(error.mensaje.contains(CLIENT_ID_PRUEBA))
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun esperarAutorizacionPendienteDosVecesYLuegoExitoEsperaIntervaloDosVeces() = runTest {
        val pending = leerRecurso("auth/error_authorization_pending.json")
        servidor.enqueue(MockResponse(code = 400, body = pending))
        servidor.enqueue(MockResponse(code = 400, body = pending))
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/token_ok.json")))

        val esperas = mutableListOf<Long>()
        val cliente = crearCliente(
            esperar = { ms ->
                esperas.add(ms)
                delay(ms)
            },
        )
        val codigo = CodigoDispositivo(
            deviceCode = "device-code-ficticio-12345",
            userCode = "ABCD-EFGH",
            verificationUri = "https://www.twitch.tv/activate",
            expiraEnSeg = 60,
            intervaloSeg = 5,
            scopes = listOf("user:read:follows", "chat:read"),
        )

        val resultado = cliente.esperarAutorizacion(codigo)

        assertTrue(resultado is ResultadoAutorizacion.Autorizado)
        val tokens = (resultado as ResultadoAutorizacion.Autorizado).tokens
        assertEquals("access-token-prueba-001", tokens.access)
        assertEquals("refresh-token-prueba-001", tokens.refresh)
        assertEquals(14400, tokens.expiraEnSeg)
        assertEquals(listOf("user:read:follows", "chat:read"), tokens.scopes)

        assertEquals(listOf(5_000L, 5_000L), esperas)
        assertEquals(10_000L, currentTime)
        assertEquals(3, servidor.requestCount)

        repeat(3) {
            val peticion = servidor.takeRequest()
            assertEquals("POST", peticion.method)
            assertEquals("/oauth2/token", peticion.url.encodedPath)
            val cuerpo = peticion.body?.utf8().orEmpty()
            assertFalse(cuerpo.contains("client_secret"))
            val parametros = parsearFormulario(cuerpo)
            assertEquals(CLIENT_ID_PRUEBA, parametros["client_id"])
            assertEquals("device-code-ficticio-12345", parametros["device_code"])
            assertEquals(ClienteDeviceCode.GRANT_TYPE_DEVICE_CODE, parametros["grant_type"])
            assertEquals("user:read:follows chat:read", parametros["scopes"])
            assertFalse(parametros.containsKey("client_secret"))
        }
    }

    @Test
    fun esperarAutorizacionSlowDownSumaCincoSegundosAlIntervalo() = runTest {
        servidor.enqueue(MockResponse(code = 400, body = leerRecurso("auth/error_slow_down.json")))
        servidor.enqueue(
            MockResponse(code = 400, body = leerRecurso("auth/error_authorization_pending.json")),
        )
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/token_ok.json")))

        val esperas = mutableListOf<Long>()
        val cliente = crearCliente(
            esperar = { ms ->
                esperas.add(ms)
                delay(ms)
            },
        )
        val codigo = CodigoDispositivo(
            deviceCode = "device-code-ficticio-12345",
            userCode = "ABCD-EFGH",
            verificationUri = "https://www.twitch.tv/activate",
            expiraEnSeg = 60,
            intervaloSeg = 5,
        )

        val resultado = cliente.esperarAutorizacion(codigo)

        assertTrue(resultado is ResultadoAutorizacion.Autorizado)
        assertEquals(listOf(10_000L, 10_000L), esperas)
        assertEquals(20_000L, currentTime)
        assertEquals(3, servidor.requestCount)
    }

    @Test
    fun esperarAutorizacionExpiredTokenDevuelveExpirado() = runTest {
        servidor.enqueue(
            MockResponse(code = 400, body = leerRecurso("auth/error_expired_token.json")),
        )
        val cliente = crearCliente()
        val codigo = CodigoDispositivo(
            deviceCode = "device-code-expirado",
            userCode = "WXYZ-1234",
            verificationUri = "https://www.twitch.tv/activate",
            expiraEnSeg = 60,
            intervaloSeg = 5,
        )

        val resultado = cliente.esperarAutorizacion(codigo)

        assertEquals(ResultadoAutorizacion.Expirado, resultado)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun esperarAutorizacionInvalidDeviceCodeDevuelveExpirado() = runTest {
        servidor.enqueue(
            MockResponse(code = 400, body = leerRecurso("auth/error_invalid_device_code.json")),
        )
        val cliente = crearCliente()
        val codigo = CodigoDispositivo(
            deviceCode = "device-code-invalido",
            userCode = "WXYZ-1234",
            verificationUri = "https://www.twitch.tv/activate",
            expiraEnSeg = 60,
            intervaloSeg = 5,
        )

        val resultado = cliente.esperarAutorizacion(codigo)

        assertEquals(ResultadoAutorizacion.Expirado, resultado)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun esperarAutorizacionAgotaExpiracionTotalYDevuelveExpirado() = runTest {
        val pending = leerRecurso("auth/error_authorization_pending.json")
        servidor.enqueue(MockResponse(code = 400, body = pending))
        servidor.enqueue(MockResponse(code = 400, body = pending))
        servidor.enqueue(MockResponse(code = 400, body = pending))

        val esperas = mutableListOf<Long>()
        val cliente = crearCliente(
            esperar = { ms ->
                esperas.add(ms)
                delay(ms)
            },
        )
        val codigo = CodigoDispositivo(
            deviceCode = "device-code-corto",
            userCode = "ABCD-EFGH",
            verificationUri = "https://www.twitch.tv/activate",
            expiraEnSeg = 12,
            intervaloSeg = 5,
        )

        val resultado = cliente.esperarAutorizacion(codigo)

        assertEquals(ResultadoAutorizacion.Expirado, resultado)
        assertEquals(listOf(5_000L, 5_000L), esperas)
        assertEquals(3, servidor.requestCount)
    }

    @Test
    fun esperarAutorizacionAccessDeniedDevuelveDenegado() = runTest {
        servidor.enqueue(
            MockResponse(code = 400, body = leerRecurso("auth/error_access_denied.json")),
        )
        val cliente = crearCliente()
        val codigo = CodigoDispositivo(
            deviceCode = "device-code-denegado",
            userCode = "ABCD-EFGH",
            verificationUri = "https://www.twitch.tv/activate",
            expiraEnSeg = 60,
            intervaloSeg = 5,
        )

        val resultado = cliente.esperarAutorizacion(codigo)

        assertEquals(ResultadoAutorizacion.Denegado, resultado)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun esperarAutorizacionPropagaCancelacionDeCorrutina() = runTest {
        servidor.enqueue(
            MockResponse(code = 400, body = leerRecurso("auth/error_authorization_pending.json")),
        )
        var cancelado = false
        val cliente = crearCliente(
            esperar = { throw CancellationException("cancelación de prueba") },
        )
        val codigo = CodigoDispositivo(
            deviceCode = "device-code-cancelado",
            userCode = "ABCD-EFGH",
            verificationUri = "https://www.twitch.tv/activate",
            expiraEnSeg = 60,
            intervaloSeg = 5,
        )

        val trabajo = launch {
            try {
                cliente.esperarAutorizacion(codigo)
            } catch (e: CancellationException) {
                cancelado = true
                throw e
            }
        }
        trabajo.join()

        assertTrue(cancelado)
        assertTrue(trabajo.isCancelled)
    }

    @Test
    fun refrescarCorrectoDevuelveNuevosTokensSinClientSecret() = runTest {
        servidor.enqueue(
            MockResponse(code = 200, body = leerRecurso("auth/token_refresh_ok.json")),
        )
        val cliente = crearCliente()

        val resultado = cliente.refrescar("refresh-token-inicial")

        assertTrue(resultado is ResultadoAutorizacion.Autorizado)
        val tokens = (resultado as ResultadoAutorizacion.Autorizado).tokens
        assertEquals("access-token-renovado-002", tokens.access)
        assertEquals("refresh-token-renovado-002", tokens.refresh)
        assertEquals(14350, tokens.expiraEnSeg)
        assertEquals(listOf("user:read:follows"), tokens.scopes)

        val peticion = servidor.takeRequest()
        assertEquals("POST", peticion.method)
        assertEquals("/oauth2/token", peticion.url.encodedPath)
        val cuerpo = peticion.body?.utf8().orEmpty()
        assertFalse(cuerpo.contains("client_secret"))
        val parametros = parsearFormulario(cuerpo)
        assertEquals(CLIENT_ID_PRUEBA, parametros["client_id"])
        assertEquals(ClienteDeviceCode.GRANT_TYPE_REFRESH_TOKEN, parametros["grant_type"])
        assertEquals("refresh-token-inicial", parametros["refresh_token"])
        assertFalse(parametros.containsKey("client_secret"))
    }

    @Test
    fun refrescarCon400Y401DevuelveSesionInvalida() = runTest {
        servidor.enqueue(
            MockResponse(code = 400, body = leerRecurso("auth/error_invalid_refresh.json")),
        )
        servidor.enqueue(MockResponse(code = 401, body = """{"status":401,"message":"unauthorized"}"""))
        val cliente = crearCliente()

        assertEquals(
            ResultadoAutorizacion.SesionInvalida,
            cliente.refrescar("refresh-revocado-400"),
        )
        assertEquals(
            ResultadoAutorizacion.SesionInvalida,
            cliente.refrescar("refresh-revocado-401"),
        )
        assertEquals(2, servidor.requestCount)
    }

    @Test
    fun validar200DevuelveValidoConHeaderOAuth() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/validate_ok.json")))
        val cliente = crearCliente()

        val resultado = cliente.validar("access-token-prueba-001")

        assertEquals(
            ResultadoValidacion.Valido(
                login = "usuario_prueba",
                userId = "12345678",
                expiraEnSeg = 13500,
                scopes = listOf("user:read:follows"),
            ),
            resultado,
        )

        val peticion = servidor.takeRequest()
        assertEquals("GET", peticion.method)
        assertEquals("/oauth2/validate", peticion.url.encodedPath)
        assertEquals("OAuth access-token-prueba-001", peticion.headers["Authorization"])
    }

    @Test
    fun validar401DevuelveInvalido() = runTest {
        servidor.enqueue(MockResponse(code = 401, body = leerRecurso("auth/validate_401.json")))
        val cliente = crearCliente()

        val resultado = cliente.validar("access-token-caducado")

        assertEquals(ResultadoValidacion.Invalido, resultado)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun esperarAutorizacionConErrorBadRequestYMessageReconocePendingYSlowDown() = runTest {
        servidor.enqueue(
            MockResponse(
                code = 400,
                body = leerRecurso("auth/error_bad_request_authorization_pending.json"),
            ),
        )
        servidor.enqueue(
            MockResponse(
                code = 400,
                body = leerRecurso("auth/error_bad_request_slow_down.json"),
            ),
        )
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/token_ok.json")))

        val esperas = mutableListOf<Long>()
        val cliente = crearCliente(
            esperar = { ms ->
                esperas.add(ms)
                delay(ms)
            },
        )
        val codigo = CodigoDispositivo(
            deviceCode = "device-code-bad-request",
            userCode = "ABCD-EFGH",
            verificationUri = "https://www.twitch.tv/activate",
            expiraEnSeg = 60,
            intervaloSeg = 5,
        )

        val resultado = cliente.esperarAutorizacion(codigo)

        assertTrue(resultado is ResultadoAutorizacion.Autorizado)
        assertEquals(listOf(5_000L, 10_000L), esperas)
        assertEquals(15_000L, currentTime)
        assertEquals(3, servidor.requestCount)
    }

    @Test
    fun esperarAutorizacionConErrorBadRequestYMessageInvalidDeviceCodeDevuelveExpirado() = runTest {
        servidor.enqueue(
            MockResponse(
                code = 400,
                body = leerRecurso("auth/error_bad_request_invalid_device_code.json"),
            ),
        )
        val cliente = crearCliente()
        val codigo = CodigoDispositivo(
            deviceCode = "device-code-bad-request-invalido",
            userCode = "WXYZ-1234",
            verificationUri = "https://www.twitch.tv/activate",
            expiraEnSeg = 60,
            intervaloSeg = 5,
        )

        val resultado = cliente.esperarAutorizacion(codigo)

        assertEquals(ResultadoAutorizacion.Expirado, resultado)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun almacenTokensMemoriaGuardaLeeYBorra() {
        val almacen: AlmacenTokens = AlmacenTokensMemoria()
        val tokens = Tokens(
            access = "access-prueba",
            refresh = "refresh-prueba",
            expiraEnSeg = 14400,
            scopes = listOf("user:read:follows"),
        )

        assertNull(almacen.leer())

        assertTrue(almacen.guardar(tokens))
        assertEquals(tokens, almacen.leer())

        almacen.borrar()
        assertNull(almacen.leer())
    }

    companion object {
        private const val CLIENT_ID_PRUEBA = "client-id-de-prueba"
    }
}
