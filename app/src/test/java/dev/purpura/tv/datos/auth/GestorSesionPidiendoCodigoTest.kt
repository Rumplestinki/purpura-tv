package dev.purpura.tv.datos.auth

import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Pedir el código de dispositivo: señal inmediata, límite de 15 s y respuestas tardías. */
@OptIn(ExperimentalCoroutinesApi::class)
class GestorSesionPidiendoCodigoTest {

    private class Twitch {
        @Volatile var compuerta: CountDownLatch? = null
        val entrada = CountDownLatch(1)

        fun interceptor() = Interceptor { cadena ->
            val solicitud = cadena.request()
            val (codigo, cuerpo) = if (solicitud.url.encodedPath.endsWith("/device")) {
                compuerta?.let {
                    entrada.countDown()
                    it.await(10, TimeUnit.SECONDS)
                }
                200 to recurso("auth/device_ok.json")
            } else {
                400 to recurso("auth/error_bad_request_authorization_pending.json")
            }
            Response.Builder()
                .request(solicitud)
                .protocol(Protocol.HTTP_1_1)
                .code(codigo)
                .message("simulada")
                .body(cuerpo.toResponseBody("application/json".toMediaType()))
                .build()
        }
    }

    private fun TestScope.crear(twitch: Twitch): GestorSesion = GestorSesion(
        cliente = ClienteDeviceCode(
            cliente = OkHttpClient.Builder().addInterceptor(twitch.interceptor()).build(),
            clientId = "client-prueba",
            baseId = "http://twitch.prueba/".toHttpUrl(),
        ),
        almacen = AlmacenTokensMemoria(),
        clientId = "client-prueba",
        scope = backgroundScope,
        dispatcherIo = UnconfinedTestDispatcher(testScheduler),
        ahoraMs = { currentTime },
    )

    // La respuesta llega por un hilo de E/S real: se deja asentar sin mover el reloj virtual.
    private fun TestScope.asentar() {
        repeat(20) {
            Thread.sleep(10)
            runCurrent()
        }
    }

    @Test
    fun `al pulsar se ve pidiendo el codigo y con respuesta a tiempo pasa a esperar aprobacion`() = runTest {
        val gestor = crear(Twitch())

        gestor.iniciarSesion()
        assertEquals(EstadoSesion.PidiendoCodigo, gestor.estado.value)

        asentar()
        assertTrue(gestor.estado.value is EstadoSesion.EsperandoAprobacion)
    }

    @Test
    fun `sin respuesta en 15 segundos pasa a error y la respuesta tardia no cambia nada`() = runTest {
        val twitch = Twitch().apply { compuerta = CountDownLatch(1) }
        val gestor = crear(twitch)

        gestor.iniciarSesion()
        runCurrent()
        assertTrue(twitch.entrada.await(10, TimeUnit.SECONDS))
        advanceTimeBy(14_999)
        runCurrent()
        assertEquals(EstadoSesion.PidiendoCodigo, gestor.estado.value)

        advanceTimeBy(1)
        runCurrent()
        val error = EstadoSesion.Error(GestorSesion.MENSAJE_SIN_RESPUESTA_CODIGO)
        assertEquals(error, gestor.estado.value)

        twitch.compuerta!!.countDown()
        asentar()
        assertEquals(error, gestor.estado.value)
    }

    @Test
    fun `cancelar a medias vuelve a sin sesion y la respuesta tardia no cambia nada`() = runTest {
        val twitch = Twitch().apply { compuerta = CountDownLatch(1) }
        val gestor = crear(twitch)

        gestor.iniciarSesion()
        runCurrent()
        assertTrue(twitch.entrada.await(10, TimeUnit.SECONDS))
        gestor.cancelarInicio()
        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)

        twitch.compuerta!!.countDown()
        asentar()
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)
    }

    private companion object {
        fun recurso(ruta: String): String =
            requireNotNull(GestorSesionPidiendoCodigoTest::class.java.classLoader?.getResourceAsStream(ruta))
                .bufferedReader().use { it.readText() }
    }
}
