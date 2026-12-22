package dev.purpura.tv.datos.avisos

import dev.purpura.tv.datos.modelo.Directo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DetectorDirectosNuevosTest {

    @Test
    fun primeraInstantaneaNoAvisa() {
        val detector = DetectorDirectosNuevos()

        val aviso = detector.procesar(
            instantanea(
                userId = "u1",
                tomadaEnMs = 0L,
                directos = listOf(directo("ibai", 40_000)),
            ),
        )

        assertNull(aviso)
    }

    @Test
    fun canalNuevoEmiteAvisoConOtrosCero() {
        val detector = DetectorDirectosNuevos()
        detector.procesar(instantanea("u1", 0L, listOf(directo("ibai", 40_000))))

        val aviso = detector.procesar(
            instantanea(
                userId = "u1",
                tomadaEnMs = min(2),
                directos = listOf(directo("ibai", 41_000), directo("midudev", 4_500)),
            ),
        )

        assertNotNull(aviso)
        assertEquals("midudev", aviso!!.directo.login)
        assertEquals(0, aviso.otros)
    }

    @Test
    fun canalQueSeCaeYVuelveALosCincoMinutosNoAvisa() {
        val detector = DetectorDirectosNuevos()
        detector.procesar(instantanea("u1", 0L, listOf(directo("ibai", 40_000))))
        // Se cae en el minuto 2
        assertNull(detector.procesar(instantanea("u1", min(2), emptyList())))
        // Vuelve en el minuto 5 (5 min desde que se vio por última vez <= 30 min)
        val aviso = detector.procesar(instantanea("u1", min(5), listOf(directo("ibai", 35_000))))

        assertNull(aviso)
    }

    @Test
    fun canalQueSeCaeYVuelveALosTreintaYUnMinutosSiAvisaYSeOlvidaAntes() {
        val detector = DetectorDirectosNuevos()
        detector.procesar(instantanea("u1", 0L, listOf(directo("ibai", 40_000))))

        // Instantáneas regulares cada 5 min sin el canal para no superar el hueco de 10 min
        for (minuto in listOf(5, 10, 15, 20, 25, 30)) {
            assertNull(detector.procesar(instantanea("u1", min(minuto), emptyList())))
        }
        // A los 30 minutos exactos todavía se recuerda; a los 31 minutos se olvida y vuelve a avisar
        assertEquals(1, detector.canalesRecordados())

        val aviso = detector.procesar(
            instantanea("u1", min(31), listOf(directo("ibai", 28_000))),
        )

        assertNotNull(aviso)
        assertEquals("ibai", aviso!!.directo.login)
        assertEquals(0, aviso.otros)
    }

    @Test
    fun variosCanalesNuevosALaVezEligeElDeMasEspectadoresYCalculaOtros() {
        val detector = DetectorDirectosNuevos()
        detector.procesar(instantanea("u1", 0L, listOf(directo("existente", 1_000))))

        val aviso = detector.procesar(
            instantanea(
                userId = "u1",
                tomadaEnMs = min(2),
                directos = listOf(
                    directo("existente", 1_100),
                    directo("pequeno", 500),
                    directo("grande", 12_000),
                    directo("mediano", 3_200),
                ),
            ),
        )

        assertNotNull(aviso)
        assertEquals("grande", aviso!!.directo.login)
        assertEquals(2, aviso.otros)
    }

    @Test
    fun cambioDeCuentaSirveDePuntoDePartidaYNoAvisa() {
        val detector = DetectorDirectosNuevos()
        detector.procesar(instantanea("u1", 0L, listOf(directo("ibai", 40_000))))

        val avisoCambio = detector.procesar(
            instantanea("u2", min(2), listOf(directo("midudev", 4_000))),
        )
        assertNull(avisoCambio)

        // Un canal que estaba en la cuenta u1 pero no en la base de u2 ahora sí es nuevo para u2
        val avisoDespues = detector.procesar(
            instantanea("u2", min(4), listOf(directo("midudev", 4_200), directo("ibai", 30_000))),
        )
        assertNotNull(avisoDespues)
        assertEquals("ibai", avisoDespues!!.directo.login)
        assertEquals(0, avisoDespues.otros)
    }

    @Test
    fun huecoDeMasDeDiezMinutosSirveDePuntoDePartidaYNoAvisa() {
        val detector = DetectorDirectosNuevos()
        detector.procesar(instantanea("u1", 0L, listOf(directo("ibai", 40_000))))

        val avisoTrasHueco = detector.procesar(
            instantanea(
                userId = "u1",
                tomadaEnMs = min(10) + 1L,
                directos = listOf(directo("ibai", 40_000), directo("nuevo", 5_000)),
            ),
        )

        assertNull(avisoTrasHueco)

        // La siguiente instantánea dentro de la ventana sí detecta novedades respecto al nuevo punto de partida
        val avisoSiguiente = detector.procesar(
            instantanea(
                userId = "u1",
                tomadaEnMs = min(12),
                directos = listOf(directo("ibai", 40_000), directo("nuevo", 5_000), directo("tercero", 2_000)),
            ),
        )
        assertNotNull(avisoSiguiente)
        assertEquals("tercero", avisoSiguiente!!.directo.login)
        assertEquals(0, avisoSiguiente.otros)
    }

    @Test
    fun comparacionDeLoginIgnoraMayusculasYMinusculas() {
        val detector = DetectorDirectosNuevos()
        detector.procesar(instantanea("u1", 0L, listOf(directo("Ibai", 40_000))))

        val avisoMismoCanal = detector.procesar(
            instantanea("u1", min(2), listOf(directo("ibai", 41_000), directo("IBAI", 41_000))),
        )
        assertNull(avisoMismoCanal)

        val avisoNuevoDuplicadoEnDistintoCase = detector.procesar(
            instantanea(
                userId = "u1",
                tomadaEnMs = min(4),
                directos = listOf(
                    directo("ibai", 41_000),
                    directo("MiduDev", 3_000),
                    directo("midudev", 4_000),
                ),
            ),
        )
        assertNotNull(avisoNuevoDuplicadoEnDistintoCase)
        assertEquals("midudev", avisoNuevoDuplicadoEnDistintoCase!!.directo.login)
        assertEquals(0, avisoNuevoDuplicadoEnDistintoCase.otros)
    }

    private fun min(minutos: Int): Long = minutos * 60_000L

    private fun instantanea(
        userId: String,
        tomadaEnMs: Long,
        directos: List<Directo>,
    ) = InstantaneaSeguidos(
        userId = userId,
        enVivo = directos,
        tomadaEnMs = tomadaEnMs,
    )

    private fun directo(login: String, espectadores: Int) = Directo(
        login = login,
        nombreVisible = login,
        titulo = "Directo de $login",
        categoria = "Charlando",
        espectadores = espectadores,
        miniaturaUrl = null,
    )
}
