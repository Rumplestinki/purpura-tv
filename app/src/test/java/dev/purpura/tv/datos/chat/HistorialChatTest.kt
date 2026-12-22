package dev.purpura.tv.datos.chat

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class HistorialChatTest {

    private lateinit var servidor: MockWebServer
    private lateinit var http: OkHttpClient

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
        http = OkHttpClient()
    }

    @After
    fun limpiar() {
        http.dispatcher.executorService.shutdown()
        http.connectionPool.evictAll()
        servidor.close()
    }

    private fun historial(
        activado: () -> Boolean = { true },
        limiteMs: Long = HistorialChat.LIMITE_TOTAL_MS,
    ) = HistorialChat(
        cliente = http,
        activado = activado,
        urlBase = servidor.url("/api/v2/recent-messages").toString(),
        limiteTotalMs = limiteMs,
        dispatcherIo = Dispatchers.IO,
    )

    private fun recurso(): String =
        checkNotNull(javaClass.classLoader.getResource("chat/historial.json")).readText()

    @Test
    fun respuestaNormalDevuelveLasLineasEnOrden() = runBlocking {
        servidor.enqueue(MockResponse(code = 200, body = recurso()))

        val lineas = historial().cargar("canalprueba")

        assertEquals(3, lineas.size)
        assertTrue(lineas.first().contains("id=id-hist-1"))
        assertTrue(lineas[1].contains("id=id-hist-2"))
        val peticion = servidor.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("/api/v2/recent-messages/canalprueba", peticion.url.encodedPath)
        assertEquals("80", peticion.url.queryParameter("limit"))
        assertEquals("true", peticion.url.queryParameter("hide_moderated_messages"))
        assertEquals("true", peticion.url.queryParameter("hide_moderation_messages"))
    }

    @Test
    fun laPeticionNoLlevaAuthorizationNiClientId() = runBlocking {
        servidor.enqueue(MockResponse(code = 200, body = recurso()))

        historial().cargar("canalprueba")

        val peticion = servidor.takeRequest(5, TimeUnit.SECONDS)!!
        val nombres = peticion.headers.names().map { it.lowercase() }
        assertNull(peticion.headers["Authorization"])
        assertNull(peticion.headers["Client-Id"])
        assertTrue("Cabeceras inesperadas: $nombres", nombres.none { it.contains("auth") || it.contains("client") || it.startsWith("x-") })
    }

    @Test
    fun errorConValorDevuelveListaVacia() = runBlocking {
        servidor.enqueue(MockResponse(code = 200, body = """{"messages":["x y z"],"error":"channel_not_joined"}"""))
        assertTrue(historial().cargar("canalprueba").isEmpty())
    }

    @Test
    fun http500DevuelveListaVacia() = runBlocking {
        servidor.enqueue(MockResponse(code = 500, body = "fallo"))
        assertTrue(historial().cargar("canalprueba").isEmpty())
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun jsonIlegibleDevuelveListaVacia() = runBlocking {
        servidor.enqueue(MockResponse(code = 200, body = "<<no es json"))
        assertTrue(historial().cargar("canalprueba").isEmpty())
    }

    @Test
    fun tiempoAgotadoDevuelveListaVaciaSinReintentar() = runBlocking {
        servidor.enqueue(
            MockResponse.Builder()
                .code(200)
                .body(recurso())
                .headersDelay(5, TimeUnit.SECONDS)
                .build(),
        )

        val inicio = System.nanoTime()
        val lineas = historial(limiteMs = 1_500).cargar("canalprueba")
        val ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio)

        assertTrue(lineas.isEmpty())
        assertTrue("Tardó demasiado: $ms ms", ms < 3_000)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun canalNoValidoNoHacePeticion() = runBlocking {
        for (canal in listOf("", "canál", "a/b", "a b", "ca?x=1", "a".repeat(40))) {
            assertTrue(historial().cargar(canal).isEmpty())
        }
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun preferenciaApagadaNoHacePeticion() = runBlocking {
        assertTrue(historial(activado = { false }).cargar("canalprueba").isEmpty())
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun cancelarLaCorrutinaCancelaLaPeticion() = runBlocking {
        servidor.enqueue(
            MockResponse.Builder().code(200).body(recurso()).headersDelay(20, TimeUnit.SECONDS).build(),
        )
        val trabajo = async(Dispatchers.Default) { historial().cargar("canalprueba") }
        servidor.takeRequest(5, TimeUnit.SECONDS)!!

        trabajo.cancel()

        withTimeout(3_000) { runCatching { trabajo.await() } }
        assertTrue(trabajo.isCancelled)
    }
}
