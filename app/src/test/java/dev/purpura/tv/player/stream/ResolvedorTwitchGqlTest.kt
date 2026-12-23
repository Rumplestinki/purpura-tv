package dev.purpura.tv.player.stream

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import okhttp3.HttpUrl.Companion.toHttpUrl

class ResolvedorTwitchGqlTest {

    private lateinit var servidor: MockWebServer
    private lateinit var resolvedor: ResolvedorTwitchGql

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
        resolvedor = ResolvedorTwitchGql(
            cliente = OkHttpClient(),
            baseGql = servidor.url("/gql"),
            baseUsher = servidor.url("/"),
        )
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

    @Test
    fun tokenValidoYUsher200DevuelveDisponibleYVerificaPeticiones() = runTest {
        val cuerpoGql = leerRecurso("stream/gql_token_valido.json")
        val playlist = leerRecurso("stream/master_playlist_ejemplo.m3u8")

        servidor.enqueue(MockResponse(code = 200, body = cuerpoGql))
        servidor.enqueue(MockResponse(code = 200, body = playlist))

        val resultado = resolvedor.resolverDirecto("Ibai")

        assertTrue(resultado is ResultadoStream.Disponible)
        val disponible = resultado as ResultadoStream.Disponible
        assertEquals(4, disponible.variantes.size)
        assertEquals("1080p60", disponible.variantes.first().nombre)
        assertEquals("audio_only", disponible.variantes.last().nombre)
        assertTrue(disponible.urlMaestra.contains("/api/v2/channel/hls/ibai.m3u8"))

        assertEquals(2, servidor.requestCount)

        // Verifica petición GQL
        val peticionGql = servidor.takeRequest()
        assertEquals("POST", peticionGql.method)
        assertEquals("/gql", peticionGql.url.encodedPath)
        assertEquals(ResolvedorTwitchGql.CLIENT_ID, peticionGql.headers["Client-ID"])

        val jsonPeticion = Json.parseToJsonElement(peticionGql.body?.utf8().orEmpty()).jsonObject
        assertEquals(
            ResolvedorTwitchGql.OPERACION_PLAYBACK_ACCESS_TOKEN,
            jsonPeticion["operationName"]?.jsonPrimitive?.content,
        )
        val persistedQuery = jsonPeticion["extensions"]
            ?.jsonObject?.get("persistedQuery")?.jsonObject
        assertEquals(
            ResolvedorTwitchGql.VERSION_PERSISTED_QUERY,
            persistedQuery?.get("version")?.jsonPrimitive?.int,
        )
        assertEquals(
            ResolvedorTwitchGql.HASH_PLAYBACK_ACCESS_TOKEN,
            persistedQuery?.get("sha256Hash")?.jsonPrimitive?.content,
        )
        val variables = jsonPeticion["variables"]?.jsonObject
        assertEquals(true, variables?.get("isLive")?.jsonPrimitive?.boolean)
        assertEquals("ibai", variables?.get("login")?.jsonPrimitive?.content)
        assertEquals(false, variables?.get("isVod")?.jsonPrimitive?.boolean)
        assertEquals("", variables?.get("vodID")?.jsonPrimitive?.content)

        // Verifica petición Usher
        val peticionUsher = servidor.takeRequest()
        assertEquals("GET", peticionUsher.method)
        assertEquals("/api/v2/channel/hls/ibai.m3u8", peticionUsher.url.encodedPath)
        assertEquals("abcdef1234567890firmaficticia", peticionUsher.url.queryParameter("sig"))
        assertTrue(
            peticionUsher.url.queryParameter("token").orEmpty().contains("\"channel\":\"ibai\""),
        )
        assertEquals("true", peticionUsher.url.queryParameter("allow_source"))
        assertEquals("true", peticionUsher.url.queryParameter("allow_audio_only"))
        assertEquals("web", peticionUsher.url.queryParameter("platform"))
        assertNotNull(peticionUsher.url.queryParameter("p")?.toIntOrNull())
    }

    @Test
    fun tokenNuloDevuelveDesconectadoSinConsultarUsher() = runTest {
        val cuerpoGql = leerRecurso("stream/gql_token_null.json")
        servidor.enqueue(MockResponse(code = 200, body = cuerpoGql))

        val resultado = resolvedor.resolverDirecto("canal_offline")

        assertEquals(ResultadoStream.Desconectado, resultado)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun usher404DevuelveDesconectado() = runTest {
        val cuerpoGql = leerRecurso("stream/gql_token_valido.json")
        servidor.enqueue(MockResponse(code = 200, body = cuerpoGql))
        servidor.enqueue(MockResponse(code = 404, body = "Not Found"))

        val resultado = resolvedor.resolverDirecto("ibai")

        assertEquals(ResultadoStream.Desconectado, resultado)
        assertEquals(2, servidor.requestCount)
    }

    @Test
    fun directoConUsher403DevuelveRestringido() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = leerRecurso("stream/gql_token_valido.json")))
        servidor.enqueue(MockResponse(code = 403, body = "Forbidden"))

        assertEquals(ResultadoStream.Restringido, resolvedor.resolverDirecto("ibai"))
        assertEquals(2, servidor.requestCount)
    }

    @Test
    fun respuestaConOtroFormatoDaErrorEnVezDeDesconectado() = runTest {
        val cambiadas = listOf(
            "{}",
            "{\"data\":null}",
            "{\"data\":{}}",
            "{\"data\":{\"streamPlaybackToken\":null}}",
            "{\"data\":{\"streamPlaybackAccessToken\":{}}}",
            "{\"data\":{\"streamPlaybackAccessToken\":{\"value\":\"x\"}}}",
            "{\"data\":{\"streamPlaybackAccessToken\":{\"signature\":\"x\"}}}",
        )
        for (cuerpo in cambiadas) {
            servidor.enqueue(MockResponse(code = 200, body = cuerpo))
            assertEquals(
                cuerpo,
                ResultadoStream.Error(ResolvedorTwitchGql.MENSAJE_RESPUESTA_CAMBIADA),
                resolvedor.resolverDirecto("ibai"),
            )
        }
        assertEquals(cambiadas.size, servidor.requestCount)
    }

    @Test
    fun soloLosFallosPasajerosSeMarcanComoDeRed() = runTest {
        val esperados = mapOf(500 to true, 503 to true, 400 to false, 429 to false)
        for ((codigo, esDeRed) in esperados) {
            servidor.enqueue(MockResponse(code = codigo, body = ""))
            val enGql = resolvedor.resolverDirecto("ibai") as ResultadoStream.Error
            assertEquals("GQL $codigo", esDeRed, enGql.esDeRed)

            servidor.enqueue(MockResponse(code = 200, body = leerRecurso("stream/gql_token_valido.json")))
            servidor.enqueue(MockResponse(code = codigo, body = ""))
            val enUsher = resolvedor.resolverDirecto("ibai") as ResultadoStream.Error
            assertEquals("Usher $codigo", esDeRed, enUsher.esDeRed)
        }

        servidor.close()
        val sinConexion = resolvedor.resolverDirecto("ibai") as ResultadoStream.Error
        assertTrue(sinConexion.esDeRed)
        assertFalse((resolvedor.resolverDirecto("login inválido") as ResultadoStream.Error).esDeRed)
    }

    @Test
    fun gql500DevuelveError() = runTest {
        servidor.enqueue(MockResponse(code = 500, body = "Internal Server Error"))

        val resultado = resolvedor.resolverDirecto("ibai")

        assertTrue(resultado is ResultadoStream.Error)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun jsonInvalidoDesdeGqlDevuelveError() = runTest {
        servidor.enqueue(MockResponse(code = 200, body = "<html>no es json</html>"))

        val resultado = resolvedor.resolverDirecto("ibai")

        assertTrue(resultado is ResultadoStream.Error)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun loginInvalidoDevuelveErrorSinHacerPeticiones() = runTest {
        val loginsInvalidos = listOf(
            "",
            "canal con espacios",
            "canal-con-guion",
            "../otro",
            "a".repeat(26),
        )

        for (login in loginsInvalidos) {
            val resultado = resolvedor.resolverDirecto(login)
            assertTrue("Se esperaba Error para '$login'", resultado is ResultadoStream.Error)
        }

        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun vodValidoYUsher200DevuelveDisponibleConCalidadesYParametrosCorrectos() = runTest {
        val cuerpoGql = leerRecurso("gql/vod_token_valido.json")
        val playlist = leerRecurso("stream/master_playlist_ejemplo.m3u8")

        servidor.enqueue(MockResponse(code = 200, body = cuerpoGql))
        servidor.enqueue(MockResponse(code = 200, body = playlist))

        val resultado = resolvedor.resolver(OrigenStream.Vod("2345678901"))

        assertTrue(resultado is ResultadoStream.Disponible)
        val disponible = resultado as ResultadoStream.Disponible
        assertEquals(FormatoStream.HLS, disponible.formato)
        assertEquals(4, disponible.variantes.size)
        assertEquals("1080p60", disponible.variantes.first().nombre)
        assertTrue(disponible.urlMaestra.contains("/vod/2345678901.m3u8"))

        assertEquals(2, servidor.requestCount)

        // Verifica petición GQL para VOD
        val peticionGql = servidor.takeRequest()
        assertEquals("POST", peticionGql.method)
        assertEquals(ResolvedorTwitchGql.CLIENT_ID, peticionGql.headers["Client-ID"])
        val jsonPeticion = Json.parseToJsonElement(peticionGql.body?.utf8().orEmpty()).jsonObject
        assertEquals(
            ResolvedorTwitchGql.OPERACION_PLAYBACK_ACCESS_TOKEN,
            jsonPeticion["operationName"]?.jsonPrimitive?.content,
        )
        val variables = jsonPeticion["variables"]?.jsonObject
        assertEquals(false, variables?.get("isLive")?.jsonPrimitive?.boolean)
        assertEquals("", variables?.get("login")?.jsonPrimitive?.content)
        assertEquals(true, variables?.get("isVod")?.jsonPrimitive?.boolean)
        assertEquals("2345678901", variables?.get("vodID")?.jsonPrimitive?.content)

        // Verifica petición Usher para VOD
        val peticionUsher = servidor.takeRequest()
        assertEquals("GET", peticionUsher.method)
        assertEquals("/vod/2345678901.m3u8", peticionUsher.url.encodedPath)
        assertEquals("vodsig9876543210ficticia", peticionUsher.url.queryParameter("sig"))
        assertTrue(
            peticionUsher.url.queryParameter("token").orEmpty().contains("\"vod_id\":2345678901"),
        )
        assertEquals("true", peticionUsher.url.queryParameter("allow_source"))
        assertEquals("twitchweb", peticionUsher.url.queryParameter("player"))
        assertNotNull(peticionUsher.url.queryParameter("p")?.toIntOrNull())
    }

    @Test
    fun vodSoloSuscriptoresEnTokenDevuelveRestringidoSinConsultarUsher() = runTest {
        val cuerpoGql = leerRecurso("gql/vod_token_restringido.json")
        servidor.enqueue(MockResponse(code = 200, body = cuerpoGql))

        val resultado = resolvedor.resolver(OrigenStream.Vod("2345678902"))

        assertEquals(ResultadoStream.Restringido, resultado)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun vodBorradoEnTokenNullDevuelveNoEncontradoSinConsultarUsher() = runTest {
        val cuerpoGql = leerRecurso("gql/vod_token_null.json")
        servidor.enqueue(MockResponse(code = 200, body = cuerpoGql))

        val resultado = resolvedor.resolver(OrigenStream.Vod("2345678903"))

        assertEquals(ResultadoStream.NoEncontrado, resultado)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun vodConUsher403DevuelveRestringido() = runTest {
        val cuerpoGql = leerRecurso("gql/vod_token_valido.json")
        servidor.enqueue(MockResponse(code = 200, body = cuerpoGql))
        servidor.enqueue(MockResponse(code = 403, body = "Forbidden"))

        val resultado = resolvedor.resolver(OrigenStream.Vod("2345678901"))

        assertEquals(ResultadoStream.Restringido, resultado)
        assertEquals(2, servidor.requestCount)
    }

    @Test
    fun vodConUsher404DevuelveNoEncontrado() = runTest {
        val cuerpoGql = leerRecurso("gql/vod_token_valido.json")
        servidor.enqueue(MockResponse(code = 200, body = cuerpoGql))
        servidor.enqueue(MockResponse(code = 404, body = "Not Found"))

        val resultado = resolvedor.resolver(OrigenStream.Vod("2345678901"))

        assertEquals(ResultadoStream.NoEncontrado, resultado)
        assertEquals(2, servidor.requestCount)
    }

    @Test
    fun clipValidoDevuelveMp4ConTokenCodificadoYCalidadesOrdenadasConLaMasAltaPorDefecto() = runTest {
        val cuerpoGql = leerRecurso("gql/clip_valido.json")
        servidor.enqueue(MockResponse(code = 200, body = cuerpoGql))

        val resultado = resolvedor.resolver(OrigenStream.Clip("ClipPruebaSlug123"))

        assertTrue(resultado is ResultadoStream.Disponible)
        val disponible = resultado as ResultadoStream.Disponible
        assertEquals(FormatoStream.MP4, disponible.formato)
        assertEquals(
            listOf("1080p60", "720p60", "480p", "360p"),
            disponible.variantes.map { it.nombre },
        )
        assertEquals(disponible.variantes.first().url, disponible.urlMaestra)

        val urlPrincipal = disponible.urlMaestra.toHttpUrl()
        assertEquals("/clip-1080.mp4", urlPrincipal.encodedPath)
        assertEquals("clipsig1234567890ficticia", urlPrincipal.queryParameter("sig"))
        assertTrue(
            urlPrincipal.queryParameter("token").orEmpty().contains("\"clip_uri\""),
        )
        val queryCodificada = urlPrincipal.encodedQuery.orEmpty()
        assertTrue(queryCodificada.contains("sig=clipsig1234567890ficticia"))
        assertTrue(queryCodificada.contains("token=%7B"))
        assertFalse(queryCodificada.contains("{"))
        assertFalse(queryCodificada.contains("\""))

        assertEquals(1, servidor.requestCount)
        val peticionGql = servidor.takeRequest()
        assertEquals("POST", peticionGql.method)
        assertEquals(ResolvedorTwitchGql.CLIENT_ID, peticionGql.headers["Client-ID"])
        val jsonPeticion = Json.parseToJsonElement(peticionGql.body?.utf8().orEmpty()).jsonObject
        assertEquals(
            ResolvedorTwitchGql.OPERACION_VIDEO_ACCESS_TOKEN_CLIP,
            jsonPeticion["operationName"]?.jsonPrimitive?.content,
        )
        val persistedQuery = jsonPeticion["extensions"]
            ?.jsonObject?.get("persistedQuery")?.jsonObject
        assertEquals(
            ResolvedorTwitchGql.HASH_VIDEO_ACCESS_TOKEN_CLIP,
            persistedQuery?.get("sha256Hash")?.jsonPrimitive?.content,
        )
        assertEquals(
            "ClipPruebaSlug123",
            jsonPeticion["variables"]?.jsonObject?.get("slug")?.jsonPrimitive?.content,
        )
    }

    @Test
    fun clipInexistenteDevuelveNoEncontrado() = runTest {
        val cuerpoGql = leerRecurso("gql/clip_null.json")
        servidor.enqueue(MockResponse(code = 200, body = cuerpoGql))

        val resultado = resolvedor.resolver(OrigenStream.Clip("ClipInexistente"))

        assertEquals(ResultadoStream.NoEncontrado, resultado)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun idsInvalidosDeVodYClipDevuelvenErrorSinHacerPeticiones() = runTest {
        for (idInvalido in listOf("", "abc", "123/456", "../vod")) {
            assertTrue(resolvedor.resolver(OrigenStream.Vod(idInvalido)) is ResultadoStream.Error)
        }
        for (slugInvalido in listOf("", "clip con espacio", "../clip", "a".repeat(129))) {
            assertTrue(resolvedor.resolver(OrigenStream.Clip(slugInvalido)) is ResultadoStream.Error)
        }
        assertEquals(0, servidor.requestCount)
    }
}
