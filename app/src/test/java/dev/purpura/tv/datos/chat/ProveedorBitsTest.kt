package dev.purpura.tv.datos.chat

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.ClienteHelix
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ProveedorBitsTest {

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
        clienteHttp.dispatcher.executorService.shutdown()
        clienteHttp.connectionPool.evictAll()
        servidor.close()
    }

    private fun proveedor() = ProveedorBits(
        clienteHelix = ClienteHelix(
            cliente = clienteHttp,
            clientId = "client-id-prueba",
            baseHelix = servidor.url("/helix/"),
        ),
        estadoSesion = { EstadoSesion.Conectado(login = "espectador", userId = "42", puedeEscribir = true) },
        tokenVigente = { "token-valido" },
    )

    private fun nivel(minBits: Int, color: String, animada: String?, estatica: String?): String {
        val animated = if (animada != null) """"animated":{"2":"$animada"},""" else ""
        val static = if (estatica != null) """"static":{"2":"$estatica"}""" else """"static":{}"""
        return """{"min_bits":$minBits,"id":"$minBits","color":"$color","images":{"dark":{$animated$static}}}"""
    }

    private fun cuerpo(vararg cheermotes: Pair<String, List<String>>): String =
        """{"data":[${cheermotes.joinToString(",") { (p, n) -> """{"prefix":"$p","tiers":[${n.joinToString(",")}]}""" }}]}"""

    private fun responder(cuerpoRespuesta: String, codigo: Int = 200, contador: AtomicInteger? = null) {
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                contador?.incrementAndGet()
                assertEquals("/helix/bits/cheermotes", request.url.encodedPath)
                assertEquals("123", request.url.queryParameter("broadcaster_id"))
                return MockResponse(code = codigo, body = cuerpoRespuesta)
            }
        }
    }

    private val niveles = listOf(
        nivel(1, "#979797", "https://cdn.example/cheer1.gif", "https://cdn.example/cheer1.png"),
        nivel(100, "#9c3ee8", "https://cdn.example/cheer100.gif", "https://cdn.example/cheer100.png"),
        nivel(1000, "#1db2a5", null, "https://cdn.example/cheer1000.png"),
    )

    @Test
    fun elNivelEsElDeMayorMinBitsQueNoPasaDeLaCantidad() = runTest {
        responder(cuerpo("Cheer" to niveles))
        val p = proveedor()
        p.cargarCanal("123")

        assertEquals("https://cdn.example/cheer1.png", (p.buscar("Cheer99"))?.url)
        assertEquals("https://cdn.example/cheer100.png", p.buscar("Cheer100")?.url)
        assertEquals("https://cdn.example/cheer100.png", p.buscar("Cheer999")?.url)
        // Con una sola imagen se usa esa
        assertEquals("https://cdn.example/cheer1000.png", p.buscar("Cheer1000")?.url)
        assertEquals(Segmento.Bits(200, "https://cdn.example/cheer100.png", 0xFF9C3EE8.toInt()), p.buscar("cheer200"))
    }

    @Test
    fun elPrefijoNoDistingueMayusculasYLosDesconocidosNoCambian() = runTest {
        responder(cuerpo("Cheer" to niveles, "uni" to niveles))
        val p = proveedor()
        p.cargarCanal("123")

        assertEquals(200, p.buscar("CHEER200")?.cantidad)
        assertEquals(100, p.buscar("UNI100")?.cantidad)
        assertNull(p.buscar("Raro100"))
        assertNull(p.buscar("Cheer"))
        assertNull(p.buscar("Cheer0"))
        assertNull(p.buscar("Cheer12x"))
        assertNull(p.buscar("100"))
        assertNull(p.buscar("Cheer99999999999"))
    }

    @Test
    fun descartaNivelesCuyaUrlNoEsHttps() = runTest {
        responder(
            cuerpo(
                "Cheer" to listOf(
                    nivel(1, "#979797", "http://cdn.example/a.gif", "http://cdn.example/a.png"),
                    nivel(100, "#9c3ee8", "https://cdn.example/b.gif", null),
                ),
            ),
        )
        val p = proveedor()
        p.cargarCanal("123")

        assertNull(p.buscar("Cheer50"))
        assertEquals("https://cdn.example/b.gif", p.buscar("Cheer150")?.url)
    }

    @Test
    fun conLaEstaticaHttpGanaLaAnimadaHttps() = runTest {
        responder(
            cuerpo(
                "Cheer" to listOf(
                    nivel(1, "#979797", "https://cdn.example/a.gif", "http://cdn.example/a.png"),
                ),
            ),
        )
        val p = proveedor()
        p.cargarCanal("123")

        assertEquals("https://cdn.example/a.gif", p.buscar("Cheer5")?.url)
    }

    @Test
    fun respuestaVaciaOConErrorDejaElTextoYSePuedeReintentar() = runTest {
        val peticiones = AtomicInteger(0)
        responder("""{"data":[]}""", contador = peticiones)
        val p = proveedor()
        p.cargarCanal("123")
        assertNull(p.buscar("Cheer100"))

        responder("error", codigo = 500, contador = peticiones)
        p.cargarCanal("123")
        assertNull(p.buscar("Cheer100"))

        responder(cuerpo("Cheer" to niveles), contador = peticiones)
        p.cargarCanal("123")
        assertEquals(100, p.buscar("Cheer100")?.cantidad)
        assertEquals(3, peticiones.get())

        // Ya cargado: no se vuelve a pedir
        p.cargarCanal("123")
        assertEquals(3, peticiones.get())
    }

    @Test
    fun cambiarDeCanalOLimpiarOlvidaLosCheermotes() = runTest {
        responder(cuerpo("Cheer" to niveles))
        val p = proveedor()
        p.cargarCanal("123")
        p.limpiarCanal()
        assertNull(p.buscar("Cheer100"))
    }
}
