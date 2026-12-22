package dev.purpura.tv.player

import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResultadoStream
import dev.purpura.tv.player.stream.VarianteStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EstadoReproductorTest {

    @Test
    fun `disponible con variantes pasa a reproduciendo con url maestra`() {
        val urlMaestra = "https://usher.ttvnw.net/api/v2/channel/hls/ejemplo.m3u8"
        val resultado = ResultadoStream.Disponible(
            urlMaestra = urlMaestra,
            variantes = listOf(
                VarianteStream(
                    nombre = "1080p60",
                    ancho = 1920,
                    alto = 1080,
                    bitrate = 6_000_000,
                    fps = 60.0,
                    url = "https://video-weaver.example/1080p60.m3u8",
                ),
            ),
        )

        assertEquals(EstadoReproductor.Reproduciendo(urlMaestra), resultado.aEstado())
    }

    @Test
    fun `desconectado pasa a estado desconectado`() {
        assertEquals(EstadoReproductor.Desconectado, ResultadoStream.Desconectado.aEstado())
    }

    @Test
    fun `error conserva el motivo`() {
        val motivo = "Error HTTP 503 al consultar Usher"
        assertEquals(EstadoReproductor.Error(motivo), ResultadoStream.Error(motivo).aEstado())
    }

    @Test
    fun `disponible sin variantes tambien pasa a reproduciendo con url maestra`() {
        val urlMaestra = "https://usher.ttvnw.net/api/v2/channel/hls/solo_maestra.m3u8"
        val resultado = ResultadoStream.Disponible(
            urlMaestra = urlMaestra,
            variantes = emptyList(),
        )

        assertEquals(EstadoReproductor.Reproduciendo(urlMaestra), resultado.aEstado())
    }

    @Test
    fun `vod y clip no muestran chat y si permiten control de tiempo`() {
        val directo = OrigenStream.Directo("canal")
        val vod = OrigenStream.Vod("2345678901")
        val clip = OrigenStream.Clip("ClipPruebaSlug123")

        assertTrue(directo.soportaChat)
        assertFalse(directo.permiteControlTiempo)

        assertFalse(vod.soportaChat)
        assertTrue(vod.permiteControlTiempo)

        assertFalse(clip.soportaChat)
        assertTrue(clip.permiteControlTiempo)
    }

    @Test
    fun `avance y retroceso de 10s no baja de cero ni supera la duracion`() {
        val duracion = 60_000L

        assertEquals(0L, calcularNuevaPosicionMs(3_000L, duracion, -SALTO_TIEMPO_MS))
        assertEquals(0L, calcularNuevaPosicionMs(0L, duracion, -SALTO_TIEMPO_MS))
        assertEquals(25_000L, calcularNuevaPosicionMs(15_000L, duracion, SALTO_TIEMPO_MS))
        assertEquals(5_000L, calcularNuevaPosicionMs(15_000L, duracion, -SALTO_TIEMPO_MS))
        assertEquals(duracion, calcularNuevaPosicionMs(55_000L, duracion, SALTO_TIEMPO_MS))
        assertEquals(duracion, calcularNuevaPosicionMs(duracion, duracion, SALTO_TIEMPO_MS))
        assertEquals(0L, calcularNuevaPosicionMs(0L, 0L, SALTO_TIEMPO_MS))
    }

    @Test
    fun `restringido y no encontrado se mapean a error legible`() {
        val restringido = ResultadoStream.Restringido.aEstado()
        val noEncontrado = ResultadoStream.NoEncontrado.aEstado()

        assertTrue(restringido is EstadoReproductor.Error)
        assertTrue((restringido as EstadoReproductor.Error).motivo.isNotBlank())
        assertTrue(noEncontrado is EstadoReproductor.Error)
        assertTrue((noEncontrado as EstadoReproductor.Error).motivo.isNotBlank())
    }

    @Test
    fun `formatea tiempo en mm ss y h mm ss`() {
        assertEquals("00:00", formatearTiempoReproductor(0L))
        assertEquals("01:05", formatearTiempoReproductor(65_000L))
        assertEquals("1:01:05", formatearTiempoReproductor(3_665_000L))
    }
}
