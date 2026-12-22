package dev.purpura.tv.datos.actualizacion

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

class DescargadorApkTest {

    private lateinit var servidor: MockWebServer
    private lateinit var carpeta: File
    private val contenido = ByteArray(200_000) { (it % 251).toByte() }

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
        carpeta = Files.createTempDirectory("actualizacion").toFile()
    }

    @After
    fun limpiar() {
        servidor.close()
        carpeta.deleteRecursively()
    }

    private fun sha(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun apk(
        ruta: String = "/apk",
        tamano: Long = contenido.size.toLong(),
        sha256: String = sha(contenido),
    ) = ApkPublicado("a.apk", tamano, servidor.url(ruta).toString(), sha256)

    /** El servidor de pruebas es http: solo se acepta la primera dirección; las redirecciones deben ser https. */
    private fun descargador(
        info: InfoApk? = InfoApk("dev.purpura.tv", 5),
        permitida: ((HttpUrl) -> Boolean)? = null,
    ): DescargadorApk {
        val inicio = servidor.url("/apk")
        return DescargadorApk(
            cliente = OkHttpClient(),
            carpeta = File(carpeta, "actualizacion"),
            inspector = { info },
            paqueteEsperado = "dev.purpura.tv",
            versionCodeInstalado = 4,
            urlPermitida = permitida ?: { it.isHttps || it == inicio },
        )
    }

    private fun servir(bytes: ByteArray = contenido) {
        servidor.enqueue(MockResponse.Builder().code(200).body(okio.Buffer().write(bytes)).build())
    }

    private fun archivo() = File(File(carpeta, "actualizacion"), DescargadorApk.NOMBRE_ARCHIVO)

    private suspend fun DescargadorApk.bajar(apk: ApkPublicado, progresos: MutableList<Int> = mutableListOf()) =
        obtener(apk, { progresos += it }, {})

    @Test
    fun descargaCorrectaEntregaElArchivoYDaProgresoHasta100() = runTest {
        servir()
        val progresos = mutableListOf<Int>()
        var comprobando = false

        val r = descargador().obtener(apk(), { progresos += it }, { comprobando = true })

        assertTrue(r is ResultadoDescarga.Listo)
        assertTrue(contenido.contentEquals(archivo().readBytes()))
        assertEquals(0, progresos.first())
        assertEquals(100, progresos.last())
        assertEquals(progresos.sorted(), progresos)
        assertTrue(comprobando)
    }

    @Test
    fun shaDistintoFallaYBorraElArchivo() = runTest {
        servir()
        val r = descargador().bajar(apk(sha256 = "0".repeat(64)))
        assertEquals(ResultadoDescarga.Fallo(MotivoFallo.Danado), r)
        assertFalse(archivo().exists())
    }

    @Test
    fun tamanoAnunciadoMenorQueElRealCortaYBorra() = runTest {
        servir()
        val r = descargador().bajar(apk(tamano = contenido.size - 1L))
        assertEquals(ResultadoDescarga.Fallo(MotivoFallo.Danado), r)
        assertFalse(archivo().exists())
    }

    @Test
    fun tamanoAnunciadoMayorQueElRealFalla() = runTest {
        servir()
        val r = descargador().bajar(apk(tamano = contenido.size + 1L))
        assertEquals(ResultadoDescarga.Fallo(MotivoFallo.Danado), r)
        assertFalse(archivo().exists())
    }

    @Test
    fun cortadaAMitadFallaYBorra() = runTest {
        servidor.enqueue(
            MockResponse.Builder().code(200).body(okio.Buffer().write(contenido))
                .onResponseBody(SocketEffect.CloseSocket())
                .build(),
        )
        val r = descargador().bajar(apk())
        assertTrue(r is ResultadoDescarga.Fallo)
        assertFalse(archivo().exists())
    }

    @Test
    fun redireccionAHttpSeRechaza() = runTest {
        servidor.enqueue(
            MockResponse.Builder().code(302).addHeader("Location", servidor.url("/otro").toString()).build(),
        )
        servir()
        val r = descargador().bajar(apk())
        assertEquals(ResultadoDescarga.Fallo(MotivoFallo.Otro), r)
        assertFalse(archivo().exists())
    }

    @Test
    fun redireccionPermitidaSeSigue() = runTest {
        val destino = servidor.url("/destino")
        servidor.enqueue(MockResponse.Builder().code(302).addHeader("Location", destino.toString()).build())
        servir()
        val r = descargador(permitida = { it.encodedPath == "/apk" || it.encodedPath == "/destino" }).bajar(apk())
        assertTrue(r is ResultadoDescarga.Listo)
    }

    @Test
    fun laDireccionInicialSinHttpsNoSeAcepta() = runTest {
        servir()
        val d = DescargadorApk(OkHttpClient(), File(carpeta, "actualizacion"), { InfoApk("dev.purpura.tv", 5) }, "dev.purpura.tv", 4)
        assertEquals(ResultadoDescarga.Fallo(MotivoFallo.Otro), d.bajar(apk()))
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun paqueteAjenoSeRechazaYBorra() = runTest {
        servir()
        val r = descargador(info = InfoApk("otro.paquete", 5)).bajar(apk())
        assertEquals(ResultadoDescarga.Fallo(MotivoFallo.Danado), r)
        assertFalse(archivo().exists())
    }

    @Test
    fun versionCodeIgualOMenorSeRechaza() = runTest {
        servir()
        assertEquals(ResultadoDescarga.Fallo(MotivoFallo.Danado), descargador(info = InfoApk("dev.purpura.tv", 4)).bajar(apk()))
        servir()
        assertEquals(ResultadoDescarga.Fallo(MotivoFallo.Danado), descargador(info = InfoApk("dev.purpura.tv", 3)).bajar(apk()))
        assertFalse(archivo().exists())
    }

    @Test
    fun apkIlegibleSeRechaza() = runTest {
        servir()
        assertEquals(ResultadoDescarga.Fallo(MotivoFallo.Danado), descargador(info = null).bajar(apk()))
    }

    @Test
    fun errorHttpFalla() = runTest {
        servidor.enqueue(MockResponse.Builder().code(404).build())
        assertEquals(ResultadoDescarga.Fallo(MotivoFallo.Otro), descargador().bajar(apk()))
    }

    @Test
    fun sinServidorEsSinConexion() = runTest {
        val a = apk()
        servidor.close()
        assertEquals(ResultadoDescarga.Fallo(MotivoFallo.SinConexion), descargador().bajar(a))
    }

    @Test
    fun limpiarBorraLosRestos() {
        val dir = File(carpeta, "actualizacion").apply { mkdirs() }
        File(dir, "viejo.apk").writeText("x")
        File(dir, DescargadorApk.NOMBRE_ARCHIVO).writeText("y")

        descargador().limpiar()

        assertEquals(0, dir.listFiles()?.size)
    }
}
