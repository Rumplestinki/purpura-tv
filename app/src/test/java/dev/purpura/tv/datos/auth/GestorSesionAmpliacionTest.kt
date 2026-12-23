package dev.purpura.tv.datos.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class GestorSesionAmpliacionTest {

    private lateinit var servidor: MockWebServer
    private val colas = ConcurrentHashMap<String, ConcurrentLinkedQueue<MockResponse>>()
    private val validaciones = ConcurrentHashMap<String, MockResponse>()
    private val enEspera = CompletableDeferred<Unit>()
    private var tokenRecibido: CountDownLatch? = null
    private var tokenLiberado: CountDownLatch? = null

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val ruta = request.url.encodedPath
                if (ruta == "/oauth2/validate") {
                    val token = request.headers["Authorization"]?.removePrefix("OAuth ")
                    return validaciones[token] ?: MockResponse(code = 401, body = "{}")
                }
                if (ruta == "/oauth2/token") {
                    tokenRecibido?.countDown()
                    tokenLiberado?.await(10, TimeUnit.SECONDS)
                }
                return colas[ruta]?.poll() ?: MockResponse(code = 500, body = "{}")
            }
        }
        servidor.start()
    }

    @After
    fun limpiar() {
        servidor.close()
    }

    private fun encolar(ruta: String, codigo: Int, cuerpo: String) {
        colas.getOrPut(ruta) { ConcurrentLinkedQueue() }.add(MockResponse(code = codigo, body = cuerpo))
    }

    private fun validacion(token: String, userId: String, scopes: List<String>?) {
        val lista = scopes?.joinToString(",") { "\"$it\"" }
        val campoScopes = if (lista == null) "null" else "[$lista]"
        validaciones[token] = MockResponse(
            code = 200,
            body = """{"client_id":"c","login":"usuario_prueba","scopes":$campoScopes,
                "user_id":"$userId","expires_in":13500}""",
        )
    }

    private fun dispositivo(expiraEnSeg: Int = 1800) =
        """{"device_code":"dc","expires_in":$expiraEnSeg,"interval":5,"user_code":"ABCD-EFGH",
            "verification_uri":"https://www.twitch.tv/activate?device-code=ABCD-EFGH"}"""

    private fun tokenNuevo(scopes: List<String> = SCOPES_TODOS) =
        """{"access_token":"$ACCESS_NUEVO","refresh_token":"$REFRESH_NUEVO","expires_in":14400,
            "scope":[${scopes.joinToString(",") { "\"$it\"" }}],"token_type":"bearer"}"""

    private fun TestScope.crearGestor(almacen: AlmacenTokens): GestorSesion {
        val cliente = ClienteDeviceCode(
            cliente = OkHttpClient(),
            clientId = "client-id-de-prueba",
            baseId = servidor.url("/"),
            esperar = { ms ->
                enEspera.complete(Unit)
                delay(ms)
            },
        )
        return GestorSesion(
            cliente = cliente,
            almacen = almacen,
            clientId = "client-id-de-prueba",
            scope = this,
            dispatcherIo = UnconfinedTestDispatcher(testScheduler),
            ahoraMs = { currentTime },
        )
    }

    private fun tokensViejos(scopes: List<String> = SCOPES_VIEJOS) =
        Tokens(ACCESS_VIEJO, REFRESH_VIEJO, 14400, scopes)

    private suspend fun gestorConectado(
        almacen: AlmacenTokens,
        scope: TestScope,
        scopesViejos: List<String> = SCOPES_VIEJOS,
    ): GestorSesion {
        validacion(ACCESS_VIEJO, USER_ID, scopesViejos)
        return scope.crearGestor(almacen).also { it.restaurar() }
    }

    private fun assertTokensViejosIntactos(almacen: AlmacenTokens) {
        assertEquals(tokensViejos(), almacen.leer())
    }

    @Test
    fun restaurarSinPermisoDeEscribirDejaPuedeEscribirEnFalso() = runTest {
        val gestor = gestorConectado(AlmacenTokensMemoria(tokensViejos()), this)

        assertEquals(EstadoSesion.Conectado("usuario_prueba", USER_ID, puedeEscribir = false), gestor.estado.value)
    }

    @Test
    fun restaurarConPermisoDeEscribirMarcaPuedeEscribir() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos(SCOPES_TODOS))
        val gestor = gestorConectado(almacen, this, SCOPES_TODOS)

        assertTrue((gestor.estado.value as EstadoSesion.Conectado).puedeEscribir)
    }

    @Test
    fun validacionSinScopesNulosNoRompeYNoDaPermiso() = runTest {
        validacion(ACCESS_VIEJO, USER_ID, null)
        val gestor = crearGestor(AlmacenTokensMemoria(tokensViejos()))

        gestor.restaurar()

        assertFalse((gestor.estado.value as EstadoSesion.Conectado).puedeEscribir)
    }

    @Test
    fun ampliarConExitoGuardaTokensNuevosYMantieneConectado() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = gestorConectado(almacen, this)
        encolar("/oauth2/device", 200, dispositivo())
        encolar("/oauth2/token", 400, """{"status":400,"message":"authorization_pending"}""")
        encolar("/oauth2/token", 200, tokenNuevo())
        validacion(ACCESS_NUEVO, USER_ID, SCOPES_TODOS)

        val trabajo = gestor.ampliarPermisos()
        enEspera.await()

        val esperando = gestor.estadoAmpliacion.value as EstadoAmpliacion.EsperandoAprobacion
        assertEquals("ABCD-EFGH", esperando.codigoUsuario)
        assertTrue(gestor.estado.value is EstadoSesion.Conectado)
        assertTokensViejosIntactos(almacen)

        trabajo.join()

        assertEquals(EstadoAmpliacion.Concedida, gestor.estadoAmpliacion.value)
        assertEquals(ACCESS_NUEVO, almacen.leer()?.access)
        assertEquals(REFRESH_NUEVO, almacen.leer()?.refresh)
        assertEquals(
            EstadoSesion.Conectado("usuario_prueba", USER_ID, puedeEscribir = true),
            gestor.estado.value,
        )
        assertEquals(ACCESS_NUEVO, gestor.tokenVigente())
    }

    @Test
    fun cancelarAmpliacionConservaTokensYSesion() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = gestorConectado(almacen, this)
        encolar("/oauth2/device", 200, dispositivo())
        repeat(20) { encolar("/oauth2/token", 400, """{"message":"authorization_pending"}""") }

        val trabajo = gestor.ampliarPermisos()
        enEspera.await()
        assertTrue(gestor.estadoAmpliacion.value is EstadoAmpliacion.EsperandoAprobacion)

        gestor.cancelarAmpliacion()
        trabajo.join()

        assertEquals(EstadoAmpliacion.Inactiva, gestor.estadoAmpliacion.value)
        assertTrue(gestor.estado.value is EstadoSesion.Conectado)
        assertTokensViejosIntactos(almacen)
    }

    @Test
    fun ampliacionCaducadaConservaTokens() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = gestorConectado(almacen, this)
        encolar("/oauth2/device", 200, dispositivo(expiraEnSeg = 5))
        repeat(3) { encolar("/oauth2/token", 400, """{"message":"authorization_pending"}""") }

        gestor.ampliarPermisos().join()

        assertEquals(
            EstadoAmpliacion.Error(GestorSesion.MENSAJE_CODIGO_EXPIRADO),
            gestor.estadoAmpliacion.value,
        )
        assertTokensViejosIntactos(almacen)
    }

    @Test
    fun ampliacionDenegadaConservaTokens() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = gestorConectado(almacen, this)
        encolar("/oauth2/device", 200, dispositivo())
        encolar("/oauth2/token", 400, """{"status":400,"message":"access_denied"}""")

        gestor.ampliarPermisos().join()

        assertEquals(
            EstadoAmpliacion.Error(GestorSesion.MENSAJE_AUTORIZACION_DENEGADA),
            gestor.estadoAmpliacion.value,
        )
        assertTokensViejosIntactos(almacen)
        assertTrue(gestor.estado.value is EstadoSesion.Conectado)
    }

    @Test
    fun falloDeRedAlAmpliarConservaTokens() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = gestorConectado(almacen, this)
        encolar("/oauth2/device", 200, dispositivo(expiraEnSeg = 12))
        encolar("/oauth2/token", 500, "{}")

        gestor.ampliarPermisos().join()

        assertTrue(gestor.estadoAmpliacion.value is EstadoAmpliacion.Error)
        assertTokensViejosIntactos(almacen)
        assertTrue(gestor.estado.value is EstadoSesion.Conectado)
    }

    @Test
    fun falloAlValidarElTokenNuevoConservaTokens() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = gestorConectado(almacen, this)
        encolar("/oauth2/device", 200, dispositivo())
        encolar("/oauth2/token", 200, tokenNuevo())
        validaciones[ACCESS_NUEVO] = MockResponse(code = 500, body = "{}")

        gestor.ampliarPermisos().join()

        assertTrue(gestor.estadoAmpliacion.value is EstadoAmpliacion.Error)
        assertTokensViejosIntactos(almacen)
    }

    @Test
    fun otraCuentaNoSustituyeLosTokens() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = gestorConectado(almacen, this)
        encolar("/oauth2/device", 200, dispositivo())
        encolar("/oauth2/token", 200, tokenNuevo())
        validacion(ACCESS_NUEVO, "99999999", SCOPES_TODOS)

        gestor.ampliarPermisos().join()

        assertEquals(
            EstadoAmpliacion.Error("Autoriza con la misma cuenta"),
            gestor.estadoAmpliacion.value,
        )
        assertTokensViejosIntactos(almacen)
        assertEquals(USER_ID, (gestor.estado.value as EstadoSesion.Conectado).userId)
    }

    @Test
    fun sinElPermisoConcedidoNoSustituyeLosTokens() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = gestorConectado(almacen, this)
        encolar("/oauth2/device", 200, dispositivo())
        encolar("/oauth2/token", 200, tokenNuevo(SCOPES_VIEJOS))
        validacion(ACCESS_NUEVO, USER_ID, SCOPES_VIEJOS)

        gestor.ampliarPermisos().join()

        assertEquals(
            EstadoAmpliacion.Error(GestorSesion.MENSAJE_PERMISO_NO_CONCEDIDO),
            gestor.estadoAmpliacion.value,
        )
        assertTokensViejosIntactos(almacen)
    }

    @Test
    fun cerrarSesionAMitadCancelaLaAmpliacionYNoDejaTokens() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = gestorConectado(almacen, this)
        encolar("/oauth2/device", 200, dispositivo())
        repeat(20) { encolar("/oauth2/token", 400, """{"message":"authorization_pending"}""") }

        val trabajo = gestor.ampliarPermisos()
        enEspera.await()
        gestor.cerrarSesion()
        trabajo.join()

        assertNull(almacen.leer())
        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)
        assertEquals(EstadoAmpliacion.Inactiva, gestor.estadoAmpliacion.value)
    }

    @Test
    fun ampliarSinSesionNoHaceNada() = runTest {
        val gestor = crearGestor(AlmacenTokensMemoria())
        gestor.restaurar()

        gestor.ampliarPermisos().join()

        assertEquals(EstadoAmpliacion.Inactiva, gestor.estadoAmpliacion.value)
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun renovarTokenConUnoYaRenovadoDevuelveElGuardadoSinPedirOtro() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = gestorConectado(almacen, this)
        encolar("/oauth2/device", 200, dispositivo())
        encolar("/oauth2/token", 200, tokenNuevo())
        validacion(ACCESS_NUEVO, USER_ID, SCOPES_TODOS)
        gestor.ampliarPermisos().join()
        val peticionesAntes = servidor.requestCount

        val renovado = gestor.renovarToken(ACCESS_VIEJO)

        assertEquals(ACCESS_NUEVO, renovado)
        assertEquals(peticionesAntes, servidor.requestCount)
        assertEquals(ACCESS_NUEVO, almacen.leer()?.access)
    }

    @Test
    fun renovarTokenRechazadoUsaElRefreshYGuardaElResultado() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos(SCOPES_TODOS))
        val gestor = gestorConectado(almacen, this, SCOPES_TODOS)
        encolar("/oauth2/token", 200, tokenNuevo())

        val renovado = gestor.renovarToken(ACCESS_VIEJO)

        assertEquals(ACCESS_NUEVO, renovado)
        assertEquals(REFRESH_NUEVO, almacen.leer()?.refresh)
        assertTrue((gestor.estado.value as EstadoSesion.Conectado).puedeEscribir)
    }

    @Test
    fun renovarTokenConRefreshInvalidoCierraLaSesionLocal() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = gestorConectado(almacen, this)
        encolar("/oauth2/token", 400, """{"status":400,"message":"Invalid refresh token"}""")

        assertNull(gestor.renovarToken(ACCESS_VIEJO))

        assertNull(almacen.leer())
        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)
    }

    @Test
    fun ningunEstadoNiTokenEnsenaSecretos() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = gestorConectado(almacen, this)
        encolar("/oauth2/device", 200, dispositivo())
        encolar("/oauth2/token", 200, tokenNuevo())
        validacion(ACCESS_NUEVO, "99999999", SCOPES_TODOS)
        gestor.ampliarPermisos().join()

        val textos = listOf(
            gestor.estado.value.toString(),
            gestor.estadoAmpliacion.value.toString(),
            almacen.leer().toString(),
            tokensViejos().toString(),
        ).joinToString(" ")

        for (secreto in listOf(ACCESS_VIEJO, REFRESH_VIEJO, ACCESS_NUEVO, REFRESH_NUEVO)) {
            assertFalse(textos.contains(secreto))
        }
    }

    /** Lanza [renovar] y, con el refresco en vuelo, ejecuta [mientras]; luego responde al refresco. */
    private suspend fun TestScope.conRefrescoEnVuelo(
        respuesta: MockResponse,
        renovar: suspend () -> String?,
        mientras: () -> Unit,
    ): String? {
        tokenRecibido = CountDownLatch(1)
        tokenLiberado = CountDownLatch(1)
        colas.getOrPut("/oauth2/token") { ConcurrentLinkedQueue() }.add(respuesta)
        var resultado: String? = "sin-resultado"
        val trabajo = launch(UnconfinedTestDispatcher(testScheduler)) { resultado = renovar() }
        assertTrue(tokenRecibido!!.await(10, TimeUnit.SECONDS))
        mientras()
        tokenLiberado!!.countDown()
        trabajo.join()
        return resultado
    }

    private val refrescoOk get() = MockResponse(code = 200, body = tokenNuevo())
    private val refrescoInvalido
        get() = MockResponse(code = 400, body = """{"status":400,"message":"Invalid refresh token"}""")

    @Test
    fun tokenVigenteNoGuardaTokensRenovadosSiSeCerroSesionMientras() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = crearGestor(almacen)

        val resultado = conRefrescoEnVuelo(refrescoOk, { gestor.tokenVigente() }) { gestor.cerrarSesion() }

        assertNull(resultado)
        assertNull(almacen.leer())
    }

    @Test
    fun renovarTokenNoGuardaTokensRenovadosSiSeCerroSesionMientras() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = crearGestor(almacen)

        val resultado = conRefrescoEnVuelo(refrescoOk, { gestor.renovarToken(ACCESS_VIEJO) }) {
            gestor.cerrarSesion()
        }

        assertNull(resultado)
        assertNull(almacen.leer())
    }

    @Test
    fun tokenVigenteConRefreshInvalidoNoBorraUnaSesionRecienIniciada() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = crearGestor(almacen)
        val sesionNueva = Tokens("access-sesion-nueva", "refresh-sesion-nueva", 14400, SCOPES_VIEJOS)

        val resultado = conRefrescoEnVuelo(refrescoInvalido, { gestor.tokenVigente() }) {
            gestor.cerrarSesion()
            almacen.guardar(sesionNueva)
        }

        assertNull(resultado)
        assertEquals(sesionNueva, almacen.leer())
    }

    @Test
    fun renovarTokenConRefreshInvalidoNoBorraUnaSesionRecienIniciada() = runTest {
        val almacen = AlmacenTokensMemoria(tokensViejos())
        val gestor = crearGestor(almacen)
        val sesionNueva = Tokens("access-sesion-nueva", "refresh-sesion-nueva", 14400, SCOPES_VIEJOS)

        val resultado = conRefrescoEnVuelo(refrescoInvalido, { gestor.renovarToken(ACCESS_VIEJO) }) {
            gestor.cerrarSesion()
            almacen.guardar(sesionNueva)
        }

        assertNull(resultado)
        assertEquals(sesionNueva, almacen.leer())
    }

    private companion object {
        const val USER_ID = "12345678"
        const val ACCESS_VIEJO = "access-viejo-secreto"
        const val REFRESH_VIEJO = "refresh-viejo-secreto"
        const val ACCESS_NUEVO = "access-nuevo-secreto"
        const val REFRESH_NUEVO = "refresh-nuevo-secreto"
        val SCOPES_VIEJOS = listOf("user:read:follows", "chat:read")
        val SCOPES_TODOS = SCOPES_VIEJOS + "user:write:chat"
    }
}
