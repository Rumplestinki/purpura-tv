package dev.purpura.tv.datos.chat

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ProveedorEmotesTest {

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

    private fun leerRecurso(ruta: String): String {
        val flujo = requireNotNull(javaClass.classLoader?.getResourceAsStream(ruta)) {
            "No se encontró el fixture: $ruta"
        }
        return flujo.bufferedReader().use { it.readText() }
    }

    private fun crearProveedor(): ProveedorEmotes = ProveedorEmotes(
        cliente = clienteHttp,
        urlBase7Tv = servidor.url("/7tv").toString(),
        urlBaseBttv = servidor.url("/bttv").toString(),
        urlBaseFfz = servidor.url("/ffz").toString(),
    )

    private fun configurarRutasCompletas(
        erroresPorRuta: Map<String, Int> = emptyMap(),
        cuerposPersonalizados: Map<String, String> = emptyMap(),
    ) {
        val respuestasPorDefecto = mapOf(
            "/7tv/emote-sets/global" to leerRecurso("chat/7tv_global.json"),
            "/7tv/users/twitch/42" to leerRecurso("chat/7tv_canal.json"),
            "/bttv/emotes/global" to leerRecurso("chat/bttv_global.json"),
            "/bttv/users/twitch/42" to leerRecurso("chat/bttv_canal.json"),
            "/ffz/set/global" to leerRecurso("chat/ffz_global.json"),
            "/ffz/room/id/42" to leerRecurso("chat/ffz_canal.json"),
        )
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val ruta = request.url.encodedPath
                erroresPorRuta[ruta]?.let { codigo ->
                    return MockResponse(code = codigo, body = "error $codigo")
                }
                cuerposPersonalizados[ruta]?.let { cuerpo ->
                    return MockResponse(code = 200, body = cuerpo)
                }
                val cuerpo = respuestasPorDefecto[ruta]
                    ?: return MockResponse(code = 404, body = "not found")
                return MockResponse(code = 200, body = cuerpo)
            }
        }
    }

    @Test
    fun respetaPrioridadEstrictaDeLasSeisFuentesYNormalizaUrls() = runTest {
        configurarRutasCompletas()
        val proveedor = crearProveedor()

        proveedor.cargarGlobales()
        proveedor.cargarCanal("42")

        // 1. Canal 7TV > Canal BTTV > Canal FFZ > Globales 7TV > Globales BTTV > Globales FFZ
        assertEquals(
            Segmento.Emote(
                nombre = "PrioridadComun",
                url = "https://cdn.7tv.app/emote/7tv-canal-1/2x.webp",
                origen = OrigenEmote.SEVEN_TV,
            ),
            proveedor.buscar("PrioridadComun"),
        )
        // 2. Canal BTTV > Canal FFZ
        assertEquals(
            Segmento.Emote(
                nombre = "ColisionCanalBttvFfz",
                url = "https://cdn.betterttv.net/emote/bttv-canal-2/2x",
                origen = OrigenEmote.BTTV,
            ),
            proveedor.buscar("ColisionCanalBttvFfz"),
        )
        // 3. Canal FFZ > Globales 7TV (y elige escala 2 cuando escala 4 es null)
        assertEquals(
            Segmento.Emote(
                nombre = "ColisionCanalFfzGlobal7Tv",
                url = "https://cdn.frankerfacez.com/emote/202/2",
                origen = OrigenEmote.FFZ,
            ),
            proveedor.buscar("ColisionCanalFfzGlobal7Tv"),
        )
        // 4. Globales 7TV > Globales BTTV
        assertEquals(
            Segmento.Emote(
                nombre = "ColisionGlobal",
                url = "https://cdn.7tv.app/emote/7tv-global-3/2x.webp",
                origen = OrigenEmote.SEVEN_TV,
            ),
            proveedor.buscar("ColisionGlobal"),
        )
        // 5. Globales BTTV > Globales FFZ
        assertEquals(
            Segmento.Emote(
                nombre = "ColisionBttvFfzGlobal",
                url = "https://cdn.betterttv.net/emote/bttv-global-3/2x",
                origen = OrigenEmote.BTTV,
            ),
            proveedor.buscar("ColisionBttvFfzGlobal"),
        )
        // 6. Globales FFZ normaliza // a https:// y escoge escala mayor (4)
        assertEquals(
            Segmento.Emote(
                nombre = "CatBag",
                url = "https://cdn.frankerfacez.com/emote/102/4",
                origen = OrigenEmote.FFZ,
            ),
            proveedor.buscar("CatBag"),
        )
        // No carga sets FFZ que no están en default_sets
        assertNull(proveedor.buscar("SetNoDefault"))
        // BTTV channelEmotes tiene prioridad sobre sharedEmotes del mismo canal
        assertEquals(
            "https://cdn.betterttv.net/emote/bttv-canal-propio/2x",
            proveedor.buscar("EmoteDobleBttv")?.url,
        )
        assertNotNull(proveedor.buscar("catJAM"))
    }

    @Test
    fun unaFuenteCon500O404OJsonInvalidoNoRompeLasDemas() = runTest {
        configurarRutasCompletas(
            erroresPorRuta = mapOf(
                "/7tv/emote-sets/global" to 500,
                "/bttv/users/twitch/42" to 404,
            ),
            cuerposPersonalizados = mapOf(
                "/ffz/set/global" to "{json roto",
            ),
        )
        val proveedor = crearProveedor()

        proveedor.cargarGlobales()
        proveedor.cargarCanal("42")

        // BTTV global sigue funcionando aunque 7TV global devolvió 500 y FFZ global JSON inválido
        assertEquals(
            OrigenEmote.BTTV,
            proveedor.buscar("SoloGlobalBttv")?.origen,
        )
        // 7TV canal y FFZ canal siguen funcionando aunque BTTV canal devolvió 404
        assertEquals(
            Segmento.Emote(
                nombre = "KEKW",
                url = "https://cdn.7tv.app/emote/7tv-canal-kekw/2x.webp",
                origen = OrigenEmote.SEVEN_TV,
            ),
            proveedor.buscar("KEKW"),
        )
        assertEquals(
            Segmento.Emote(
                nombre = "LULW",
                url = "https://cdn.frankerfacez.com/emote/203/4",
                origen = OrigenEmote.FFZ,
            ),
            proveedor.buscar("LULW"),
        )
        assertNull(proveedor.buscar("SoloGlobal7Tv"))
        assertNull(proveedor.buscar("CatBag"))
    }

    @Test
    fun integracionConParserIrcMezclandoTextoEmoteTwitchYEmote7Tv() = runTest {
        configurarRutasCompletas()
        val proveedor = crearProveedor()
        proveedor.cargarGlobales()
        proveedor.cargarCanal("42")

        val linea = "@id=int-1;display-name=Viewer;emotes=25:5-9 :viewer!viewer@viewer.tmi.twitch.tv PRIVMSG #canal :Hola Kappa esto es KEKW y CatBag genial"
        val parsed = ParserIrc.parsear(linea, proveedor) as MensajeIrc.PrivMsg

        assertEquals(
            listOf(
                Segmento.Texto("Hola "),
                Segmento.Emote(
                    nombre = "Kappa",
                    url = "https://static-cdn.jtvnw.net/emoticons/v2/25/default/dark/2.0",
                    origen = OrigenEmote.TWITCH,
                ),
                Segmento.Texto(" esto es "),
                Segmento.Emote(
                    nombre = "KEKW",
                    url = "https://cdn.7tv.app/emote/7tv-canal-kekw/2x.webp",
                    origen = OrigenEmote.SEVEN_TV,
                ),
                Segmento.Texto(" y "),
                Segmento.Emote(
                    nombre = "CatBag",
                    url = "https://cdn.frankerfacez.com/emote/102/4",
                    origen = OrigenEmote.FFZ,
                ),
                Segmento.Texto(" genial"),
            ),
            parsed.mensaje.segmentos,
        )
    }

    @Test
    fun cambiarDeCanalLimpiaLosEmotesDelCanalAnterior() = runTest {
        configurarRutasCompletas()
        val proveedor = crearProveedor()

        proveedor.cargarCanal("42")
        assertNotNull(proveedor.buscar("KEKW"))

        // Canal 99 devuelve 404 en todas las fuentes: los emotes del canal 42 deben desaparecer
        proveedor.cargarCanal("99")
        assertNull(proveedor.buscar("KEKW"))
        assertNull(proveedor.buscar("LULW"))
    }

    @Test
    fun cargarCanalInformaFalloPasajeroEn5xx429YRedPeroNoEn404() = runTest {
        // 404 no es fallo pasajero
        configurarRutasCompletas(
            erroresPorRuta = mapOf(
                "/7tv/users/twitch/42" to 404,
                "/bttv/users/twitch/42" to 404,
                "/ffz/room/id/42" to 404,
            ),
        )
        val proveedor = crearProveedor()
        assertFalse(proveedor.cargarCanal("42").huboFalloPasajero)

        // 5xx sí es fallo pasajero, y lo que cargó se usa igual
        configurarRutasCompletas(
            erroresPorRuta = mapOf(
                "/bttv/users/twitch/42" to 503,
                "/ffz/room/id/42" to 404,
            ),
        )
        assertTrue(proveedor.cargarCanal("42").huboFalloPasajero)
        assertNotNull(proveedor.buscar("KEKW"))

        // 429 sí es fallo pasajero
        configurarRutasCompletas(
            erroresPorRuta = mapOf(
                "/7tv/users/twitch/42" to 429,
                "/bttv/users/twitch/42" to 404,
                "/ffz/room/id/42" to 404,
            ),
        )
        assertTrue(proveedor.cargarCanal("42").huboFalloPasajero)

        // Error de red (servidor cerrado) sí es fallo pasajero
        val servidorCaido = MockWebServer()
        servidorCaido.start()
        val urlCaida = servidorCaido.url("/7tv").toString()
        servidorCaido.close()
        val proveedorConRedCaida = ProveedorEmotes(
            cliente = clienteHttp,
            urlBase7Tv = urlCaida,
            urlBaseBttv = servidor.url("/bttv").toString(),
            urlBaseFfz = servidor.url("/ffz").toString(),
        )
        assertTrue(proveedorConRedCaida.cargarCanal("42").huboFalloPasajero)
    }

    @Test
    fun reintentoFallidoNoBorraEmotesYaCargadosDelCanal() = runTest {
        configurarRutasCompletas(
            erroresPorRuta = mapOf(
                "/bttv/users/twitch/42" to 500,
                "/ffz/room/id/42" to 404,
            ),
        )
        val proveedor = crearProveedor()

        assertTrue(proveedor.cargarCanal("42").huboFalloPasajero)
        val kekwInicial = proveedor.buscar("KEKW")
        assertNotNull(kekwInicial)

        // Reintento en el que fallan todos los proveedores: KEKW debe seguir disponible
        configurarRutasCompletas(
            erroresPorRuta = mapOf(
                "/7tv/users/twitch/42" to 500,
                "/bttv/users/twitch/42" to 500,
                "/ffz/room/id/42" to 500,
            ),
        )
        assertTrue(proveedor.cargarCanal("42").huboFalloPasajero)
        assertEquals(kekwInicial, proveedor.buscar("KEKW"))
    }

    @Test
    fun lasGlobalesSePidenUnaVezPorFuenteYSoloSeRepiteLaQueFallo() = runTest {
        configurarRutasCompletas(erroresPorRuta = mapOf("/7tv/emote-sets/global" to 500))
        val proveedor = crearProveedor()

        assertTrue(proveedor.cargarGlobales().huboFalloPasajero)
        assertNull(proveedor.buscar("SoloGlobal7Tv"))
        assertNotNull(proveedor.buscar("SoloGlobalBttv"))

        configurarRutasCompletas()
        assertFalse(proveedor.cargarGlobales().huboFalloPasajero)
        assertNotNull(proveedor.buscar("SoloGlobal7Tv"))

        // Con las tres cargadas ya no sale ninguna petición
        assertFalse(proveedor.cargarGlobales().huboFalloPasajero)
        val peticiones = List(servidor.requestCount) { servidor.takeRequest().url.encodedPath }
        assertEquals(
            mapOf("/7tv/emote-sets/global" to 2, "/bttv/emotes/global" to 1, "/ffz/set/global" to 1),
            peticiones.groupingBy { it }.eachCount(),
        )
    }

    @Test
    fun dosCargasDeGlobalesALaVezNoRepitenPeticiones() = runTest {
        configurarRutasCompletas()
        val proveedor = crearProveedor()

        List(2) { async { proveedor.cargarGlobales() } }.awaitAll()

        assertEquals(3, servidor.requestCount)
    }

    @Test
    fun unaListaGlobalQueNoExisteONoSeLeeNoPideReintento() = runTest {
        configurarRutasCompletas(
            erroresPorRuta = mapOf("/7tv/emote-sets/global" to 404),
            cuerposPersonalizados = mapOf("/ffz/set/global" to "{json roto"),
        )

        assertFalse(crearProveedor().cargarGlobales().huboFalloPasajero)
    }
}
