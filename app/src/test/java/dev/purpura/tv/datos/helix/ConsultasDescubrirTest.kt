package dev.purpura.tv.datos.helix

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class ConsultasDescubrirTest {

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

    private fun urlPedida(): HttpUrl = servidor.takeRequest().url

    private fun <T> ResultadoHelix<T>.datos(): T = (this as ResultadoHelix.Ok).datos

    @Test
    fun directosLeenEtiquetasIdiomaYCategoriaYToleranQueFalten() = runTest {
        responder(
            """{"data":[
                {"user_login":"uno","tags":["Español",null,""," ","Charla"],"language":"es","game_id":"509658"},
                {"user_login":"dos","tags":null,"language":"","game_id":""},
                {"user_login":"tres"}
            ]}""",
        )

        val (uno, dos, tres) = cliente.directosFiltrados(TOKEN).datos().directos

        assertEquals(listOf("Español", "Charla"), uno.etiquetas)
        assertEquals("es", uno.idioma)
        assertEquals("509658", uno.idCategoria)
        for (directo in listOf(dos, tres)) {
            assertEquals(emptyList<String>(), directo.etiquetas)
            assertNull(directo.idioma)
            assertNull(directo.idCategoria)
        }
    }

    @Test
    fun directosFiltradosRepiteCadaFiltroEnLaUrl() = runTest {
        responder("""{"data":[],"pagination":{"cursor":"c2"}}""")

        val pagina = cliente.directosFiltrados(
            accessToken = TOKEN,
            filtros = FiltrosDirectos(
                idsCategoria = listOf("1", "2", "1"),
                idiomas = listOf("es", "en"),
                idsCanal = listOf("10", "20"),
            ),
            cursor = "c1",
            limite = 500,
        ).datos()

        assertEquals("c2", pagina.cursorSiguiente)
        val url = urlPedida()
        assertEquals("/helix/streams", url.encodedPath)
        assertEquals(listOf("1", "2"), url.queryParameterValues("game_id"))
        assertEquals(listOf("es", "en"), url.queryParameterValues("language"))
        assertEquals(listOf("10", "20"), url.queryParameterValues("user_id"))
        assertEquals("c1", url.queryParameter("after"))
        assertEquals("100", url.queryParameter("first"))
    }

    @Test
    fun canalesSeguidosMapeaFechaTotalYCursor() = runTest {
        responder(
            """{"total":7,"data":[
                {"broadcaster_id":"11","broadcaster_login":"uno","broadcaster_name":"Uno",
                 "followed_at":"2026-05-24T22:22:08Z"},
                {"broadcaster_id":"12","broadcaster_login":"dos","broadcaster_name":"","followed_at":"ayer"},
                {"broadcaster_id":"13"}
            ],"pagination":{"cursor":"c2"}}""",
        )

        val pagina = cliente.canalesSeguidos(TOKEN, userId = "99", cursor = "c1").datos()

        assertEquals(
            PaginaCanalesSeguidos(
                canales = listOf(
                    CanalSeguido("11", "uno", "Uno", Instant.parse("2026-05-24T22:22:08Z")),
                    CanalSeguido("12", "dos", "dos", null),
                ),
                total = 7,
                cursorSiguiente = "c2",
            ),
            pagina,
        )
        val url = urlPedida()
        assertEquals("/helix/channels/followed", url.encodedPath)
        assertEquals("99", url.queryParameter("user_id"))
        assertEquals("100", url.queryParameter("first"))
        assertEquals("c1", url.queryParameter("after"))
    }

    @Test
    fun clipsDeCategoriaTraenSuCanalYMandanLasFechas() = runTest {
        responder(
            """{"data":[
                {"id":"ClipUno","title":"Jugada","duration":28.4,"view_count":9,"creator_name":"alguien",
                 "created_at":"2026-12-20T10:00:00Z","broadcaster_id":"11","broadcaster_name":"Uno"},
                {"id":"ClipSinCanal"}
            ],"pagination":{"cursor":"c2"}}""",
        )

        val pagina = cliente.clipsDeCategoria(
            accessToken = TOKEN,
            idCategoria = "509658",
            desde = Instant.parse("2026-12-16T10:00:00.123Z"),
            hasta = Instant.parse("2026-12-23T10:00:00Z"),
            cursor = "c1",
        ).datos()

        val clip = pagina.clips.single()
        assertEquals("ClipUno", clip.clip.id)
        assertEquals(28, clip.clip.duracionSegundos)
        assertEquals("11", clip.idCanal)
        assertEquals("Uno", clip.nombreCanal)
        assertEquals("c2", pagina.cursorSiguiente)
        val url = urlPedida()
        assertEquals("/helix/clips", url.encodedPath)
        assertEquals("509658", url.queryParameter("game_id"))
        assertEquals("2026-12-16T10:00:00Z", url.queryParameter("started_at"))
        assertEquals("2026-12-23T10:00:00Z", url.queryParameter("ended_at"))
        assertEquals("20", url.queryParameter("first"))
        assertEquals("c1", url.queryParameter("after"))
    }

    @Test
    fun videosDeCanalTraenDuenoYFecha() = runTest {
        responder(
            """{"data":[
                {"id":"2001","user_id":"11","user_login":"uno","user_name":"Uno","title":"Maratón",
                 "duration":"1h2m3s","created_at":"2026-03-10T18:30:00Z"},
                {"id":"2002","user_id":"11","user_login":"uno","published_at":"2026-03-09T18:30:00Z"},
                {"id":"2003"}
            ],"pagination":{"cursor":"c2"}}""",
        )

        val pagina = cliente.videosDeCanal(TOKEN, idCanal = "11", cursor = "c1", limite = 5).datos()

        assertEquals(listOf("2001", "2002"), pagina.videos.map { it.vod.id })
        assertEquals(listOf("Uno", "uno"), pagina.videos.map { it.nombreCanal })
        assertTrue(pagina.videos.all { it.idCanal == "11" && it.loginCanal == "uno" })
        assertEquals("1:02:03", pagina.videos.first().vod.duracion)
        assertEquals(
            listOf(Instant.parse("2026-03-10T18:30:00Z"), Instant.parse("2026-03-09T18:30:00Z")),
            pagina.videos.map { it.creadoEn },
        )
        assertEquals("c2", pagina.cursorSiguiente)
        val url = urlPedida()
        assertEquals("/helix/videos", url.encodedPath)
        assertEquals("11", url.queryParameter("user_id"))
        assertEquals("archive", url.queryParameter("type"))
        assertEquals("5", url.queryParameter("first"))
        assertEquals("c1", url.queryParameter("after"))
    }

    @Test
    fun perfilesPidenVariosIdsYLeenFotoPequenaYSocio() = runTest {
        responder(
            """{"data":[
                {"id":"11","login":"uno","broadcaster_type":"partner",
                 "profile_image_url":"https://img.example/a-profile_image-300x300.png"},
                {"id":"12","login":"dos","broadcaster_type":"affiliate","profile_image_url":""}
            ]}""",
        )

        val perfiles = cliente.perfilesDeCanales(TOKEN, listOf("11", "12")).datos()

        assertEquals(
            mapOf(
                "11" to PerfilBreve("uno", "https://img.example/a-profile_image-70x70.png", esPartner = true),
                "12" to PerfilBreve("dos", null, esPartner = false),
            ),
            perfiles,
        )
        val url = urlPedida()
        assertEquals("/helix/users", url.encodedPath)
        assertEquals(listOf("11", "12"), url.queryParameterValues("id"))
    }

    @Test
    fun fotoConOtroFormatoSeQuedaIgual() {
        assertEquals("https://img.example/a-70x70.jpeg", fotoPequena("https://img.example/a-300x300.jpeg"))
        for (rara in listOf("https://img.example/a.png", "https://img.example/a-300x300.png?v=1")) {
            assertEquals(rara, fotoPequena(rara))
        }
        assertNull(fotoPequena(" "))
    }

    @Test
    fun entradasNoValidasNoHacenPeticiones() = runTest {
        val ahora = Instant.parse("2026-12-23T10:00:00Z")
        val demasiados = (1..101).map { it.toString() }
        val resultados = listOf(
            cliente.directosFiltrados(""),
            cliente.directosFiltrados(TOKEN, FiltrosDirectos(idsCanal = demasiados)),
            cliente.directosFiltrados(TOKEN, FiltrosDirectos(idiomas = listOf(" "))),
            cliente.canalesSeguidos(TOKEN, "abc"),
            cliente.clipsDeCategoria(TOKEN, "", ahora.minusSeconds(60), ahora),
            cliente.clipsDeCategoria(TOKEN, "1", ahora, ahora),
            cliente.videosDeCanal(TOKEN, "abc"),
            cliente.perfilesDeCanales(TOKEN, emptyList()),
            cliente.perfilesDeCanales(TOKEN, demasiados),
        )

        assertTrue(resultados.all { it is ResultadoHelix.Error })
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun respuestaRotaY401SePropagan() = runTest {
        responder("no es json")
        responder("{}", codigo = 401)

        assertTrue(cliente.videosDeCanal(TOKEN, "11") is ResultadoHelix.Error)
        assertEquals(ResultadoHelix.NoAutorizado, cliente.canalesSeguidos(TOKEN, "99"))
    }

    private companion object {
        const val TOKEN = "token-ficticio"
    }
}
