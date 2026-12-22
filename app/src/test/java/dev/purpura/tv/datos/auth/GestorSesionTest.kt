package dev.purpura.tv.datos.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GestorSesionTest {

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

    private fun leerRecurso(ruta: String): String {
        val flujo = requireNotNull(javaClass.classLoader?.getResourceAsStream(ruta)) {
            "No se encontró el fixture: $ruta"
        }
        return flujo.bufferedReader().use { it.readText() }
    }

    private fun TestScope.crearGestor(
        almacen: AlmacenTokens = AlmacenTokensMemoria(),
        clientId: String = CLIENT_ID_PRUEBA,
        esperar: suspend (Long) -> Unit = { delay(it) },
        ahoraMs: () -> Long = { currentTime },
    ): GestorSesion {
        val cliente = ClienteDeviceCode(
            cliente = clienteHttp,
            clientId = clientId,
            baseId = servidor.url("/"),
            esperar = esperar,
        )
        return GestorSesion(
            cliente = cliente,
            almacen = almacen,
            clientId = clientId,
            scope = this,
            dispatcherIo = UnconfinedTestDispatcher(testScheduler),
            ahoraMs = ahoraMs,
            // Estas pruebas usan red real: el tiempo virtual no debe cortar la espera (0 = sin límite).
            esperaMaxCodigoMs = 0L,
        )
    }

    @Test
    fun restaurarSinTokensDevuelveSinSesion() = runTest {
        val almacen = AlmacenTokensMemoria()
        val gestor = crearGestor(almacen = almacen)

        gestor.restaurar()

        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun restaurarConTokensValidosDevuelveConectado() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/validate_ok.json")))
        val tokensIniciales = Tokens(
            access = "access-token-prueba-001",
            refresh = "refresh-token-prueba-001",
            expiraEnSeg = 14400,
            scopes = GestorSesion.SCOPES_POR_DEFECTO,
        )
        val almacen = AlmacenTokensMemoria(tokensIniciales)
        val gestor = crearGestor(almacen = almacen)

        gestor.restaurar()

        assertEquals(
            EstadoSesion.Conectado(login = "usuario_prueba", userId = "12345678"),
            gestor.estado.value,
        )
        assertEquals(tokensIniciales, almacen.leer())
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun restaurarConTokenInvalidoYRefreshCorrectoConectaYGuardaTokensNuevos() = runTest {
        servidor.enqueue(MockResponse(code = 401, body = leerRecurso("auth/validate_401.json")))
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/token_refresh_ok.json")))
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/validate_ok.json")))

        val tokensCaducados = Tokens(
            access = "access-token-caducado",
            refresh = "refresh-token-inicial",
            expiraEnSeg = 0,
            scopes = GestorSesion.SCOPES_POR_DEFECTO,
        )
        val almacen = AlmacenTokensMemoria(tokensCaducados)
        val gestor = crearGestor(almacen = almacen)

        gestor.restaurar()

        assertEquals(
            EstadoSesion.Conectado(login = "usuario_prueba", userId = "12345678"),
            gestor.estado.value,
        )
        val guardados = almacen.leer()
        assertNotNull(guardados)
        assertEquals("access-token-renovado-002", guardados?.access)
        assertEquals("refresh-token-renovado-002", guardados?.refresh)
        assertEquals(3, servidor.requestCount)
    }

    @Test
    fun restaurarConRefreshSesionInvalidaDevuelveSinSesionYBorraTokens() = runTest {
        servidor.enqueue(MockResponse(code = 401, body = leerRecurso("auth/validate_401.json")))
        servidor.enqueue(
            MockResponse(code = 400, body = leerRecurso("auth/error_invalid_refresh.json")),
        )

        val almacen = AlmacenTokensMemoria(
            Tokens(
                access = "access-token-caducado",
                refresh = "refresh-revocado",
                expiraEnSeg = 0,
                scopes = GestorSesion.SCOPES_POR_DEFECTO,
            ),
        )
        val gestor = crearGestor(almacen = almacen)

        gestor.restaurar()

        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)
        assertNull(almacen.leer())
        assertEquals(2, servidor.requestCount)
    }

    @Test
    fun iniciarSesionCompletoPasaPorEsperandoAprobacionYTerminaConectado() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/device_ok.json")))
        servidor.enqueue(
            MockResponse(code = 400, body = leerRecurso("auth/error_authorization_pending.json")),
        )
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/token_ok.json")))
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/validate_ok.json")))

        val almacen = AlmacenTokensMemoria()
        var estadoDuranteEspera: EstadoSesion? = null
        val estadosObservados = mutableListOf<EstadoSesion>()
        lateinit var gestor: GestorSesion
        gestor = crearGestor(
            almacen = almacen,
            esperar = { ms ->
                estadoDuranteEspera = gestor.estado.value
                delay(ms)
            },
        )

        val recolector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            gestor.estado.collect { estadosObservados.add(it) }
        }

        val trabajo = gestor.iniciarSesion()
        trabajo.join()
        recolector.cancel()

        assertTrue(estadoDuranteEspera is EstadoSesion.EsperandoAprobacion)
        val esperando = estadoDuranteEspera as EstadoSesion.EsperandoAprobacion
        assertEquals("ABCD-EFGH", esperando.codigoUsuario)
        assertEquals(
            "https://www.twitch.tv/activate?device-code=ABCD-EFGH",
            esperando.urlVerificacion,
        )
        assertEquals(1800, esperando.expiraEnSeg)

        assertTrue(estadosObservados.any { it is EstadoSesion.EsperandoAprobacion })
        assertEquals(
            EstadoSesion.Conectado(login = "usuario_prueba", userId = "12345678"),
            gestor.estado.value,
        )
        assertEquals("access-token-prueba-001", almacen.leer()?.access)
        assertEquals(5_000L, currentTime)
        assertEquals(4, servidor.requestCount)
    }

    @Test
    fun iniciarSesionConDenegadoDevuelveSinSesionConMensaje() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/device_ok.json")))
        servidor.enqueue(
            MockResponse(code = 400, body = leerRecurso("auth/error_access_denied.json")),
        )

        val almacen = AlmacenTokensMemoria()
        val gestor = crearGestor(almacen = almacen)

        gestor.iniciarSesion().join()

        val estado = gestor.estado.value
        assertTrue(estado is EstadoSesion.SinSesion)
        assertFalse((estado as EstadoSesion.SinSesion).mensaje.isNullOrBlank())
        assertNull(almacen.leer())
        assertEquals(2, servidor.requestCount)
    }

    @Test
    fun iniciarSesionConExpiradoDevuelveSinSesionConMensaje() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/device_ok.json")))
        servidor.enqueue(
            MockResponse(code = 400, body = leerRecurso("auth/error_expired_token.json")),
        )

        val almacen = AlmacenTokensMemoria()
        val gestor = crearGestor(almacen = almacen)

        gestor.iniciarSesion().join()

        val estado = gestor.estado.value
        assertTrue(estado is EstadoSesion.SinSesion)
        assertEquals(GestorSesion.MENSAJE_CODIGO_EXPIRADO, (estado as EstadoSesion.SinSesion).mensaje)
        assertNull(almacen.leer())
        assertEquals(2, servidor.requestCount)
    }

    @Test
    fun cancelarInicioDetieneSondeoYVuelveASinSesion() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/device_ok.json")))
        servidor.enqueue(
            MockResponse(code = 400, body = leerRecurso("auth/error_authorization_pending.json")),
        )

        val enEspera = CompletableDeferred<Unit>()
        val gestor = crearGestor(
            esperar = { ms ->
                enEspera.complete(Unit)
                delay(ms)
            },
        )

        val trabajo = gestor.iniciarSesion()
        enEspera.await()
        assertTrue(gestor.estado.value is EstadoSesion.EsperandoAprobacion)

        gestor.cancelarInicio()
        trabajo.join()

        assertTrue(trabajo.isCancelled)
        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)
    }

    @Test
    fun cerrarSesionBorraLosTokensYVuelveASinSesion() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/validate_ok.json")))
        val almacen = AlmacenTokensMemoria(
            Tokens(
                access = "access-token-prueba-001",
                refresh = "refresh-token-prueba-001",
                expiraEnSeg = 14400,
                scopes = GestorSesion.SCOPES_POR_DEFECTO,
            ),
        )
        val gestor = crearGestor(almacen = almacen)
        gestor.restaurar()
        assertTrue(gestor.estado.value is EstadoSesion.Conectado)

        gestor.cerrarSesion()

        assertNull(almacen.leer())
        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)
    }

    @Test
    fun iniciarSesionConClientIdVacioDevuelveErrorSinPeticiones() = runTest {
        val gestor = crearGestor(clientId = "")

        gestor.iniciarSesion().join()

        assertEquals(
            EstadoSesion.Error(GestorSesion.MENSAJE_FALTA_CLIENT_ID),
            gestor.estado.value,
        )
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun tokenVigenteRefrescaCuandoTokenEsInvalido() = runTest {
        servidor.enqueue(MockResponse(code = 401, body = leerRecurso("auth/validate_401.json")))
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("auth/token_refresh_ok.json")))

        val almacen = AlmacenTokensMemoria(
            Tokens(
                access = "access-caducado",
                refresh = "refresh-inicial",
                expiraEnSeg = 0,
                scopes = GestorSesion.SCOPES_POR_DEFECTO,
            ),
        )
        val gestor = crearGestor(almacen = almacen)

        val token = gestor.tokenVigente()

        assertEquals("access-token-renovado-002", token)
        assertEquals("access-token-renovado-002", almacen.leer()?.access)
        assertEquals(2, servidor.requestCount)
    }

    companion object {
        private const val CLIENT_ID_PRUEBA = "client-id-de-prueba"
    }
}
