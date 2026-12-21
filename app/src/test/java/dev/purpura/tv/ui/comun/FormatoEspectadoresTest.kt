package dev.purpura.tv.ui.comun

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatoEspectadoresTest {

    @Test
    fun `formatea cero espectadores`() {
        assertEquals("0", formatearEspectadores(0))
    }

    @Test
    fun `formatea menos de mil espectadores sin sufijo`() {
        assertEquals("950", formatearEspectadores(950))
        assertEquals("999", formatearEspectadores(999))
    }

    @Test
    fun `formatea miles con coma decimal o entero`() {
        assertEquals("1,2 mil", formatearEspectadores(1_234))
        assertEquals("15 mil", formatearEspectadores(15_000))
    }

    @Test
    fun `formatea millones con coma decimal`() {
        assertEquals("1,5 M", formatearEspectadores(1_500_000))
    }
}
