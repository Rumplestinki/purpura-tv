package dev.purpura.tv.ui.siguiendo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

class CuandoEmpiezaTest {

    private val zona: ZoneId = ZoneOffset.UTC
    private val espanol = Locale("es", "ES")

    // Lunes 21 de diciembre de 2026, 15:00.
    private val ahora = Instant.parse("2026-12-21T15:00:00Z")

    private fun cuando(inicio: String, usar24Horas: Boolean = true) =
        cuandoEmpieza(Instant.parse(inicio), ahora, zona, espanol, usar24Horas)

    @Test
    fun faltandoMinutosDiceCuantos() {
        assertEquals(CuandoEmpieza.EnMinutos(8), cuando("2026-12-21T15:08:00Z"))
    }

    @Test
    fun losSegundosSueltosCuentanComoUnMinutoMas() {
        assertEquals(CuandoEmpieza.EnMinutos(1), cuando("2026-12-21T15:00:10Z"))
        assertEquals(CuandoEmpieza.EnMinutos(9), cuando("2026-12-21T15:08:01Z"))
    }

    @Test
    fun hastaUnaHoraSigueSiendoEnMinutos() {
        assertEquals(CuandoEmpieza.EnMinutos(60), cuando("2026-12-21T15:59:59Z"))
    }

    @Test
    fun conUnaHoraExactaYaEsHoraDelDia() {
        assertEquals(CuandoEmpieza.Hoy("16:00"), cuando("2026-12-21T16:00:00Z"))
    }

    @Test
    fun siYaEsLaHoraDiceAhora() {
        assertEquals(CuandoEmpieza.Ahora, cuando("2026-12-21T15:00:00Z"))
        assertEquals(CuandoEmpieza.Ahora, cuando("2026-12-21T14:00:00Z"))
    }

    @Test
    fun masTardeEsteDiaDiceHoy() {
        assertEquals(CuandoEmpieza.Hoy("20:00"), cuando("2026-12-21T20:00:00Z"))
    }

    @Test
    fun alDiaSiguienteDiceMananaAunqueFalteMenosDeUnDia() {
        assertEquals(CuandoEmpieza.Manana("18:30"), cuando("2026-12-22T18:30:00Z"))
        assertEquals(CuandoEmpieza.Manana("00:30"), cuando("2026-12-22T00:30:00Z"))
    }

    @Test
    fun dentroDeLaSemanaDiceElDia() {
        assertEquals(CuandoEmpieza.DiaDeSemana("viernes", "19:00"), cuando("2026-12-25T19:00:00Z"))
        assertEquals(CuandoEmpieza.DiaDeSemana("domingo", "09:15"), cuando("2026-12-27T09:15:00Z"))
    }

    @Test
    fun elDiaDeLaSemanaSiguienteYaEsUnaFecha() {
        val lejos = cuando("2026-12-28T19:00:00Z")

        assertTrue(lejos is CuandoEmpieza.Fecha)
        assertTrue((lejos as CuandoEmpieza.Fecha).texto.endsWith("19:00"))
    }

    @Test
    fun conRelojDe12HorasLaHoraLlevaMeridiano() {
        val hora = (cuando("2026-12-21T20:00:00Z", usar24Horas = false) as CuandoEmpieza.Hoy).hora

        assertTrue(hora, hora.startsWith("8:00"))
        assertTrue(hora, hora.length > "8:00".length)
    }

    @Test
    fun laZonaHorariaDecideElDiaYLaHora() {
        val madrid = ZoneId.of("Europe/Madrid")
        // 23:30 UTC son las 00:30 del día siguiente en Madrid (UTC+1 en invierno).
        val resultado = cuandoEmpieza(
            inicio = Instant.parse("2026-12-21T23:30:00Z"),
            ahora = ahora,
            zona = madrid,
            idioma = espanol,
            usar24Horas = true,
        )

        assertEquals(CuandoEmpieza.Manana("00:30"), resultado)
    }
}
