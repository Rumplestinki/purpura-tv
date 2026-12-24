package dev.purpura.tv.datos.helix

import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Headers
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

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
                    idCanal = "459331509",
                    idioma = "es",
                    idCategoria = "509658",
                ),
                Directo(
                    login = "illojuan",
                    nombreVisible = "IlloJuan",
                    titulo = "Noche de roleplay",
                    categoria = "Grand Theft Auto V",
                    espectadores = 31500,
                    miniaturaUrl = "https://static-cdn.jtvnw.net/previews-ttv/live_user_illojuan-440x248.jpg",
                    idCanal = "121059319",
                    idioma = "es",
                    idCategoria = "32982",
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
        assertEquals("19571641", pagina.directos.first().idCanal)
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
        assertNull(directo.idCanal)
        assertNull(pagina.cursorSiguiente)
    }

    @Test
    fun userIdLlegaAIdCanalYAusenteOEnBlancoEsNull() = runTest {
        val cuerpo = """
            {
              "data": [
                {
                  "user_id": "459331509",
                  "user_login": "con_id",
                  "user_name": "Con ID",
                  "viewer_count": 100
                },
                {
                  "user_id": "  12345  ",
                  "user_login": "con_espacios",
                  "user_name": "Con Espacios",
                  "viewer_count": 80
                },
                {
                  "user_id": "",
                  "user_login": "id_vacio",
                  "user_name": "ID Vacio",
                  "viewer_count": 60
                },
                {
                  "user_id": "   ",
                  "user_login": "id_blanco",
                  "user_name": "ID Blanco",
                  "viewer_count": 40
                },
                {
                  "user_login": "sin_id",
                  "user_name": "Sin ID",
                  "viewer_count": 20
                }
              ],
              "pagination": {}
            }
        """.trimIndent()
        servidor.enqueue(MockResponse(code = 200, body = cuerpo))
        val cliente = crearCliente()

        val resultado = cliente.directosPopulares(accessToken = TOKEN_PRUEBA)

        assertTrue(resultado is ResultadoHelix.Ok)
        val directos = (resultado as ResultadoHelix.Ok).datos.directos
        assertEquals(5, directos.size)
        assertEquals("459331509", directos[0].idCanal)
        assertEquals("12345", directos[1].idCanal)
        assertNull(directos[2].idCanal)
        assertNull(directos[3].idCanal)
        assertNull(directos[4].idCanal)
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
        assertNull(peticion.url.queryParameter("live_only"))
        assertEquals(CLIENT_ID_PRUEBA, peticion.headers["Client-Id"])
        assertEquals("Bearer $TOKEN_PRUEBA", peticion.headers["Authorization"])
    }

    @Test
    fun buscarCanalesIncluyeLiveOnlySoloCuandoSoloEnVivoEsVerdadero() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/busqueda-canales.json")))
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/busqueda-canales.json")))
        val cliente = crearCliente()

        val resultadoSoloEnVivo = cliente.buscarCanales(
            accessToken = TOKEN_PRUEBA,
            consulta = "minecraft",
            soloEnVivo = true,
        )
        assertTrue(resultadoSoloEnVivo is ResultadoHelix.Ok)

        val peticionSoloEnVivo = servidor.takeRequest()
        assertEquals("/helix/search/channels", peticionSoloEnVivo.url.encodedPath)
        assertEquals("minecraft", peticionSoloEnVivo.url.queryParameter("query"))
        assertEquals("true", peticionSoloEnVivo.url.queryParameter("live_only"))

        val resultadoTodos = cliente.buscarCanales(
            accessToken = TOKEN_PRUEBA,
            consulta = "minecraft",
            soloEnVivo = false,
        )
        assertTrue(resultadoTodos is ResultadoHelix.Ok)

        val peticionTodos = servidor.takeRequest()
        assertEquals("/helix/search/channels", peticionTodos.url.encodedPath)
        assertEquals("minecraft", peticionTodos.url.queryParameter("query"))
        assertNull(peticionTodos.url.queryParameter("live_only"))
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

    @Test
    fun obtenerCanalEnVivoMapeaTodosLosCampos() = runTest {
        val rutasRecibidas = CopyOnWriteArrayList<String>()
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                rutasRecibidas.add("${request.url.encodedPath}?${request.url.query}")
                return when (request.url.encodedPath) {
                    "/helix/users" -> MockResponse(code = 200, body = leerRecurso("helix/canal-users.json"))
                    "/helix/channels" -> MockResponse(code = 200, body = leerRecurso("helix/canal-info.json"))
                    "/helix/streams" -> MockResponse(code = 200, body = leerRecurso("helix/canal-stream-vivo.json"))
                    "/helix/channels/followers" -> MockResponse(
                        code = 200,
                        body = leerRecurso("helix/canal-seguidores.json"),
                    )
                    else -> MockResponse(code = 404)
                }
            }
        }
        val cliente = crearCliente()

        val resultado = cliente.obtenerCanal(accessToken = TOKEN_PRUEBA, idCanal = "83232866")

        assertTrue(resultado is ResultadoHelix.Ok)
        val perfil = (resultado as ResultadoHelix.Ok).datos
        assertEquals(
            PerfilCanal(
                id = "83232866",
                login = "canal_ejemplo",
                nombreVisible = "Canal Ejemplo",
                descripcion = "Directos de charla y videojuegos cada semana.",
                avatarUrl = "https://static-cdn.jtvnw.net/jtv_user_pictures/canal_ejemplo-profile_image-300x300.png",
                bannerUrl = "https://static-cdn.jtvnw.net/jtv_user_pictures/canal_ejemplo-channel_offline_image-1920x1080.jpeg",
                creadoEn = "2015-02-19T14:30:00Z",
                titulo = "Directo especial en vivo",
                categoria = "Just Chatting",
                enVivo = true,
                espectadores = 14250,
                seguidores = 1254300,
            ),
            perfil,
        )
        assertTrue(rutasRecibidas.contains("/helix/users?id=83232866"))
        assertTrue(rutasRecibidas.contains("/helix/channels?broadcaster_id=83232866"))
        assertTrue(rutasRecibidas.contains("/helix/streams?user_id=83232866"))
        assertTrue(rutasRecibidas.contains("/helix/channels/followers?broadcaster_id=83232866&first=1"))
    }

    @Test
    fun obtenerCanalDesconectadoYSeguidoresFallanDevuelvePerfilSinSeguidores() = runTest {
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/helix/users" -> MockResponse(code = 200, body = leerRecurso("helix/canal-users.json"))
                "/helix/channels" -> MockResponse(code = 200, body = leerRecurso("helix/canal-info.json"))
                "/helix/streams" -> MockResponse(code = 200, body = leerRecurso("helix/lista_vacia.json"))
                "/helix/channels/followers" -> MockResponse(code = 500, body = "Error interno")
                else -> MockResponse(code = 404)
            }
        }
        val cliente = crearCliente()

        val resultado = cliente.obtenerCanal(accessToken = TOKEN_PRUEBA, idCanal = "83232866")

        assertTrue(resultado is ResultadoHelix.Ok)
        val perfil = (resultado as ResultadoHelix.Ok).datos
        assertFalse(perfil.enVivo)
        assertEquals(0, perfil.espectadores)
        assertEquals("Charlando con la comunidad", perfil.titulo)
        assertEquals("Just Chatting", perfil.categoria)
        assertNull(perfil.seguidores)
    }

    /** Canal que responde bien en todo salvo `streams`, que da [respuestas] en orden (y repite la última). */
    private fun responderStreams(vararg respuestas: MockResponse): AtomicInteger {
        val consultas = AtomicInteger()
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/helix/users" -> MockResponse(code = 200, body = leerRecurso("helix/canal-users.json"))
                "/helix/channels" -> MockResponse(code = 200, body = leerRecurso("helix/canal-info.json"))
                "/helix/streams" -> respuestas[consultas.getAndIncrement().coerceAtMost(respuestas.lastIndex)]
                "/helix/channels/followers" -> MockResponse(
                    code = 200,
                    body = leerRecurso("helix/canal-seguidores.json"),
                )
                else -> MockResponse(code = 404)
            }
        }
        return consultas
    }

    @Test
    fun obtenerCanalConStreamsCaidoRepiteUnaVezYDevuelveElError() = runTest {
        val consultas = responderStreams(MockResponse(code = 503, body = "Caído"))

        val resultado = crearCliente().obtenerCanal(accessToken = TOKEN_PRUEBA, idCanal = "83232866")

        assertTrue(resultado is ResultadoHelix.Error)
        assertEquals(2, consultas.get())
    }

    @Test
    fun obtenerCanalConStreamsLimitadoDosVecesDevuelveElLimite() = runTest {
        val consultas = responderStreams(MockResponse(code = 429, body = "{}"))

        val resultado = crearCliente().obtenerCanal(accessToken = TOKEN_PRUEBA, idCanal = "83232866")

        assertTrue(resultado is ResultadoHelix.LimiteExcedido)
        assertEquals(2, consultas.get())
    }

    @Test
    fun obtenerCanalSiStreamsRespondeAlRepetirSaleEnVivo() = runTest {
        val consultas = responderStreams(
            MockResponse(code = 503, body = "Caído"),
            MockResponse(code = 200, body = leerRecurso("helix/canal-stream-vivo.json")),
        )

        val resultado = crearCliente().obtenerCanal(accessToken = TOKEN_PRUEBA, idCanal = "83232866")

        assertTrue((resultado as ResultadoHelix.Ok).datos.enVivo)
        assertEquals(2, consultas.get())
    }

    @Test
    fun listarVodsReescalaMiniaturaManejaVaciaYCursor() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/videos.json")))
        val cliente = crearCliente()

        val resultado = cliente.listarVods(
            accessToken = TOKEN_PRUEBA,
            idCanal = "83232866",
            cursor = "cursor-vod-1",
        )

        assertTrue(resultado is ResultadoHelix.Ok)
        val pagina = (resultado as ResultadoHelix.Ok).datos
        assertEquals("eyJiIjpudWxsLCJhIjp7Ik9mZnNldCI6MjB9fQ==", pagina.cursorSiguiente)
        assertEquals(
            listOf(
                Vod(
                    id = "2001",
                    titulo = "Maratón nocturno completo",
                    miniaturaUrl = "https://static-cdn.jtvnw.net/cf_vods/d1/vod2001/thumb/thumb0-320x180.jpg",
                    duracion = "1:02:03",
                    fecha = "2026-03-10T18:30:00Z",
                    vistas = 48200,
                ),
                Vod(
                    id = "2002",
                    titulo = "Directo en curso sin miniatura",
                    miniaturaUrl = null,
                    duracion = "3:07",
                    fecha = "2026-03-12T20:00:00Z",
                    vistas = 320,
                ),
            ),
            pagina.vods,
        )

        val peticion = servidor.takeRequest()
        assertEquals("GET", peticion.method)
        assertEquals("/helix/videos", peticion.url.encodedPath)
        assertEquals("83232866", peticion.url.queryParameter("user_id"))
        assertEquals("archive", peticion.url.queryParameter("type"))
        assertEquals("20", peticion.url.queryParameter("first"))
        assertEquals("cursor-vod-1", peticion.url.queryParameter("after"))
    }

    @Test
    fun listarClipsMapeaCamposYCursor() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/clips.json")))
        val cliente = crearCliente()

        val resultado = cliente.listarClips(
            accessToken = TOKEN_PRUEBA,
            idCanal = "83232866",
            cursor = "cursor-clip-1",
        )

        assertTrue(resultado is ResultadoHelix.Ok)
        val pagina = (resultado as ResultadoHelix.Ok).datos
        assertEquals("eyJiIjpudWxsLCJhIjp7IkN1cnNvciI6IjIwIn19", pagina.cursorSiguiente)
        assertEquals(
            listOf(
                Clip(
                    id = "ClipDestacadoUno",
                    titulo = "Jugada increíble en el último segundo",
                    miniaturaUrl = "https://clips-media-assets2.twitch.tv/clip-1-preview-480x272.jpg",
                    duracionSegundos = 28,
                    vistas = 9150,
                    creador = "espectador_uno",
                    fecha = "2026-03-11T15:45:00Z",
                ),
                Clip(
                    id = "ClipDestacadoDos",
                    titulo = "Risas con el chat",
                    miniaturaUrl = null,
                    duracionSegundos = 46,
                    vistas = 1200,
                    creador = "espectador_dos",
                    fecha = "2026-03-09T12:10:00Z",
                ),
            ),
            pagina.clips,
        )

        val peticion = servidor.takeRequest()
        assertEquals("GET", peticion.method)
        assertEquals("/helix/clips", peticion.url.encodedPath)
        assertEquals("83232866", peticion.url.queryParameter("broadcaster_id"))
        assertEquals("20", peticion.url.queryParameter("first"))
        assertEquals("cursor-clip-1", peticion.url.queryParameter("after"))
    }

    @Test
    fun canalVodsYClips401DevuelvenNoAutorizado() = runTest {
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse(code = 401, body = leerRecurso("helix/error_401.json"))
        }
        val cliente = crearCliente()

        assertEquals(ResultadoHelix.NoAutorizado, cliente.obtenerCanal(TOKEN_PRUEBA, "83232866"))
        assertEquals(ResultadoHelix.NoAutorizado, cliente.listarVods(TOKEN_PRUEBA, "83232866"))
        assertEquals(ResultadoHelix.NoAutorizado, cliente.listarClips(TOKEN_PRUEBA, "83232866"))
    }

    @Test
    fun listarProximosFiltraYOrdenaElCalendario() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("helix/calendario.json")))

        val resultado = clienteCalendario().listarProximos(TOKEN_PRUEBA, "83232866")

        // Fuera: cancelado, terminado, sin fin ya empezado, fecha ilegible y dentro de vacaciones.
        assertEquals(
            ResultadoHelix.Ok(
                listOf(
                    DirectoProgramado(
                        id = "en-curso",
                        inicio = Instant.parse("2026-12-22T11:00:00Z"),
                        fin = Instant.parse("2026-12-22T14:00:00Z"),
                        titulo = "Directo en curso",
                        categoria = "Just Chatting",
                    ),
                    DirectoProgramado(
                        id = "sin-fin-ni-categoria",
                        inicio = Instant.parse("2026-12-23T20:00:00Z"),
                        fin = null,
                        titulo = "Sin duración",
                        categoria = "",
                    ),
                    DirectoProgramado(
                        id = "fin-de-vacaciones",
                        inicio = Instant.parse("2027-01-02T00:00:00Z"),
                        fin = Instant.parse("2027-01-02T02:00:00Z"),
                        titulo = "",
                        categoria = "Music",
                    ),
                ),
            ),
            resultado,
        )

        val peticion = servidor.takeRequest()
        assertEquals("/helix/schedule", peticion.url.encodedPath)
        assertEquals("83232866", peticion.url.queryParameter("broadcaster_id"))
        assertEquals("10", peticion.url.queryParameter("first"))
        assertEquals("Bearer $TOKEN_PRUEBA", peticion.headers["Authorization"])
    }

    @Test
    fun listarProximosSinSegmentosOCon404DevuelveListaVacia() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = """{"data":{"segments":null,"vacation":null}}"""))
        servidor.enqueue(MockResponse(code = 404, body = """{"status":404}"""))
        val cliente = clienteCalendario()

        assertEquals(
            ResultadoHelix.Ok(emptyList<DirectoProgramado>()),
            cliente.listarProximos(TOKEN_PRUEBA, "83232866"),
        )
        assertEquals(
            ResultadoHelix.Ok(emptyList<DirectoProgramado>()),
            cliente.listarProximos(TOKEN_PRUEBA, "83232866"),
        )
    }

    @Test
    fun el404SigueSiendoErrorEnLasDemasConsultas() = runTest {
        servidor.enqueue(MockResponse(code = 404))

        assertTrue(crearCliente().listarVods(TOKEN_PRUEBA, "83232866") is ResultadoHelix.Error)
    }

    @Test
    fun listarProximosPropaga401YErrores() = runTest {
        servidor.enqueue(MockResponse(code = 401, body = leerRecurso("helix/error_401.json")))
        servidor.enqueue(MockResponse(code = 500))
        servidor.enqueue(MockResponse(code = 200, body = "no es json"))
        val cliente = clienteCalendario()

        assertEquals(ResultadoHelix.NoAutorizado, cliente.listarProximos(TOKEN_PRUEBA, "83232866"))
        assertTrue(cliente.listarProximos(TOKEN_PRUEBA, "83232866") is ResultadoHelix.Error)
        assertTrue(cliente.listarProximos(TOKEN_PRUEBA, "83232866") is ResultadoHelix.Error)
        assertTrue(cliente.listarProximos(TOKEN_PRUEBA, "id-malo") is ResultadoHelix.Error)
        assertEquals(3, servidor.requestCount)
    }

    private fun clienteCalendario() = crearCliente(
        relojSegundos = { Instant.parse("2026-12-22T12:00:00Z").epochSecond },
    )

    @Test
    fun formatearDuracionHelixConvierteCorrectamenteYRechazaInvalidos() {
        assertEquals("0:45", formatearDuracionHelix("45s"))
        assertEquals("3:07", formatearDuracionHelix("3m7s"))
        assertEquals("1:02:03", formatearDuracionHelix("1h2m3s"))
        assertEquals("2:00:00", formatearDuracionHelix("2h"))
        assertEquals("1:00:05", formatearDuracionHelix("1h5s"))
        assertEquals("", formatearDuracionHelix(""))
        assertEquals("", formatearDuracionHelix(null))
        assertEquals("", formatearDuracionHelix("invalido"))
        assertEquals("", formatearDuracionHelix("-5s"))
        assertEquals("", formatearDuracionHelix("1h2h"))
    }

    @Test
    fun obtenerInfoDirectoRespuestaNormalConsultaStreamsYUsersEnParalelo() = runTest {
        val rutas = CopyOnWriteArrayList<String>()
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                rutas.add("${request.url.encodedPath}?${request.url.query}")
                return when (request.url.encodedPath) {
                    "/helix/streams" -> MockResponse(
                        code = 200,
                        body = """
                            {
                              "data": [
                                {
                                  "user_login": "ibai",
                                  "user_name": "ibai",
                                  "title": "Charlando con el chat",
                                  "game_name": "Grand Theft Auto VI",
                                  "viewer_count": 39904,
                                  "started_at": "2026-12-22T11:13:55Z"
                                }
                              ]
                            }
                        """.trimIndent(),
                    )
                    "/helix/users" -> MockResponse(
                        code = 200,
                        body = """
                            {
                              "data": [
                                {
                                  "id": "83232866",
                                  "login": "ibai",
                                  "display_name": "Ibai",
                                  "profile_image_url": "https://cdn.ejemplo.test/ibai.png"
                                }
                              ]
                            }
                        """.trimIndent(),
                    )
                    else -> MockResponse(code = 404)
                }
            }
        }
        val cliente = crearCliente()

        val resultado = cliente.obtenerInfoDirecto(
            accessToken = TOKEN_PRUEBA,
            loginCanal = "  Ibai  ",
            incluirUsuario = true,
        )

        assertEquals(
            ResultadoHelix.Ok(
                InfoDirectoHelix(
                    nombreVisible = "Ibai",
                    avatarUrl = "https://cdn.ejemplo.test/ibai.png",
                    titulo = "Charlando con el chat",
                    categoria = "Grand Theft Auto VI",
                    espectadores = 39904,
                    iniciadoEn = Instant.parse("2026-12-22T11:13:55Z"),
                    enVivo = true,
                    usuarioCargado = true,
                    streamCargado = true,
                ),
            ),
            resultado,
        )
        assertTrue(rutas.contains("/helix/streams?user_login=ibai"))
        assertTrue(rutas.contains("/helix/users?login=ibai"))
    }

    @Test
    fun obtenerInfoDirectoSinIncluirUsuarioSoloConsultaStreams() = runTest {
        servidor.enqueue(
            MockResponse(
                code = 200,
                body = """
                    {
                      "data": [
                        {
                          "user_name": "Ibai",
                          "title": "Nuevo titulo",
                          "game_name": "Just Chatting",
                          "viewer_count": 41200,
                          "started_at": "2026-12-22T11:13:55Z"
                        }
                      ]
                    }
                """.trimIndent(),
            ),
        )
        val cliente = crearCliente()

        val resultado = cliente.obtenerInfoDirecto(
            accessToken = TOKEN_PRUEBA,
            loginCanal = "ibai",
            incluirUsuario = false,
        )

        assertEquals(
            ResultadoHelix.Ok(
                InfoDirectoHelix(
                    nombreVisible = "Ibai",
                    avatarUrl = null,
                    titulo = "Nuevo titulo",
                    categoria = "Just Chatting",
                    espectadores = 41200,
                    iniciadoEn = Instant.parse("2026-12-22T11:13:55Z"),
                    enVivo = true,
                    usuarioCargado = false,
                    streamCargado = true,
                ),
            ),
            resultado,
        )
        assertEquals(1, servidor.requestCount)
        val peticion = servidor.takeRequest()
        assertEquals("/helix/streams", peticion.url.encodedPath)
        assertEquals("ibai", peticion.url.queryParameter("user_login"))
    }

    @Test
    fun obtenerInfoDirectoCanalDesconectadoDevuelveListaVaciaSinCamposDeDirecto() = runTest {
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/helix/streams" -> MockResponse(code = 200, body = leerRecurso("helix/lista_vacia.json"))
                "/helix/users" -> MockResponse(
                    code = 200,
                    body = """
                        {
                          "data": [
                            {
                              "login": "canal_off",
                              "display_name": "Canal Off",
                              "profile_image_url": "https://cdn.ejemplo.test/off.png"
                            }
                          ]
                        }
                    """.trimIndent(),
                )
                else -> MockResponse(code = 404)
            }
        }
        val cliente = crearCliente()

        val resultado = cliente.obtenerInfoDirecto(
            accessToken = TOKEN_PRUEBA,
            loginCanal = "canal_off",
            incluirUsuario = true,
        )

        assertEquals(
            ResultadoHelix.Ok(
                InfoDirectoHelix(
                    nombreVisible = "Canal Off",
                    avatarUrl = "https://cdn.ejemplo.test/off.png",
                    titulo = null,
                    categoria = null,
                    espectadores = null,
                    iniciadoEn = null,
                    enVivo = false,
                    usuarioCargado = true,
                    streamCargado = true,
                ),
            ),
            resultado,
        )
    }

    @Test
    fun obtenerInfoDirecto401DevuelveNoAutorizado() = runTest {
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/helix/streams" -> MockResponse(code = 401, body = leerRecurso("helix/error_401.json"))
                "/helix/users" -> MockResponse(code = 200, body = leerRecurso("helix/lista_vacia.json"))
                else -> MockResponse(code = 404)
            }
        }
        val cliente = crearCliente()

        assertEquals(
            ResultadoHelix.NoAutorizado,
            cliente.obtenerInfoDirecto(TOKEN_PRUEBA, "ibai", incluirUsuario = true),
        )
        assertEquals(
            ResultadoHelix.NoAutorizado,
            cliente.obtenerInfoDirecto(TOKEN_PRUEBA, "ibai", incluirUsuario = false),
        )

        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/helix/streams" -> MockResponse(code = 200, body = leerRecurso("helix/lista_vacia.json"))
                "/helix/users" -> MockResponse(code = 401, body = leerRecurso("helix/error_401.json"))
                else -> MockResponse(code = 404)
            }
        }
        assertEquals(
            ResultadoHelix.NoAutorizado,
            cliente.obtenerInfoDirecto(TOKEN_PRUEBA, "ibai", incluirUsuario = true),
        )
    }

    @Test
    fun obtenerInfoDirectoCamposAusentesYStartedAtInvalidoNoFalla() = runTest {
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/helix/streams" -> MockResponse(
                    code = 200,
                    body = """
                        {
                          "data": [
                            {
                              "user_login": "canal_incompleto",
                              "title": "   ",
                              "game_name": "",
                              "started_at": "fecha-no-valida"
                            }
                          ]
                        }
                    """.trimIndent(),
                )
                "/helix/users" -> MockResponse(
                    code = 200,
                    body = """
                        {
                          "data": [
                            {
                              "login": "canal_incompleto",
                              "display_name": "   ",
                              "profile_image_url": ""
                            }
                          ]
                        }
                    """.trimIndent(),
                )
                else -> MockResponse(code = 404)
            }
        }
        val cliente = crearCliente()

        val resultado = cliente.obtenerInfoDirecto(
            accessToken = TOKEN_PRUEBA,
            loginCanal = "canal_incompleto",
            incluirUsuario = true,
        )

        assertEquals(
            ResultadoHelix.Ok(
                InfoDirectoHelix(
                    nombreVisible = null,
                    avatarUrl = null,
                    titulo = null,
                    categoria = null,
                    espectadores = null,
                    iniciadoEn = null,
                    enVivo = true,
                    usuarioCargado = true,
                    streamCargado = true,
                ),
            ),
            resultado,
        )
    }

    @Test
    fun insigniasGlobalesYCanalMapeanSetVersionYDescartanUrlsAjenas() = runTest {
        val cuerpo = """
            {
              "data": [
                {
                  "set_id": "moderator",
                  "versions": [
                    {
                      "id": "1",
                      "image_url_1x": "https://static-cdn.jtvnw.net/badges/v1/mod/1",
                      "image_url_2x": "https://static-cdn.jtvnw.net/badges/v1/mod/2"
                    }
                  ]
                },
                {
                  "set_id": "vip",
                  "versions": [
                    {
                      "id": "1",
                      "image_url_2x": "http://static-cdn.jtvnw.net/badges/v1/insegura/2"
                    },
                    {
                      "id": "2",
                      "image_url_2x": "https://otro-host.example/badges/v1/ajena/2"
                    }
                  ]
                },
                {
                  "set_id": "subscriber",
                  "versions": [
                    {
                      "id": "12",
                      "image_url_2x": "https://static-cdn.jtvnw.net/badges/v1/sub12/2"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        servidor.enqueue(MockResponse(code = 200, body = cuerpo))
        servidor.enqueue(MockResponse(code = 200, body = cuerpo))
        val cliente = crearCliente()

        val resGlobal = cliente.insigniasGlobales(accessToken = TOKEN_PRUEBA)
        assertEquals(
            ResultadoHelix.Ok(
                mapOf(
                    "moderator/1" to "https://static-cdn.jtvnw.net/badges/v1/mod/2",
                    "subscriber/12" to "https://static-cdn.jtvnw.net/badges/v1/sub12/2",
                ),
            ),
            resGlobal,
        )
        val petGlobal = servidor.takeRequest()
        assertEquals("GET", petGlobal.method)
        assertEquals("/helix/chat/badges/global", petGlobal.url.encodedPath)
        assertEquals("Bearer $TOKEN_PRUEBA", petGlobal.headers["Authorization"])
        assertEquals(CLIENT_ID_PRUEBA, petGlobal.headers["Client-Id"])

        val resCanal = cliente.insigniasCanal(accessToken = TOKEN_PRUEBA, idCanal = "83232866")
        assertTrue(resCanal is ResultadoHelix.Ok)
        val petCanal = servidor.takeRequest()
        assertEquals("GET", petCanal.method)
        assertEquals("/helix/chat/badges", petCanal.url.encodedPath)
        assertEquals("83232866", petCanal.url.queryParameter("broadcaster_id"))
    }

    @Test
    fun insigniasValidaEntradasYNoFiltraTokensEnErrores() = runTest {
        servidor.enqueue(MockResponse(code = 401, body = leerRecurso("helix/error_401.json")))
        servidor.enqueue(MockResponse(code = 500, body = "fallo interno"))
        val cliente = crearCliente()

        assertTrue(cliente.insigniasCanal(TOKEN_PRUEBA, "no-numerico") is ResultadoHelix.Error)
        assertEquals(0, servidor.requestCount)

        assertEquals(ResultadoHelix.NoAutorizado, cliente.insigniasGlobales(TOKEN_PRUEBA))
        val err = cliente.insigniasCanal(TOKEN_PRUEBA, "12345") as ResultadoHelix.Error
        assertFalse(err.mensaje.contains(TOKEN_PRUEBA))
        assertFalse(err.mensaje.contains(CLIENT_ID_PRUEBA))
    }

    companion object {
        private const val CLIENT_ID_PRUEBA = "client-id-de-prueba"
        private const val TOKEN_PRUEBA = "token-ficticio-pr8"
    }
}
