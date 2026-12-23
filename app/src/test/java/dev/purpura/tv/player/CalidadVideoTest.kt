package dev.purpura.tv.player

import dev.purpura.tv.player.stream.VarianteStream
import org.junit.Assert.assertEquals
import org.junit.Test

class CalidadVideoTest {

    @Test
    fun ordenaYEtiquetaCalidadesConAutoPrimeroYSoloAudioAlFinal() {
        val pistas = listOf(
            PistaVideo(alto = 360, fps = 30f, bitrate = 800_000, indiceGrupo = 0, indicePista = 4),
            PistaVideo(alto = 720, fps = 30f, bitrate = 2_200_000, indiceGrupo = 0, indicePista = 2),
            PistaVideo(alto = 160, fps = 30f, bitrate = 300_000, indiceGrupo = 0, indicePista = 5),
            PistaVideo(alto = 1080, fps = 60f, bitrate = 6_500_000, indiceGrupo = 0, indicePista = 0),
            PistaVideo(alto = 480, fps = 30f, bitrate = 1_400_000, indiceGrupo = 0, indicePista = 3),
            PistaVideo(alto = 720, fps = 59.94f, bitrate = 3_500_000, indiceGrupo = 0, indicePista = 1),
        )

        val opciones = opcionesCalidad(pistas)

        assertEquals(OpcionCalidad.Auto, opciones.first())
        assertEquals(OpcionCalidad.SoloAudio, opciones.last())
        val etiquetasFijas = opciones.filterIsInstance<OpcionCalidad.Fija>().map { it.etiqueta }
        assertEquals(
            listOf("1080p60", "720p60", "720p", "480p", "360p", "160p"),
            etiquetasFijas,
        )
    }

    @Test
    fun deduplicaEtiquetasQuedandoseConBitrateMasAlto() {
        val pistaBaja = PistaVideo(alto = 1080, fps = 60f, bitrate = 4_500_000, indiceGrupo = 0, indicePista = 1)
        val pistaAlta = PistaVideo(alto = 1080, fps = 59.94f, bitrate = 6_800_000, indiceGrupo = 0, indicePista = 0)
        val pistaMedia = PistaVideo(alto = 720, fps = 30f, bitrate = 2_000_000, indiceGrupo = 0, indicePista = 2)
        val pistaMediaAlta = PistaVideo(alto = 720, fps = 30f, bitrate = 2_800_000, indiceGrupo = 1, indicePista = 0)

        val opciones = opcionesCalidad(listOf(pistaBaja, pistaAlta, pistaMedia, pistaMediaAlta))
        val fijas = opciones.filterIsInstance<OpcionCalidad.Fija>()

        assertEquals(2, fijas.size)
        assertEquals(OpcionCalidad.Fija("1080p60", pistaAlta), fijas[0])
        assertEquals(OpcionCalidad.Fija("720p", pistaMediaAlta), fijas[1])
    }

    @Test
    fun listaVaciaDevuelveSoloAutoYSoloAudio() {
        val opciones = opcionesCalidad(emptyList())

        assertEquals(
            listOf(OpcionCalidad.Auto, OpcionCalidad.SoloAudio),
            opciones,
        )
    }

    @Test
    fun ignoraPistasSinAltoValidoYAplicaUmbralDe50Fps() {
        val pistas = listOf(
            PistaVideo(alto = -1, fps = 60f, bitrate = 1_000_000, indiceGrupo = 0, indicePista = 0),
            PistaVideo(alto = 0, fps = 30f, bitrate = 1_000_000, indiceGrupo = 0, indicePista = 1),
            PistaVideo(alto = 720, fps = 50f, bitrate = 3_000_000, indiceGrupo = 0, indicePista = 2),
            PistaVideo(alto = 720, fps = 49.9f, bitrate = 2_500_000, indiceGrupo = 0, indicePista = 3),
        )

        val etiquetas = opcionesCalidad(pistas)
            .filterIsInstance<OpcionCalidad.Fija>()
            .map { it.etiqueta }

        assertEquals(listOf("720p60", "720p"), etiquetas)
    }

    @Test
    fun opcionesCalidadDesdeVariantesOrdenaDeMayorAMenorYEligeLaMasAltaPrimero() {
        val variantes = listOf(
            VarianteStream("480p", null, 480, null, 30.0, "https://cdn.example/480.mp4"),
            VarianteStream("1080p60", null, 1080, null, 60.0, "https://cdn.example/1080.mp4"),
            VarianteStream("720p60", null, 720, null, 60.0, "https://cdn.example/720.mp4"),
            VarianteStream("360p", null, 360, null, 30.0, "https://cdn.example/360.mp4"),
        )

        val opciones = opcionesCalidadDesdeVariantes(variantes)

        assertEquals(listOf("1080p60", "720p60", "480p", "360p"), opciones.map { it.etiqueta })
        assertEquals("https://cdn.example/1080.mp4", opciones.first().url)
    }

    private fun fija(alto: Int, fps: Float = 30f, indicePista: Int = 0) = OpcionCalidad.Fija(
        etiqueta = etiquetaCalidad(alto, fps),
        pista = PistaVideo(alto, fps, bitrate = alto * 1_000, indiceGrupo = 0, indicePista = indicePista),
    )

    private fun equivalente(elegida: OpcionCalidad.Fija, vararg disponibles: OpcionCalidad.Fija) =
        calidadEquivalente(elegida, listOf(OpcionCalidad.Auto) + disponibles + OpcionCalidad.SoloAudio)

    @Test
    fun `tras recuperarse se busca la misma calidad aunque cambie de sitio`() {
        val nueva = fija(720, 60f, indicePista = 3)
        assertEquals(nueva, equivalente(fija(720, 60f), fija(1080, 60f), nueva, fija(720)))
    }

    @Test
    fun `si la calidad elegida ya no existe se usa la mas cercana`() {
        assertEquals(fija(720, 60f), equivalente(fija(1080, 60f), fija(720, 60f), fija(720), fija(480)))
        assertEquals(fija(720), equivalente(fija(720, 60f), fija(1080, 60f), fija(720), fija(480)))
        assertEquals(fija(360), equivalente(fija(480), fija(1080, 60f), fija(720), fija(360)))
        assertEquals(fija(160), equivalente(fija(160, 60f), fija(1080), fija(160)))
    }

    @Test
    fun `a la misma distancia se prefiere la mas baja`() {
        assertEquals(fija(480), equivalente(fija(600), fija(720), fija(480)))
    }

    @Test
    fun `mientras no hay pistas de video no se cambia lo elegido`() {
        assertEquals(null, equivalente(fija(720)))
    }
}
