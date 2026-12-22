package dev.purpura.tv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MedidorRedTest {
    @Test
    fun `sin dato usa la estimacion por defecto`() {
        assertEquals(6_000_000L, MedidorRed.estimacionInicial(null))
    }

    @Test
    fun `dato cero usa la estimacion por defecto`() {
        assertEquals(6_000_000L, MedidorRed.estimacionInicial(0L))
    }

    @Test
    fun `dato negativo usa la estimacion por defecto`() {
        assertEquals(6_000_000L, MedidorRed.estimacionInicial(-5L))
    }

    @Test
    fun `dato normal se reduce al 80 por ciento`() {
        assertEquals(8_000_000L, MedidorRed.estimacionInicial(10_000_000L))
    }

    @Test
    fun `dato bajo se sube al minimo`() {
        assertEquals(1_000_000L, MedidorRed.estimacionInicial(500_000L))
    }

    @Test
    fun `dato alto se limita al maximo`() {
        assertEquals(15_000_000L, MedidorRed.estimacionInicial(100_000_000L))
    }

    @Test
    fun `no guarda valores de cero o menos`() {
        assertFalse(MedidorRed.debeGuardar(5_000_000L, 0L))
        assertFalse(MedidorRed.debeGuardar(null, -1L))
    }

    @Test
    fun `guarda cuando no hay dato previo`() {
        assertTrue(MedidorRed.debeGuardar(null, 3_000_000L))
        assertTrue(MedidorRed.debeGuardar(0L, 3_000_000L))
    }

    @Test
    fun `no guarda si el cambio es menor del 10 por ciento`() {
        assertFalse(MedidorRed.debeGuardar(10_000_000L, 10_500_000L))
        assertFalse(MedidorRed.debeGuardar(10_000_000L, 9_500_000L))
    }

    @Test
    fun `guarda si el cambio es del 10 por ciento o mas`() {
        assertTrue(MedidorRed.debeGuardar(10_000_000L, 11_000_000L))
        assertTrue(MedidorRed.debeGuardar(10_000_000L, 8_000_000L))
    }

    @Test
    fun `por debajo de 512 KB no es medicion real`() {
        assertFalse(MedidorRed.esMedicionReal(0L))
        assertFalse(MedidorRed.esMedicionReal(512L * 1024 - 1))
    }

    @Test
    fun `desde 512 KB es medicion real`() {
        assertTrue(MedidorRed.esMedicionReal(512L * 1024))
        assertTrue(MedidorRed.esMedicionReal(5_000_000L))
    }
}
