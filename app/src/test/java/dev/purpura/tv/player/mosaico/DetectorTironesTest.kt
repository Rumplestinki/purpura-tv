package dev.purpura.tv.player.mosaico

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectorTironesTest {

    @Test
    fun unaVentanaMalaNoHaceNadaDosSeguidasSiActuan() {
        val detector = DetectorTirones(ahoraInicialMs = 0L)

        // Ventana 1 [10s, 20s): 50/300 = 16.7% > 15%
        val r1 = detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 50, fps = 30f, ahoraMs = 10_000L)
        assertTrue(r1 is ResultadoDetectorTirones.Acumulado)

        // Sigue dentro de ventana 1
        val r2 = detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 20, fps = 30f, ahoraMs = 19_000L)
        assertTrue(r2 is ResultadoDetectorTirones.Acumulado)

        // Ventana 2 [20s, 30s): cierra ventana 1 como mala y supera 15% en ventana 2 -> Degradar
        val r3 = detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 46, fps = 30f, ahoraMs = 20_000L)
        assertTrue(r3 is ResultadoDetectorTirones.Degradar)
        assertEquals("canal_1", (r3 as ResultadoDetectorTirones.Degradar).loginOrigen)
    }

    @Test
    fun ventanaBuenaOSaltadaRompeLaRachaDeVentanasMalas() {
        val detector = DetectorTirones(ahoraInicialMs = 0L)

        // Ventana 1 mala [10s, 20s)
        assertTrue(
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 60, fps = 30f, ahoraMs = 10_000L)
                is ResultadoDetectorTirones.Acumulado,
        )

        // Ventana 2 buena [20s, 30s): 30/300 = 10% <= 15%
        val rBuena = detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 30, fps = 30f, ahoraMs = 25_000L)
        assertTrue(rBuena is ResultadoDetectorTirones.Acumulado)

        // Ventana 3 mala [30s, 40s): la racha se reinició, así que no debe disparar todavía
        val r3 = detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 60, fps = 30f, ahoraMs = 35_000L)
        assertTrue(r3 is ResultadoDetectorTirones.Acumulado)

        // Ventana 4 saltada por silencio [45s, 55s) y evento en 56s: tampoco dispara
        val rSaltada = detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 60, fps = 30f, ahoraMs = 56_000L)
        assertTrue(rSaltada is ResultadoDetectorTirones.Acumulado)
    }

    @Test
    fun calmaDeQuinceSegundosTrasUnCambioIgnoraTironesYLuegoRequiereDosVentanas() {
        val detector = DetectorTirones(ahoraInicialMs = 0L)

        // Provocar degradación en t = 20s -> calma hasta t = 35s
        detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 50, fps = 30f, ahoraMs = 10_000L)
        val disparo = detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 50, fps = 30f, ahoraMs = 20_000L)
        assertTrue(disparo is ResultadoDetectorTirones.Degradar)

        // Durante los 15 s de calma (20_000..34_999) se ignora todo
        assertEquals(
            ResultadoDetectorTirones.IgnoradoEnGracia,
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 200, fps = 30f, ahoraMs = 25_000L),
        )
        assertEquals(
            ResultadoDetectorTirones.IgnoradoEnGracia,
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 200, fps = 30f, ahoraMs = 34_999L),
        )

        // A los 15 s exactos (35_000) empieza ventana 1 -> no dispara aún
        assertTrue(
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 50, fps = 30f, ahoraMs = 35_000L)
                is ResultadoDetectorTirones.Acumulado,
        )

        // Segunda ventana consecutiva (45_000) -> vuelve a disparar
        assertTrue(
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 50, fps = 30f, ahoraMs = 45_000L)
                is ResultadoDetectorTirones.Degradar,
        )
    }

    @Test
    fun ignoraLosPrimerosDiezSegundosTrasInicioIntercambioYCambioDeCalidad() {
        val detector = DetectorTirones(ahoraInicialMs = 1_000L)

        // Primeros 10 s tras inicio (1_000..10_999)
        assertEquals(
            ResultadoDetectorTirones.IgnoradoEnGracia,
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 200, fps = 30f, ahoraMs = 5_000L),
        )
        assertEquals(
            ResultadoDetectorTirones.IgnoradoEnGracia,
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 200, fps = 30f, ahoraMs = 10_999L),
        )

        // Ventana 1 mala en 11_000
        assertTrue(
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 60, fps = 30f, ahoraMs = 11_000L)
                is ResultadoDetectorTirones.Acumulado,
        )

        // Intercambio en 15_000 -> borra racha e ignora hasta 25_000
        detector.registrarIntercambio(ahoraMs = 15_000L)
        assertEquals(
            ResultadoDetectorTirones.IgnoradoEnGracia,
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 200, fps = 30f, ahoraMs = 24_999L),
        )
        assertTrue(
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 60, fps = 30f, ahoraMs = 25_000L)
                is ResultadoDetectorTirones.Acumulado,
        )

        // Cambio de calidad en 28_000 -> borra racha e ignora hasta 38_000
        detector.registrarCambioCalidad(ahoraMs = 28_000L)
        assertEquals(
            ResultadoDetectorTirones.IgnoradoEnGracia,
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 200, fps = 30f, ahoraMs = 37_999L),
        )
        assertTrue(
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 60, fps = 30f, ahoraMs = 38_000L)
                is ResultadoDetectorTirones.Acumulado,
        )
    }

    @Test
    fun fpsDesconocidosUsaTreintaYRespetaUmbralEstrictoDelQuincePorCiento() {
        val detector = DetectorTirones(ahoraInicialMs = 0L)

        // Con 30 fps por defecto, 10 s = 300 cuadros -> 15 % exacto = 45 cuadros (no supera > 15 %)
        assertTrue(
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 45, fps = null, ahoraMs = 10_000L)
                is ResultadoDetectorTirones.Acumulado,
        )
        assertTrue(
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 45, fps = 0f, ahoraMs = 20_000L)
                is ResultadoDetectorTirones.Acumulado,
        )

        // Con 46 cuadros (> 15 % de 300) en dos ventanas seguidas con fps inválidos -> dispara
        val r1 = detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 46, fps = -5f, ahoraMs = 30_000L)
        assertTrue(r1 is ResultadoDetectorTirones.Acumulado)
        assertEquals(300f, (r1 as ResultadoDetectorTirones.Acumulado).cuadrosEsperados)

        val r2 = detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 46, fps = Float.NaN, ahoraMs = 40_000L)
        assertTrue(r2 is ResultadoDetectorTirones.Degradar)
    }

    @Test
    fun videoDeSesentaFpsCalculaUmbralSobreSeiscientosCuadros() {
        val detector = DetectorTirones(ahoraInicialMs = 0L)

        // 60 fps * 10 s = 600 cuadros -> 85/600 = 14.1% <= 15% (no dispara)
        detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 85, fps = 60f, ahoraMs = 10_000L)
        val noDispara = detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 85, fps = 60f, ahoraMs = 20_000L)
        assertTrue(noDispara is ResultadoDetectorTirones.Acumulado)

        // 91/600 = 15.17% > 15% en dos ventanas seguidas -> sí dispara
        detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 91, fps = 60f, ahoraMs = 30_000L)
        val dispara = detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 91, fps = 60f, ahoraMs = 40_000L)
        assertTrue(dispara is ResultadoDetectorTirones.Degradar)
    }

    @Test
    fun cincuentaCuadrosCadaQuinceSegundosATreintaFpsNoHaceNada() {
        val detector = DetectorTirones(ahoraInicialMs = 0L)

        // 50 cuadros en 15 s a 30 fps = 33.3 cuadros por ventana de 10 s (11.1 % <= 15 %)
        var ahora = 25_000L
        repeat(6) {
            val res = detector.registrarCuadrosPerdidos(
                login = "canal_1",
                cuadrosPerdidos = 50,
                elapsedMs = 15_000L,
                fps = 30f,
                ahoraMs = ahora,
            )
            assertTrue(
                "No debe degradar con 50 cuadros cada 15 s (t=$ahora), pero devolvió $res",
                res is ResultadoDetectorTirones.Acumulado,
            )
            ahora += 15_000L
        }
    }

    @Test
    fun cincuentaCuadrosCadaOchoSegundosATreintaFpsSiActua() {
        val detector = DetectorTirones(ahoraInicialMs = 0L)

        // 50 cuadros cada 8 s a 30 fps = 62.5 cuadros por ventana de 10 s (20.8 % > 15 %)
        val r1 = detector.registrarCuadrosPerdidos(
            login = "canal_1",
            cuadrosPerdidos = 50,
            elapsedMs = 8_000L,
            fps = 30f,
            ahoraMs = 18_000L,
        )
        assertTrue(r1 is ResultadoDetectorTirones.Acumulado)

        val r2 = detector.registrarCuadrosPerdidos(
            login = "canal_1",
            cuadrosPerdidos = 50,
            elapsedMs = 8_000L,
            fps = 30f,
            ahoraMs = 26_000L,
        )
        assertTrue(r2 is ResultadoDetectorTirones.Acumulado)

        val r3 = detector.registrarCuadrosPerdidos(
            login = "canal_1",
            cuadrosPerdidos = 50,
            elapsedMs = 8_000L,
            fps = 30f,
            ahoraMs = 34_000L,
        )
        assertTrue(r3 is ResultadoDetectorTirones.Degradar)
    }

    @Test
    fun cuadrosPerdidosDuranteLaCalmaYAvisadosDespuesNoCuentan() {
        val detector = DetectorTirones(ahoraInicialMs = 0L)

        // Dispara degradación en t = 20_000 -> calma [20_000, 35_000)
        detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 50, fps = 30f, ahoraMs = 10_000L)
        assertTrue(
            detector.registrarCuadrosPerdidos("canal_1", cuadrosPerdidos = 50, fps = 30f, ahoraMs = 20_000L)
                is ResultadoDetectorTirones.Degradar,
        )

        // Aviso exactamente al terminar la calma cuyo intervalo cae 100 % dentro de la calma
        assertEquals(
            ResultadoDetectorTirones.IgnoradoEnGracia,
            detector.registrarCuadrosPerdidos(
                login = "canal_1",
                cuadrosPerdidos = 50,
                elapsedMs = 10_000L,
                fps = 30f,
                ahoraMs = 35_000L,
            ),
        )

        // Aviso 1 s después de la calma cubriendo 15 s (14 s en calma + 1 s fuera): solo cuenta 1/15 (~3.3 cuadros)
        val trasCalma = detector.registrarCuadrosPerdidos(
            login = "canal_1",
            cuadrosPerdidos = 50,
            elapsedMs = 15_000L,
            fps = 30f,
            ahoraMs = 36_000L,
        )
        assertTrue(trasCalma is ResultadoDetectorTirones.Acumulado)
        val acumulado = trasCalma as ResultadoDetectorTirones.Acumulado
        assertTrue("Solo debe contar el tramo posterior a la calma, contó ${acumulado.cuadrosEnVentana}", acumulado.cuadrosEnVentana <= 5)
        assertEquals(0, acumulado.ventanasMalasConsecutivas)

        // En la ventana siguiente [45_000, 55_000) con 50 cuadros en 8 s no dispara aún (la primera ventana no fue mala)
        val segunda = detector.registrarCuadrosPerdidos(
            login = "canal_1",
            cuadrosPerdidos = 50,
            elapsedMs = 8_000L,
            fps = 30f,
            ahoraMs = 53_000L,
        )
        assertTrue(segunda is ResultadoDetectorTirones.Acumulado)
    }
}
