package dev.purpura.tv.datos.actualizacion

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Instant

class ClienteActualizacionesTest {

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

    private fun cliente(instalada: String = "0.2.0") = ClienteActualizaciones(
        cliente = OkHttpClient(),
        versionInstalada = VersionApp.analizar(instalada)!!,
        urlUltimaRelease = servidor.url("/repos/Rumplestinki/purpura-tv/releases/latest"),
    )

    private fun recurso(nombre: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream("actualizacion/$nombre")) {
            "No se encontró el fixture: $nombre"
        }.bufferedReader().use { it.readText() }

    private fun responder(codigo: Int, cuerpo: String = "") {
        servidor.enqueue(MockResponse.Builder().code(codigo).body(cuerpo).build())
    }

    @Test
    fun releaseNuevaDevuelveDisponibleConApkYNovedades() = runTest {
        responder(200, recurso("release-normal.json"))

        val resultado = cliente().buscar()

        val disponible = resultado as ResultadoActualizacion.Disponible
        assertEquals(VersionApp(0, 3, 0), disponible.version)
        assertEquals(Instant.parse("2026-12-30T10:15:00Z"), disponible.fecha)
        assertTrue(disponible.novedades.contains("Novedades"))
        assertEquals("purpura-tv-0.3.0.apk", disponible.apk.nombre)
        assertEquals(12345678L, disponible.apk.tamano)
        assertEquals("a".repeat(64), disponible.apk.sha256)
        assertEquals(
            "https://github.com/Rumplestinki/purpura-tv/releases/download/v0.3.0/purpura-tv-0.3.0.apk",
            disponible.apk.url,
        )
    }

    @Test
    fun enviaCabecerasGenericasSinDatosDelUsuario() = runTest {
        responder(200, recurso("release-normal.json"))

        cliente().buscar()

        val peticion = servidor.takeRequest()
        assertEquals("application/vnd.github+json", peticion.headers["Accept"])
        assertEquals("PurpuraTV/0.2.0", peticion.headers["User-Agent"])
        assertNull(peticion.headers["Authorization"])
        assertNull(peticion.headers["Cookie"])
    }

    @Test
    fun versionIgualOMenorEstaAlDia() = runTest {
        responder(200, recurso("release-igual.json"))
        assertEquals(ResultadoActualizacion.AlDia, cliente("0.2.0").buscar())

        responder(200, recurso("release-normal.json"))
        assertEquals(ResultadoActualizacion.AlDia, cliente("0.10.0").buscar())
    }

    @Test
    fun sinApkNoSeOfrece() = runTest {
        responder(200, recurso("release-sin-apk.json"))
        assertTrue(cliente().buscar() is ResultadoActualizacion.Error)
    }

    @Test
    fun sinDigestNoSeOfrece() = runTest {
        responder(200, recurso("release-sin-digest.json"))
        assertTrue(cliente().buscar() is ResultadoActualizacion.Error)
    }

    @Test
    fun digestMalFormadoNoSeOfrece() = runTest {
        responder(200, recurso("release-normal.json").replace("sha256:" + "a".repeat(64), "sha256:1234"))
        assertTrue(cliente().buscar() is ResultadoActualizacion.Error)
    }

    @Test
    fun urlAjenaAlRepositorioNoSeOfrece() = runTest {
        responder(200, recurso("release-url-ajena.json"))
        assertTrue(cliente().buscar() is ResultadoActualizacion.Error)
    }

    @Test
    fun urlConSaltoDeDirectorioNoSeOfrece() = runTest {
        responder(
            200,
            recurso("release-normal.json").replace("/download/v0.3.0/purpura-tv-0.3.0.apk", "/download/../../x.apk"),
        )
        assertTrue(cliente().buscar() is ResultadoActualizacion.Error)
    }

    @Test
    fun noEncontradoEsSinPublicar() = runTest {
        responder(404, """{"message":"Not Found"}""")
        assertEquals(ResultadoActualizacion.SinPublicar, cliente().buscar())
    }

    @Test
    fun limiteDeConsultasEsErrorSinTratarloComoSinPublicar() = runTest {
        responder(403, """{"message":"API rate limit exceeded"}""")
        assertTrue(cliente().buscar() is ResultadoActualizacion.Error)
    }

    @Test
    fun errorDelServidorEsError() = runTest {
        responder(500)
        assertTrue(cliente().buscar() is ResultadoActualizacion.Error)
    }

    @Test
    fun jsonRotoEsError() = runTest {
        responder(200, recurso("release-roto.json"))
        assertTrue(cliente().buscar() is ResultadoActualizacion.Error)
    }

    @Test
    fun etiquetaQueNoEsVersionEsError() = runTest {
        val original = recurso("release-normal.json")
        val modificado = original.replace("\"tag_name\": \"v0.3.0\"", "\"tag_name\": \"nightly\"")
        assertNotEquals(original, modificado)
        responder(200, modificado)
        assertTrue(cliente().buscar() is ResultadoActualizacion.Error)
    }

    @Test
    fun sinConexionEsError() = runTest {
        servidor.close()
        val resultado = try {
            cliente().buscar()
        } catch (e: IOException) {
            error("No debería propagar: $e")
        }
        assertTrue(resultado is ResultadoActualizacion.Error)
    }
}
