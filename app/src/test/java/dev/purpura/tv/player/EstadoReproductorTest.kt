package dev.purpura.tv.player

import dev.purpura.tv.player.stream.ResultadoStream
import dev.purpura.tv.player.stream.VarianteStream
import org.junit.Assert.assertEquals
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
}
