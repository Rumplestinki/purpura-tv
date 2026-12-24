package dev.purpura.tv.datos.catalogo

import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
import java.time.Instant
import java.util.concurrent.TimeUnit

class ClienteCatalogoWebTest {

    private lateinit var servidor: MockWebServer

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
    }

    @After
    fun limpiar() {
        servidor.close()
    }

    private fun cliente(limiteTotalMs: Long = 4_000L) = ClienteCatalogoWeb(
        cliente = OkHttpClient(),
        urlGql = servidor.url("/gql"),
        limiteTotalMs = limiteTotalMs,
        ahora = { Instant.parse("2026-12-23T12:00:00Z") },
    )

    private fun responder(cuerpo: String, codigo: Int = 200) {
        servidor.enqueue(MockResponse(code = codigo, body = cuerpo))
    }

    private fun variables(peticion: RecordedRequest): JsonObject =
        Json.parseToJsonElement(requireNotNull(peticion.body).utf8())
            .jsonObject.getValue("variables").jsonObject

    @Test
    fun categoriasDecodificaEspectadoresEtiquetasYMarcaNuevo() = runTest {
        responder(
            """{"data":{"games":{"edges":[
              {"node":{"id":"1","name":"Game One","displayName":"Juego Uno","viewersCount":1200,
               "boxArtURL":"https://img.example/1.jpg","originalReleaseDate":"2026-12-11T00:00:00Z",
               "tags":[{"id":"t1","localizedName":"RPG"},{"id":"t2","localizedName":""}]}},
              {"node":{"id":"2","displayName":"Juego Dos","viewersCount":9,
               "originalReleaseDate":"2026-11-19T00:00:00Z","tags":[]}},
              {"node":{"id":"3","displayName":"Futuro","originalReleaseDate":"2027-01-15T00:00:00Z"}}
            ]}},"extensions":{"requestID":"x"}}""",
        )

        val categorias = requireNotNull(cliente().categorias(FiltroCategorias()))

        assertEquals(
            CategoriaCatalogo(
                id = "1",
                nombre = "Juego Uno",
                caratulaUrl = "https://img.example/1.jpg",
                espectadores = 1200,
                etiquetas = listOf(EtiquetaCatalogo("t1", "RPG")),
                esNueva = true,
            ),
            categorias.first(),
        )
        assertEquals(listOf(true, false, false), categorias.map { it.esNueva })
    }

    @Test
    fun camposNulosOAusentesNoRompenLaLista() = runTest {
        responder(
            """{"data":{"games":{"edges":[null,{"node":null},{"node":{"id":null,"displayName":"Sin id"}},
              {"node":{"id":"5","name":"Solo nombre","displayName":null,"viewersCount":null,
               "boxArtURL":null,"originalReleaseDate":"no es fecha","tags":null}}]}}}""",
        )

        assertEquals(
            listOf(CategoriaCatalogo(id = "5", nombre = "Solo nombre", caratulaUrl = null)),
            cliente().categorias(FiltroCategorias()),
        )
    }

    @Test
    fun categoriasEnviaEtiquetasYOrdenSinDatosDeCuenta() = runTest {
        responder("""{"data":{"games":{"edges":[]}}}""")

        assertEquals(
            emptyList<CategoriaCatalogo>(),
            cliente().categorias(FiltroCategorias(listOf("t1", "t2"))),
        )

        val peticion = servidor.takeRequest()
        val opciones = variables(peticion).getValue("opciones").jsonObject
        assertEquals("VIEWER_COUNT", opciones.getValue("sort").jsonPrimitive.content)
        assertEquals(
            listOf("t1", "t2"),
            opciones.getValue("tags").jsonArray.map { it.jsonPrimitive.content },
        )
        assertEquals("es-ES", peticion.headers["Accept-Language"])
    }

    @Test
    fun ningunaPeticionLlevaAuthorization() = runTest {
        repeat(4) { responder("""{"data":{}}""") }
        val cliente = cliente()

        cliente.categorias(FiltroCategorias())
        cliente.etiquetas()
        cliente.directos(FiltroDirectos())
        cliente.directos(FiltroDirectos(idCategoria = "1"))

        repeat(4) {
            val peticion = servidor.takeRequest()
            assertNull(peticion.headers["Authorization"])
            assertNull(peticion.headers["Cookie"])
        }
    }

    @Test
    fun directosDeCategoriaEnviaFiltrosYDecodificaLosDatosDeLaWeb() = runTest {
        responder(
            """{"data":{"game":{"streams":{"edges":[{"node":{"title":"Hola","viewersCount":7,
              "previewImageURL":"https://img.example/p.jpg",
              "broadcaster":{"id":"10","login":"canal_a","displayName":"Canal A",
               "profileImageURL":"https://img.example/a.png","roles":{"isPartner":true},
               "broadcastSettings":{"language":"ES"}},
              "game":{"id":"1","displayName":"Juego Uno"},"freeformTags":[{"name":"Español"}]}},
              {"node":{"title":"Sin canal","broadcaster":null}}]}}}}""",
        )

        val directos = requireNotNull(
            cliente().directos(
                FiltroDirectos("1", IdiomaDirecto.ESPANOL, " Español ", OrdenDirectos.RECIENTES),
            ),
        )

        val unico = directos.single()
        assertEquals("canal_a", unico.login)
        assertEquals("Juego Uno", unico.categoria)
        assertEquals("https://img.example/a.png", unico.avatarUrl)
        assertEquals(listOf("Español"), unico.etiquetas)
        assertEquals("es", unico.idioma)
        assertEquals("1", unico.idCategoria)
        assertEquals(true, unico.esPartner)

        val variables = variables(servidor.takeRequest())
        val opciones = variables.getValue("opciones").jsonObject
        assertEquals("1", variables.getValue("id").jsonPrimitive.content)
        assertEquals("RECENT", opciones.getValue("sort").jsonPrimitive.content)
        assertEquals("ES", opciones.getValue("broadcasterLanguages").jsonArray.single().jsonPrimitive.content)
        assertEquals("Español", opciones.getValue("freeformTags").jsonArray.single().jsonPrimitive.content)
    }

    @Test
    fun directosDeTodoTwitchNoPasaDelLimiteNiEnviaFiltrosVacios() = runTest {
        responder("""{"data":{"streams":{"edges":[]}}}""")

        assertEquals(emptyList<Directo>(), cliente().directos(FiltroDirectos()))

        val variables = variables(servidor.takeRequest())
        assertEquals(30, variables.getValue("limite").jsonPrimitive.int)
        assertFalse("id" in variables)
        assertEquals(setOf("sort"), variables.getValue("opciones").jsonObject.keys)
    }

    @Test
    fun errorHttpIntegridadYFormatosInesperadosDevuelvenNull() = runTest {
        val respuestas = listOf(
            400 to "{}",
            503 to "",
            200 to "<html></html>",
            200 to "[]",
            200 to """{"data":{"games":{"edges":"otra cosa"}}}""",
            200 to """{"data":{"games":{"edges":[{"node":{"otro":1}}]}}}""",
            200 to """{"errors":[{"message":"failed integrity check"}],"data":{"games":null}}""",
        )
        val cliente = cliente()
        for ((codigo, cuerpo) in respuestas) {
            responder(cuerpo, codigo)
            assertNull(cuerpo, cliente.categorias(FiltroCategorias()))
        }
    }

    @Test
    fun siTardaDemasiadoDevuelveNull() = runTest {
        servidor.enqueue(
            MockResponse.Builder()
                .headersDelay(5, TimeUnit.SECONDS)
                .body("""{"data":{"games":{"edges":[]}}}""")
                .build(),
        )

        assertNull(cliente(limiteTotalMs = 200L).categorias(FiltroCategorias()))
    }

    @Test
    fun etiquetasDescartaLasQueNoTienenNombre() = runTest {
        responder(
            """{"data":{"searchCategoryTags":[{"id":"t1","localizedName":"Acción"},
              {"id":"t2","localizedName":""},{"id":"t1","localizedName":"Acción"}]}}""",
        )

        val etiquetas = cliente().etiquetas()

        assertEquals(listOf(EtiquetaCatalogo("t1", "Acción")), etiquetas)
        assertTrue(servidor.takeRequest().body!!.utf8().contains("searchCategoryTags"))
    }
}
