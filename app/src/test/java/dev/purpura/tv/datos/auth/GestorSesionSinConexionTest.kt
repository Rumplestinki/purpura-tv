package dev.purpura.tv.datos.auth

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Restauración de sesión sin red: tiempo virtual y una "Twitch" simulada con un interceptor. */
@OptIn(ExperimentalCoroutinesApi::class)
class GestorSesionSinConexionTest {

    private enum class Respuesta { Caida, Valida, RefreshInvalido, TokenCaducado }

    private class TwitchSimulada {
        @Volatile var respuesta: Respuesta = Respuesta.Caida
        @Volatile var reloj: () -> Long = { 0L }
        @Volatile var compuerta: CountDownLatch? = null
        @Volatile var compuertaRefresco: CountDownLatch? = null
        val entrada = CountDownLatch(1)
        val entradaRefresco = CountDownLatch(1)
        @Volatile var refrescos = 0
        val instantes = CopyOnWriteArrayList<Long>()
        @Volatile var terminadas = 0

        fun interceptor() = Interceptor { cadena ->
            instantes += reloj()
            compuerta?.let {
                entrada.countDown()
                it.await(10, TimeUnit.SECONDS)
            }
            val solicitud = cadena.request()
            val esRefresco = solicitud.url.encodedPath.endsWith("/token")
            if (esRefresco) {
                refrescos++
                compuertaRefresco?.let {
                    entradaRefresco.countDown()
                    it.await(10, TimeUnit.SECONDS)
                }
            }
            try {
                when {
                    respuesta == Respuesta.TokenCaducado && !esRefresco ->
                        if (solicitud.header("Authorization")?.contains(TOKENS.access) == true) {
                            construir(solicitud, 401, RECURSO_401)
                        } else {
                            construir(solicitud, 200, RECURSO_VALIDO)
                        }
                    respuesta == Respuesta.TokenCaducado -> construir(solicitud, 200, RECURSO_REFRESCO_OK)
                    respuesta == Respuesta.Caida -> throw IOException("sin red")
                    esRefresco && respuesta == Respuesta.RefreshInvalido ->
                        construir(solicitud, 400, RECURSO_REFRESH_INVALIDO)
                    esRefresco -> construir(solicitud, 200, RECURSO_REFRESCO_OK)
                    respuesta == Respuesta.Valida -> construir(solicitud, 200, RECURSO_VALIDO)
                    else -> construir(solicitud, 401, RECURSO_401)
                }
            } finally {
                terminadas++
            }
        }

        private fun construir(solicitud: Request, codigo: Int, cuerpo: String) =
            Response.Builder()
                .request(solicitud)
                .protocol(Protocol.HTTP_1_1)
                .code(codigo)
                .message("simulada")
                .body(cuerpo.toResponseBody("application/json".toMediaType()))
                .build()
    }

    private class Escenario(
        val twitch: TwitchSimulada,
        val almacen: AlmacenTokensMemoria,
        val gestor: GestorSesion,
        val estados: MutableList<EstadoSesion>,
    )

    private fun TestScope.escenario(clientId: String = "client-prueba"): Escenario {
        val twitch = TwitchSimulada().also { it.reloj = { currentTime } }
        val http = OkHttpClient.Builder().addInterceptor(twitch.interceptor()).build()
        val almacen = AlmacenTokensMemoria(TOKENS)
        val gestor = GestorSesion(
            cliente = ClienteDeviceCode(
                cliente = http,
                clientId = clientId,
                baseId = "http://twitch.prueba/".toHttpUrl(),
            ),
            almacen = almacen,
            clientId = clientId,
            scope = backgroundScope,
            dispatcherIo = UnconfinedTestDispatcher(testScheduler),
            ahoraMs = { currentTime },
        )
        val estados = CopyOnWriteArrayList<EstadoSesion>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            gestor.estado.collect { estados += it }
        }
        return Escenario(twitch, almacen, gestor, estados)
    }

    // La red simulada responde en un hilo de E/S, fuera del tiempo virtual: hay que dejarla asentarse.
    private fun TestScope.asentar(e: Escenario, terminadas: Int) {
        repeat(400) {
            runCurrent()
            if (e.twitch.terminadas >= terminadas) {
                repeat(3) {
                    Thread.sleep(5)
                    runCurrent()
                }
                return
            }
            Thread.sleep(5)
        }
    }

    private fun TestScope.avanzar(e: Escenario, ms: Long) {
        val objetivo = currentTime + ms
        var vistas = e.twitch.instantes.size
        while (currentTime < objetivo) {
            advanceTimeBy(minOf(1_000L, objetivo - currentTime))
            runCurrent()
            // Si ese paso lanzó una petición, el hilo de E/S tiene que registrarla antes del siguiente.
            Thread.sleep(PAUSA_ES_MS)
            val ahora = e.twitch.instantes.size
            if (ahora > vistas) {
                asentar(e, ahora)
                vistas = ahora
            }
        }
        runCurrent()
    }

    private suspend fun TestScope.restaurarYAsentar(e: Escenario) {
        e.gestor.restaurar()
        asentar(e, e.twitch.instantes.size)
    }

    @Test
    fun fallaDosVecesYLuegoConectaSinPasarPorSinConexion() = runTest {
        val e = escenario()
        restaurarYAsentar(e) // fallo 1, t = 0
        avanzar(e, 2_000) // fallo 2, t = 2 s
        e.twitch.respuesta = Respuesta.Valida
        avanzar(e, 4_000) // intento 3, t = 6 s: conecta

        assertEquals(listOf(0L, 2_000L, 6_000L), e.twitch.instantes.toList())
        assertTrue(e.estados.none { it is EstadoSesion.SinConexion })
        assertEquals(
            EstadoSesion.Conectado(login = "usuario_prueba", userId = "12345678", puedeEscribir = false),
            e.gestor.estado.value,
        )
        assertEquals(TOKENS, e.almacen.leer())
    }

    @Test
    fun sinRedPasaASinConexionTrasTresFallosYEsperaHastaTreintaSegundos() = runTest {
        val e = escenario()
        restaurarYAsentar(e)
        avanzar(e, 100_000)

        assertEquals(
            listOf(0L, 2_000L, 6_000L, 14_000L, 29_000L, 59_000L, 89_000L),
            e.twitch.instantes.toList(),
        )
        assertEquals(
            listOf(EstadoSesion.Restaurando, EstadoSesion.SinConexion),
            e.estados.toList(),
        )
        assertEquals(TOKENS, e.almacen.leer())

        e.twitch.respuesta = Respuesta.Valida
        avanzar(e, 30_000)

        assertTrue(e.gestor.estado.value is EstadoSesion.Conectado)
        assertEquals(TOKENS, e.almacen.leer())
        val intentos = e.twitch.instantes.size
        avanzar(e, 120_000)
        assertEquals(intentos, e.twitch.instantes.size)
    }

    @Test
    fun reintentarConexionEnMitadDeEsperaHaceUnSoloIntentoYUnSoloBucle() = runTest {
        val e = escenario()
        restaurarYAsentar(e)
        avanzar(e, 7_000)
        assertEquals(EstadoSesion.SinConexion, e.gestor.estado.value)
        assertEquals(listOf(0L, 2_000L, 6_000L), e.twitch.instantes.toList())

        e.gestor.reintentarConexion()
        asentar(e, 4)
        avanzar(e, 50_000)

        // El intento a mano va ya (7 s) y el bucle sigue con 15 s y luego 30 s; el viejo no cuenta.
        assertEquals(
            listOf(0L, 2_000L, 6_000L, 7_000L, 22_000L, 52_000L),
            e.twitch.instantes.toList(),
        )
        assertEquals(EstadoSesion.SinConexion, e.gestor.estado.value)
    }

    @Test
    fun reintentarConexionDuranteUnRefrescoAMediasLoDejaTerminar() = runTest {
        val e = escenario()
        e.twitch.respuesta = Respuesta.TokenCaducado
        e.twitch.compuertaRefresco = CountDownLatch(1)
        val trabajo: Job = launch { e.gestor.restaurar() }
        repeat(500) {
            runCurrent()
            if (e.twitch.entradaRefresco.count == 0L) return@repeat
            Thread.sleep(10)
        }
        assertEquals(0L, e.twitch.entradaRefresco.count)

        e.gestor.reintentarConexion()
        e.twitch.compuertaRefresco!!.countDown()
        asentar(e, 3)
        trabajo.join()
        avanzar(e, 60_000)

        assertEquals(1, e.twitch.refrescos)
        assertEquals("access-token-renovado-002", e.almacen.leer()?.access)
        assertEquals("refresh-token-renovado-002", e.almacen.leer()?.refresh)
        assertTrue(e.gestor.estado.value is EstadoSesion.Conectado)
        assertEquals(3, e.twitch.instantes.size)
    }

    @Test
    fun cerrarSesionParaElBucleYNoSeReanuda() = runTest {
        val e = escenario()
        restaurarYAsentar(e)
        avanzar(e, 7_000)

        e.gestor.cerrarSesion()
        e.twitch.respuesta = Respuesta.Valida
        avanzar(e, 120_000)

        assertEquals(3, e.twitch.instantes.size)
        assertEquals(EstadoSesion.SinSesion(), e.gestor.estado.value)
        assertNull(e.almacen.leer())
    }

    @Test
    fun cerrarSesionConUnIntentoAMediasIgnoraLaRespuestaTardia() = runTest {
        val e = escenario()
        e.twitch.respuesta = Respuesta.Valida
        e.twitch.compuerta = CountDownLatch(1)
        val trabajo: Job = launch { e.gestor.restaurar() }
        runCurrent()
        assertTrue(e.twitch.entrada.await(10, TimeUnit.SECONDS))

        e.gestor.cerrarSesion()
        e.twitch.compuerta!!.countDown()
        asentar(e, 1)
        trabajo.join()

        assertEquals(EstadoSesion.SinSesion(), e.gestor.estado.value)
        assertNull(e.almacen.leer())
    }

    @Test
    fun cerrarSesionConUnIntentoAMediasQueFallaNoArrancaOtroBucle() = runTest {
        val e = escenario()
        e.twitch.compuerta = CountDownLatch(1)
        val trabajo: Job = launch { e.gestor.restaurar() }
        runCurrent()
        assertTrue(e.twitch.entrada.await(10, TimeUnit.SECONDS))

        e.gestor.cerrarSesion()
        e.twitch.compuerta!!.countDown()
        asentar(e, 1)
        trabajo.join()
        avanzar(e, 120_000)

        assertEquals(1, e.twitch.instantes.size)
        assertEquals(EstadoSesion.SinSesion(), e.gestor.estado.value)
    }

    @Test
    fun iniciarSesionConUnIntentoAMediasIgnoraLaRespuestaTardia() = runTest {
        val e = escenario(clientId = "")
        e.twitch.respuesta = Respuesta.Valida
        e.twitch.compuerta = CountDownLatch(1)
        val trabajo: Job = launch { e.gestor.restaurar() }
        runCurrent()
        assertTrue(e.twitch.entrada.await(10, TimeUnit.SECONDS))

        e.gestor.iniciarSesion()
        val tras = e.gestor.estado.value
        e.twitch.compuerta!!.countDown()
        asentar(e, 1)
        trabajo.join()

        assertTrue(tras is EstadoSesion.Error)
        assertEquals(tras, e.gestor.estado.value)
        assertFalse(e.estados.any { it is EstadoSesion.Conectado })
    }

    @Test
    fun tokenNoValidoSigueComoAntesSinReintentos() = runTest {
        val e = escenario()
        e.twitch.respuesta = Respuesta.RefreshInvalido
        restaurarYAsentar(e)
        avanzar(e, 120_000)

        assertEquals(EstadoSesion.SinSesion(), e.gestor.estado.value)
        assertNull(e.almacen.leer())
        assertEquals(2, e.twitch.instantes.size)
    }

    @Test
    fun esperasDeReintentoSonDosCuatroOchoQuinceYTreinta() {
        val esperas = (1..8).map { GestorSesion.esperaReintento(it) }
        assertEquals(
            listOf(2_000L, 4_000L, 8_000L, 15_000L, 30_000L, 30_000L, 30_000L, 30_000L),
            esperas,
        )
    }

    private companion object {
        const val PAUSA_ES_MS = 5L

        val TOKENS = Tokens(
            access = "access-token-prueba-001",
            refresh = "refresh-token-prueba-001",
            expiraEnSeg = 14400,
            scopes = GestorSesion.SCOPES_POR_DEFECTO,
        )

        fun recurso(ruta: String): String {
            val flujo = requireNotNull(
                GestorSesionSinConexionTest::class.java.classLoader?.getResourceAsStream(ruta),
            ) { "No se encontró el fixture: $ruta" }
            return flujo.bufferedReader().use { it.readText() }
        }

        val RECURSO_VALIDO by lazy { recurso("auth/validate_ok.json") }
        val RECURSO_401 by lazy { recurso("auth/validate_401.json") }
        val RECURSO_REFRESCO_OK by lazy { recurso("auth/token_refresh_ok.json") }
        val RECURSO_REFRESH_INVALIDO by lazy { recurso("auth/error_invalid_refresh.json") }
    }
}
