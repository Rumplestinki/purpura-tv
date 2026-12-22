package dev.purpura.tv.datos.helix

import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Headers
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ClienteHelixTest {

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
        clientId: String = CLIENT_ID_PRUEBA,
        rutaBase: String = "/helix/",
        relojSegundos: (() -> Long)? = null,
    ): ClienteHelix = if (relojSegundos == null) {
        ClienteHelix(
            cliente = clienteHttp,
            clientId = clientId,
            baseHelix = servidor.url(rutaBase),
        )
    } else {
        ClienteHelix(
            cliente = clienteHttp,
            clientId = clientId,
            baseHelix = servidor.url(rutaBase),
            relojSegundos = relojSegundos,
        )
    }

    private fun leerRecurso(ruta: String): String {
        val flujo = requireNotNull(javaClass.classLoader?.getResourceAsStream(ruta)) {
            "No se encontró el fixture: $ruta"
        }
        return flujo.bufferedReader().use { it.readText() }
    }

    @Test
    fun directosSeguidosCorrectoMapeaDirectosYCursorSiguiente() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/seguidos_paginados.json")))
        val cliente = crearCliente()

        val resultado = cliente.directosSeguidos(
            accessToken = TOKEN_PRUEBA,
            userId = "123456789",
        )

        assertTrue(resultado is ResultadoHelix.Ok)
        val pagina = (resultado as ResultadoHelix.Ok).datos
        assertEquals("eyJiIjpudWxsLCJhIjp7Ik9mZnNldCI6Mn19", pagina.cursorSiguiente)
        assertEquals(
            listOf(
                Directo(
                    login = "ibai",
                    nombreVisible = "ibai",
                    titulo = "Charlando antes del evento",
                    categoria = "Just Chatting",
                    espectadores = 48210,
                    miniaturaUrl = "https://static-cdn.jtvnw.net/previews-ttv/live_user_ibai-440x248.jpg",
                ),
                Directo(
                    login = "illojuan",
                    nombreVisible = "IlloJuan",
                    titulo = "Noche de roleplay",
                    categoria = "Grand Theft Auto V",
                    espectadores = 31500,
                    miniaturaUrl = "https://static-cdn.jtvnw.net/previews-ttv/live_user_illojuan-440x248.jpg",
                ),
            ),
            pagina.directos,
        )

        val peticion = servidor.takeRequest()
        assertEquals("GET", peticion.method)
        assertEquals("/helix/streams/followed", peticion.url.encodedPath)
        assertEquals("123456789", peticion.url.queryParameter("user_id"))
        assertEquals("100", peticion.url.queryParameter("first"))
        assertNull(peticion.url.queryParameter("after"))
    }

    @Test
    fun directosPopularesCorrectoMapeaDirectosYCursorSiguiente() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/populares.json")))
        val cliente = crearCliente()

        val resultado = cliente.directosPopulares(accessToken = TOKEN_PRUEBA)

        assertTrue(resultado is ResultadoHelix.Ok)
        val pagina = (resultado as ResultadoHelix.Ok).datos
        assertEquals("eyJiIjp7IkN1cnNvciI6Ik1RPT0ifX0", pagina.cursorSiguiente)
        assertEquals(1, pagina.directos.size)
        assertEquals("midudev", pagina.directos.first().login)
        assertEquals("Software and Game Development", pagina.directos.first().categoria)
        assertEquals(
            "https://static-cdn.jtvnw.net/previews-ttv/live_user_midudev-440x248.jpg",
            pagina.directos.first().miniaturaUrl,
        )

        val peticion = servidor.takeRequest()
        assertEquals("GET", peticion.method)
        assertEquals("/helix/streams", peticion.url.encodedPath)
        assertEquals("40", peticion.url.queryParameter("first"))
        assertNull(peticion.url.queryParameter("after"))
        assertNull(peticion.url.queryParameter("game_id"))
    }

    @Test
    fun afterYGameIdViajanEnLaUrl() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/seguidos_paginados.json")))
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/populares.json")))
        val cliente = crearCliente()

        val resultadoSeguidos = cliente.directosSeguidos(
            accessToken = TOKEN_PRUEBA,
            userId = "987654",
            cursor = "cursor-seguidos-1",
        )
        assertTrue(resultadoSeguidos is ResultadoHelix.Ok)

        val peticionSeguidos = servidor.takeRequest()
        assertEquals("/helix/streams/followed", peticionSeguidos.url.encodedPath)
        assertEquals("987654", peticionSeguidos.url.queryParameter("user_id"))
        assertEquals("100", peticionSeguidos.url.queryParameter("first"))
        assertEquals("cursor-seguidos-1", peticionSeguidos.url.queryParameter("after"))

        val resultadoPopulares = cliente.directosPopulares(
            accessToken = TOKEN_PRUEBA,
            cursor = "cursor-populares-2",
            idCategoria = "509658",
        )
        assertTrue(resultadoPopulares is ResultadoHelix.Ok)

        val peticionPopulares = servidor.takeRequest()
        assertEquals("/helix/streams", peticionPopulares.url.encodedPath)
        assertEquals("40", peticionPopulares.url.queryParameter("first"))
        assertEquals("cursor-populares-2", peticionPopulares.url.queryParameter("after"))
        assertEquals("509658", peticionPopulares.url.queryParameter("game_id"))
    }

    @Test
    fun enviaCabecerasClientIdYAuthorizationBearer() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/lista_vacia.json")))
        val cliente = crearCliente()

        val resultado = cliente.directosPopulares(accessToken = TOKEN_PRUEBA)

        assertTrue(resultado is ResultadoHelix.Ok)
        val peticion = servidor.takeRequest()
        assertEquals(CLIENT_ID_PRUEBA, peticion.headers["Client-Id"])
        assertEquals("Bearer $TOKEN_PRUEBA", peticion.headers["Authorization"])
    }

    @Test
    fun listaVaciaDevuelveOkConListaVaciaYSinCursor() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/lista_vacia.json")))
        val cliente = crearCliente()

        val resultado = cliente.directosSeguidos(
            accessToken = TOKEN_PRUEBA,
            userId = "12345",
        )

        assertTrue(resultado is ResultadoHelix.Ok)
        val pagina = (resultado as ResultadoHelix.Ok).datos
        assertTrue(pagina.directos.isEmpty())
        assertNull(pagina.cursorSiguiente)
    }

    @Test
    fun respuesta401DevuelveNoAutorizado() = runTest {
        servidor.enqueue(MockResponse(code = 401, body = leerRecurso("helix/error_401.json")))
        val cliente = crearCliente()

        val resultado = cliente.directosSeguidos(
            accessToken = TOKEN_PRUEBA,
            userId = "12345",
        )

        assertEquals(ResultadoHelix.NoAutorizado, resultado)
    }

    @Test
    fun respuesta429ConRatelimitResetDevuelveLimiteExcedidoConSegundos() = runTest {
        val ahoraSeg = 1_700_000_000L
        servidor.enqueue(
            MockResponse(
                code = 429,
                headers = Headers.headersOf("Ratelimit-Reset", (ahoraSeg + 42L).toString()),
                body = """{"error":"Too Many Requests","status":429}""",
            ),
        )
        val cliente = crearCliente(relojSegundos = { ahoraSeg })

        val resultado = cliente.directosPopulares(accessToken = TOKEN_PRUEBA)

        assertEquals(ResultadoHelix.LimiteExcedido(reintentarEnSeg = 42L), resultado)
    }

    @Test
    fun respuesta429ConResetPasadoAcotaACeroYSiFaltaEsNull() = runTest {
        val ahoraSeg = 1_700_000_100L
        servidor.enqueue(
            MockResponse(
                code = 429,
                headers = Headers.headersOf("Ratelimit-Reset", (ahoraSeg - 15L).toString()),
            ),
        )
        servidor.enqueue(MockResponse(code = 429))
        servidor.enqueue(
            MockResponse(
                code = 429,
                headers = Headers.headersOf("Ratelimit-Reset", "no-numerico"),
            ),
        )
        val cliente = crearCliente(relojSegundos = { ahoraSeg })

        assertEquals(
            ResultadoHelix.LimiteExcedido(reintentarEnSeg = 0L),
            cliente.directosPopulares(accessToken = TOKEN_PRUEBA),
        )
        assertEquals(
            ResultadoHelix.LimiteExcedido(reintentarEnSeg = null),
            cliente.directosPopulares(accessToken = TOKEN_PRUEBA),
        )
        assertEquals(
            ResultadoHelix.LimiteExcedido(reintentarEnSeg = null),
            cliente.directosPopulares(accessToken = TOKEN_PRUEBA),
        )
    }

    @Test
    fun respuesta500DevuelveErrorSinFiltrarCredenciales() = runTest {
        servidor.enqueue(MockResponse(code = 500, body = "Internal Server Error"))
        val cliente = crearCliente()

        val resultado = cliente.directosPopulares(accessToken = TOKEN_PRUEBA)

        assertTrue(resultado is ResultadoHelix.Error)
        val mensaje = (resultado as ResultadoHelix.Error).mensaje
        assertTrue(mensaje.contains("500"))
        assertFalse(mensaje.contains(TOKEN_PRUEBA))
        assertFalse(mensaje.contains(CLIENT_ID_PRUEBA))
    }

    @Test
    fun entradasInvalidasDevuelvenErrorSinHacerPeticiones() = runTest {
        val cliente = crearCliente()

        val userIdVacio = cliente.directosSeguidos(accessToken = TOKEN_PRUEBA, userId = "")
        val userIdNoNumerico = cliente.directosSeguidos(accessToken = TOKEN_PRUEBA, userId = "123abc")
        val userIdConEspacios = cliente.directosSeguidos(accessToken = TOKEN_PRUEBA, userId = " 123 ")
        val tokenVacio = cliente.directosSeguidos(accessToken = "   ", userId = "12345")
        val tokenVacioPopulares = cliente.directosPopulares(accessToken = "")

        val clienteSinClientId = crearCliente(clientId = "   ")
        val clientIdVacioSeguidos = clienteSinClientId.directosSeguidos(
            accessToken = TOKEN_PRUEBA,
            userId = "12345",
        )
        val clientIdVacioPopulares = clienteSinClientId.directosPopulares(
            accessToken = TOKEN_PRUEBA,
        )

        assertTrue(userIdVacio is ResultadoHelix.Error)
        assertTrue(userIdNoNumerico is ResultadoHelix.Error)
        assertTrue(userIdConEspacios is ResultadoHelix.Error)
        assertTrue(tokenVacio is ResultadoHelix.Error)
        assertTrue(tokenVacioPopulares is ResultadoHelix.Error)
        assertTrue(clientIdVacioSeguidos is ResultadoHelix.Error)
        assertTrue(clientIdVacioPopulares is ResultadoHelix.Error)
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun miniaturaReemplazaDimensionesYDescartaEntradasSinUserLogin() = runTest {
        val cuerpo = """
            {
              "data": [
                {
                  "user_login": "canal_valido",
                  "user_name": "Canal Valido",
                  "title": "Directo de prueba",
                  "game_name": "Chess",
                  "viewer_count": 150,
                  "thumbnail_url": "https://cdn.ejemplo.test/thumb-{width}x{height}.jpg"
                },
                {
                  "user_login": "",
                  "user_name": "Sin Login Vacio",
                  "title": "Debe descartarse",
                  "viewer_count": 50
                },
                {
                  "user_login": "   ",
                  "user_name": "Sin Login Espacios",
                  "title": "Debe descartarse",
                  "viewer_count": 25
                },
                {
                  "user_name": "Sin Campo Login",
                  "title": "Debe descartarse",
                  "viewer_count": 10
                }
              ],
              "pagination": {}
            }
        """.trimIndent()
        servidor.enqueue(MockResponse(code = 200, body = cuerpo))
        val cliente = crearCliente()

        val resultado = cliente.directosPopulares(accessToken = TOKEN_PRUEBA)

        assertTrue(resultado is ResultadoHelix.Ok)
        val pagina = (resultado as ResultadoHelix.Ok).datos
        assertEquals(1, pagina.directos.size)
        val directo = pagina.directos.first()
        assertEquals("canal_valido", directo.login)
        assertEquals("https://cdn.ejemplo.test/thumb-440x248.jpg", directo.miniaturaUrl)
        assertNull(pagina.cursorSiguiente)
    }

    @Test
    fun jsonInvalidoDevuelveError() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = "{json-roto"))
        val cliente = crearCliente()

        val resultado = cliente.directosPopulares(accessToken = TOKEN_PRUEBA)

        assertTrue(resultado is ResultadoHelix.Error)
    }

    @Test
    fun categoriasTopCorrectoMapeaCaratula285x380YCursor() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/categorias-top.json")))
        val cliente = crearCliente()

        val resultado = cliente.categoriasTop(
            accessToken = TOKEN_PRUEBA,
            cursor = "cursor-inicial",
        )

        assertTrue(resultado is ResultadoHelix.Ok)
        val pagina = (resultado as ResultadoHelix.Ok).datos
        assertEquals("eyJiIjpudWxsLCJhIjp7Ik9mZnNldCI6NDB9fQ==", pagina.cursorSiguiente)
        assertEquals(
            listOf(
                Categoria(
                    id = "509658",
                    nombre = "Just Chatting",
                    caratulaUrl = "https://static-cdn.jtvnw.net/ttv-boxart/509658-285x380.jpg",
                ),
                Categoria(
                    id = "21779",
                    nombre = "League of Legends",
                    caratulaUrl = "https://static-cdn.jtvnw.net/ttv-boxart/21779-285x380.jpg",
                ),
                Categoria(
                    id = "32982",
                    nombre = "Grand Theft Auto V",
                    caratulaUrl = null,
                ),
            ),
            pagina.categorias,
        )

        val peticion = servidor.takeRequest()
        assertEquals("GET", peticion.method)
        assertEquals("/helix/games/top", peticion.url.encodedPath)
        assertEquals("40", peticion.url.queryParameter("first"))
        assertEquals("cursor-inicial", peticion.url.queryParameter("after"))
        assertEquals(CLIENT_ID_PRUEBA, peticion.headers["Client-Id"])
        assertEquals("Bearer $TOKEN_PRUEBA", peticion.headers["Authorization"])
    }

    @Test
    fun categoriasTop401DevuelveNoAutorizado() = runTest {
        servidor.enqueue(MockResponse(code = 401, body = leerRecurso("helix/error_401.json")))
        val cliente = crearCliente()

        val resultado = cliente.categoriasTop(accessToken = TOKEN_PRUEBA)

        assertEquals(ResultadoHelix.NoAutorizado, resultado)
    }

    @Test
    fun categoriasTopDescartaEntradasSinIdONombre() = runTest {
        val cuerpo = """
            {
              "data": [
                { "id": "", "name": "Sin id", "box_art_url": "https://cdn.test/{width}x{height}.jpg" },
                { "id": "10", "name": "   ", "box_art_url": "https://cdn.test/{width}x{height}.jpg" },
                { "id": "516575", "name": "VALORANT", "box_art_url": "https://cdn.test/val-{width}x{height}.jpg" }
              ],
              "pagination": {}
            }
        """.trimIndent()
        servidor.enqueue(MockResponse(code = 200, body = cuerpo))
        val cliente = crearCliente()

        val resultado = cliente.categoriasTop(accessToken = TOKEN_PRUEBA)

        assertTrue(resultado is ResultadoHelix.Ok)
        val pagina = (resultado as ResultadoHelix.Ok).datos
        assertEquals(1, pagina.categorias.size)
        assertEquals("516575", pagina.categorias.first().id)
        assertEquals("https://cdn.test/val-285x380.jpg", pagina.categorias.first().caratulaUrl)
        assertNull(pagina.cursorSiguiente)
    }

    @Test
    fun buscarCanalesMapeaCamposEnVivoYCursor() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/busqueda-canales.json")))
        val cliente = crearCliente()

        val resultado = cliente.buscarCanales(
            accessToken = TOKEN_PRUEBA,
            consulta = "  ibai  ",
            cursor = "cursor-canales-1",
        )

        assertTrue(resultado is ResultadoHelix.Ok)
        val pagina = (resultado as ResultadoHelix.Ok).datos
        assertEquals("eyJiIjpudWxsLCJhIjp7IkN1cnNvciI6IjIwIn19", pagina.cursorSiguiente)
        assertEquals(
            listOf(
                CanalBusqueda(
                    id = "83232866",
                    login = "ibai",
                    nombreVisible = "ibai",
                    avatarUrl = "https://static-cdn.jtvnw.net/jtv_user_pictures/ibai-profile_image-300x300.png",
                    enVivo = true,
                    titulo = "Charlando con el chat",
                    categoria = "Just Chatting",
                ),
                CanalBusqueda(
                    id = "99887766",
                    login = "ibai_clips",
                    nombreVisible = "Ibai Clips",
                    avatarUrl = null,
                    enVivo = false,
                    titulo = "",
                    categoria = "",
                ),
            ),
            pagina.canales,
        )

        val peticion = servidor.takeRequest()
        assertEquals("GET", peticion.method)
        assertEquals("/helix/search/channels", peticion.url.encodedPath)
        assertEquals("ibai", peticion.url.queryParameter("query"))
        assertEquals("20", peticion.url.queryParameter("first"))
        assertEquals("cursor-canales-1", peticion.url.queryParameter("after"))
        assertEquals(CLIENT_ID_PRUEBA, peticion.headers["Client-Id"])
        assertEquals("Bearer $TOKEN_PRUEBA", peticion.headers["Authorization"])
    }

    @Test
    fun buscarCategoriasReescalaCaratula52x72A285x380YCursor() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/busqueda-categorias.json")))
        val cliente = crearCliente()

        val resultado = cliente.buscarCategorias(
            accessToken = TOKEN_PRUEBA,
            consulta = "  just  ",
            cursor = "cursor-cat-1",
        )

        assertTrue(resultado is ResultadoHelix.Ok)
        val pagina = (resultado as ResultadoHelix.Ok).datos
        assertEquals("eyJiIjpudWxsLCJhIjp7Ik9mZnNldCI6MjB9fQ==", pagina.cursorSiguiente)
        assertEquals(
            listOf(
                Categoria(
                    id = "509658",
                    nombre = "Just Chatting",
                    caratulaUrl = "https://static-cdn.jtvnw.net/ttv-boxart/509658-285x380.jpg",
                ),
                Categoria(
                    id = "21779",
                    nombre = "League of Legends",
                    caratulaUrl = "https://static-cdn.jtvnw.net/ttv-boxart/21779-285x380.jpg",
                ),
                Categoria(
                    id = "32982",
                    nombre = "Grand Theft Auto V",
                    caratulaUrl = null,
                ),
            ),
            pagina.categorias,
        )

        val peticion = servidor.takeRequest()
        assertEquals("GET", peticion.method)
        assertEquals("/helix/search/categories", peticion.url.encodedPath)
        assertEquals("just", peticion.url.queryParameter("query"))
        assertEquals("20", peticion.url.queryParameter("first"))
        assertEquals("cursor-cat-1", peticion.url.queryParameter("after"))
    }

    @Test
    fun buscarConConsultaInvalidaDevuelveErrorSinPeticion() = runTest {
        val cliente = crearCliente()
        val consultaLarga = "a".repeat(101)

        assertTrue(cliente.buscarCanales(TOKEN_PRUEBA, "") is ResultadoHelix.Error)
        assertTrue(cliente.buscarCanales(TOKEN_PRUEBA, " a ") is ResultadoHelix.Error)
        assertTrue(cliente.buscarCanales(TOKEN_PRUEBA, consultaLarga) is ResultadoHelix.Error)
        assertTrue(cliente.buscarCategorias(TOKEN_PRUEBA, "") is ResultadoHelix.Error)
        assertTrue(cliente.buscarCategorias(TOKEN_PRUEBA, "x") is ResultadoHelix.Error)
        assertTrue(cliente.buscarCategorias(TOKEN_PRUEBA, consultaLarga) is ResultadoHelix.Error)
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun buscar401DevuelveNoAutorizado() = runTest {
        servidor.enqueue(MockResponse(code = 401, body = leerRecurso("helix/error_401.json")))
        servidor.enqueue(MockResponse(code = 401, body = leerRecurso("helix/error_401.json")))
        val cliente = crearCliente()

        assertEquals(
            ResultadoHelix.NoAutorizado,
            cliente.buscarCanales(accessToken = TOKEN_PRUEBA, consulta = "ibai"),
        )
        assertEquals(
            ResultadoHelix.NoAutorizado,
            cliente.buscarCategorias(accessToken = TOKEN_PRUEBA, consulta = "valorant"),
        )
    }

    companion object {
        private const val CLIENT_ID_PRUEBA = "client-id-de-prueba"
        private const val TOKEN_PRUEBA = "token-ficticio-pr8"
    }
}
