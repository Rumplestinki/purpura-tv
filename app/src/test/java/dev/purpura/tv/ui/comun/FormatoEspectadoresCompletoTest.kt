package dev.purpura.tv.ui.comun

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatoEspectadoresCompletoTest {

    @Test
    fun `hasta 9999 va sin separador`() {
        assertEquals("0", formatearEspectadoresCompleto(0))
        assertEquals("1", formatearEspectadoresCompleto(1))
        assertEquals("999", formatearEspectadoresCompleto(999))
        assertEquals("8007", formatearEspectadoresCompleto(8007))
        assertEquals("9999", formatearEspectadoresCompleto(9999))
    }

    @Test
    fun `desde 10000 lleva punto de millares`() {
        assertEquals("10.000", formatearEspectadoresCompleto(10_000))
        assertEquals("14.329", formatearEspectadoresCompleto(14_329))
        assertEquals("350.177", formatearEspectadoresCompleto(350_177))
        assertEquals("1.200.000", formatearEspectadoresCompleto(1_200_000))
        assertEquals("2.147.483.647", formatearEspectadoresCompleto(Int.MAX_VALUE))
    }

    @Test
    fun `los negativos cuentan como cero`() {
        assertEquals("0", formatearEspectadoresCompleto(-1))
        assertEquals("0", formatearEspectadoresCompleto(Int.MIN_VALUE))
    }
}
