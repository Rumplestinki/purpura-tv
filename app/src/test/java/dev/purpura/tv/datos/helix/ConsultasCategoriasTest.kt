package dev.purpura.tv.datos.helix

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class ConsultasCategoriasTest {

    private lateinit var servidor: MockWebServer
    private lateinit var cliente: ClienteHelix

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
        cliente = ClienteHelix(OkHttpClient(), "client-id-de-prueba", servidor.url("/helix/"))
    }

    @After
    fun limpiar() {
        servidor.close()
    }

    private fun responder(cuerpo: String, codigo: Int = 200) =
        servidor.enqueue(MockResponse(code = codigo, body = cuerpo))

    private fun <T> ResultadoHelix<T>.datos(): T = (this as ResultadoHelix.Ok).datos

    @Test
    fun porNombreMandaCadaNombreUnaVezYPoneLaCaratula() = runTest {
        responder(
            """{"data":[
                {"id":"743","name":"Chess","box_art_url":"https://img.example/743-{width}x{height}.jpg"},
                {"id":"","name":"Sin id"}
            ]}""",
        )

        val categorias = cliente.categoriasPorNombre(TOKEN, listOf("Chess", " Chess ", "Travel & Outdoors")).datos()

        assertEquals(listOf(Categoria("743", "Chess", "https://img.example/743-285x380.jpg")), categorias)
        val url = servidor.takeRequest().url
        assertEquals("/helix/games", url.encodedPath)
        assertEquals(listOf("Chess", "Travel & Outdoors"), url.queryParameterValues("name"))
    }

    @Test
    fun porIdMandaCadaId() = runTest {
        responder("""{"data":[{"id":"1","name":"Uno"}]}""")

        assertEquals(listOf(Categoria("1", "Uno", null)), cliente.categoriasPorId(TOKEN, listOf("1", "2", "1")).datos())
        assertEquals(listOf("1", "2"), servidor.takeRequest().url.queryParameterValues("id"))
    }

    @Test
    fun idsYNombresVanJuntosYNoPasanDeCien() = runTest {
        responder("""{"data":[]}""")
        val ids = (1..60).map { it.toString() }

        cliente.categoriasPorIdONombre(TOKEN, ids, (1..40).map { "Juego $it" }).datos()
        val demasiados = cliente.categoriasPorIdONombre(TOKEN, ids, (1..41).map { "Juego $it" })

        assertTrue(demasiados is ResultadoHelix.Error)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun loNoValidoNoSalePorLaRed() = runTest {
        assertTrue(cliente.categoriasPorId(TOKEN, emptyList()) is ResultadoHelix.Error)
        assertTrue(cliente.categoriasPorId(TOKEN, listOf("abc")) is ResultadoHelix.Error)
        assertTrue(cliente.categoriasPorNombre(TOKEN, listOf(" ")) is ResultadoHelix.Error)
        assertTrue(cliente.categoriasPorId("", listOf("1")) is ResultadoHelix.Error)
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun losFallosSeDistinguen() = runTest {
        responder("", codigo = 401)
        responder("", codigo = 429)
        responder("no es json")

        assertEquals(ResultadoHelix.NoAutorizado, cliente.categoriasPorId(TOKEN, listOf("1")))
        assertTrue(cliente.categoriasPorId(TOKEN, listOf("1")) is ResultadoHelix.LimiteExcedido)
        assertTrue(cliente.categoriasPorId(TOKEN, listOf("1")) is ResultadoHelix.Error)
    }

    @Test
    fun losClipsTraenSuIdiomaSiTwitchLoDice() = runTest {
        responder(
            """{"data":[
                {"id":"A","view_count":9,"broadcaster_id":"11","broadcaster_name":"Uno","language":"es"},
                {"id":"SinCanal","language":"en"},
                {"id":"B","view_count":5,"broadcaster_id":"12","broadcaster_name":"Dos"}
            ]}""",
        )

        val clips = cliente.clipsConIdioma(
            accessToken = TOKEN,
            idCategoria = "509658",
            desde = Instant.parse("2026-12-22T10:00:00.123Z"),
            hasta = Instant.parse("2026-12-23T10:00:00Z"),
        ).datos()

        assertEquals(listOf("A" to "es", "B" to null), clips.map { it.clip.clip.id to it.idioma })
        assertEquals("11", clips.first().clip.idCanal)
        val url = servidor.takeRequest().url
        assertEquals("509658", url.queryParameter("game_id"))
        assertEquals("2026-12-22T10:00:00Z", url.queryParameter("started_at"))
        assertEquals("2026-12-23T10:00:00Z", url.queryParameter("ended_at"))
    }

    private companion object {
        const val TOKEN = "token-de-prueba"
    }
}
