package dev.purpura.tv.player.mosaico

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapacidadDispositivoTest {

    @Test
    fun hardwareConMuchasInstanciasRecomiendaCuatroY480p() {
        val datos = DatosCapacidadDispositivo(
            nombreCodec = "c2.qti.avc.decoder",
            tieneDecodificadorHardware = true,
            maxInstanciasAvc = 16,
            soporta1080p60 = true,
            soporta480p30 = true,
            esBajaRam = false,
        )

        assertEquals(
            RecomendacionMosaico(maxDirectos = 4, calidadInicial = CalidadSecundario.P480),
            estimarRecomendacionMosaico(datos),
        )
    }

    @Test
    fun hardwareConDosInstanciasRecomiendaDosY480p() {
        val datos = DatosCapacidadDispositivo(
            nombreCodec = "OMX.amlogic.avc.decoder.awesome",
            tieneDecodificadorHardware = true,
            maxInstanciasAvc = 2,
            soporta1080p60 = true,
            soporta480p30 = true,
            esBajaRam = false,
        )

        assertEquals(
            RecomendacionMosaico(maxDirectos = 2, calidadInicial = CalidadSecundario.P480),
            estimarRecomendacionMosaico(datos),
        )
    }

    @Test
    fun hardwareConUnaInstanciaRecomiendaDosY360p() {
        val datos = DatosCapacidadDispositivo(
            nombreCodec = "OMX.rk.video_decoder.avc",
            tieneDecodificadorHardware = true,
            maxInstanciasAvc = 1,
            soporta1080p60 = true,
            soporta480p30 = true,
            esBajaRam = false,
        )

        assertEquals(
            RecomendacionMosaico(maxDirectos = 2, calidadInicial = CalidadSecundario.P360),
            estimarRecomendacionMosaico(datos),
        )
    }

    @Test
    fun hardwareConTresInstanciasRecomiendaTresY480p() {
        val datos = DatosCapacidadDispositivo(
            nombreCodec = "c2.mtk.avc.decoder",
            tieneDecodificadorHardware = true,
            maxInstanciasAvc = 3,
            soporta1080p60 = true,
            soporta480p30 = true,
            esBajaRam = false,
        )

        assertEquals(
            RecomendacionMosaico(maxDirectos = 3, calidadInicial = CalidadSecundario.P480),
            estimarRecomendacionMosaico(datos),
        )
    }

    @Test
    fun soloSoftwareRecomiendaDosY360p() {
        val datos = DatosCapacidadDispositivo(
            nombreCodec = "c2.android.avc.decoder",
            tieneDecodificadorHardware = false,
            maxInstanciasAvc = 32,
            soporta1080p60 = true,
            soporta480p30 = true,
            esBajaRam = false,
        )

        assertEquals(
            RecomendacionMosaico(maxDirectos = 2, calidadInicial = CalidadSecundario.P360),
            estimarRecomendacionMosaico(datos),
        )
    }

    @Test
    fun pocaRamRecomiendaDosY360pInclusoConHardwarePotente() {
        val datos = DatosCapacidadDispositivo(
            nombreCodec = "c2.qti.avc.decoder",
            tieneDecodificadorHardware = true,
            maxInstanciasAvc = 16,
            soporta1080p60 = true,
            soporta480p30 = true,
            esBajaRam = true,
        )

        assertEquals(
            RecomendacionMosaico(maxDirectos = 2, calidadInicial = CalidadSecundario.P360),
            estimarRecomendacionMosaico(datos),
        )
    }

    @Test
    fun datosDesconocidosOFalloDeLecturaRecomiendanCuatroY480p() {
        assertEquals(
            RecomendacionMosaico(maxDirectos = 4, calidadInicial = CalidadSecundario.P480),
            estimarRecomendacionMosaico(null),
        )
        assertEquals(
            RecomendacionMosaico(maxDirectos = 4, calidadInicial = CalidadSecundario.P480),
            estimarRecomendacionMosaico(DatosCapacidadDispositivo()),
        )
    }

    @Test
    fun clasificacionPorNombreApi26a28ExcluyeDecodificadoresSoftware() {
        assertFalse(esDecodificadorHardwarePorNombre("OMX.google.h264.decoder"))
        assertFalse(esDecodificadorHardwarePorNombre("c2.android.avc.decoder"))
        assertFalse(esDecodificadorHardwarePorNombre("OMX.ffmpeg.h264.decoder"))
        assertFalse(esDecodificadorHardwarePorNombre("OMX.SEC.avc.sw.dec"))
        assertFalse(esDecodificadorHardwarePorNombre("  "))
        assertFalse(esDecodificadorHardwarePorNombre(null))

        assertTrue(esDecodificadorHardwarePorNombre("OMX.qcom.video.decoder.avc"))
        assertTrue(esDecodificadorHardwarePorNombre("OMX.amlogic.avc.decoder.awesome"))
        assertTrue(esDecodificadorHardwarePorNombre("c2.mtk.avc.decoder"))
    }

    @Test
    fun aprendizajeMandaSobreEstimacionDelDispositivo() {
        val estimacionAlta = RecomendacionMosaico(4, CalidadSecundario.P480)
        val estimacionBaja = RecomendacionMosaico(2, CalidadSecundario.P360)

        assertEquals(
            estimacionAlta,
            combinarRecomendacionConAprendizaje(estimacionAlta, null),
        )
        assertEquals(
            RecomendacionMosaico(3, CalidadSecundario.P480),
            combinarRecomendacionConAprendizaje(estimacionAlta, 3),
        )
        assertEquals(
            RecomendacionMosaico(4, CalidadSecundario.P360),
            combinarRecomendacionConAprendizaje(estimacionBaja, 4),
        )
        assertEquals(
            RecomendacionMosaico(2, CalidadSecundario.P480),
            combinarRecomendacionConAprendizaje(estimacionAlta, 1),
        )
    }
}
