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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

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
}
