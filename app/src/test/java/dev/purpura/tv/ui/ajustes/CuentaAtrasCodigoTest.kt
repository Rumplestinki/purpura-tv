package dev.purpura.tv.ui.ajustes

import org.junit.Assert.assertEquals
import org.junit.Test

class CuentaAtrasCodigoTest {

    private val caducaEnMs = 5_000L + 30 * 60_000L

    @Test
    fun `a los 20 minutos de un codigo de 30 faltan 10`() {
        assertEquals(600, segundosRestantes(caducaEnMs, ahoraMs = 5_000L + 20 * 60_000L))
    }

    @Test
    fun `recien pedido falta todo`() {
        assertEquals(1_800, segundosRestantes(caducaEnMs, ahoraMs = 5_000L))
    }

    @Test
    fun `solo llega a cero cuando ha caducado`() {
        assertEquals(1, segundosRestantes(caducaEnMs, ahoraMs = caducaEnMs - 1))
        assertEquals(0, segundosRestantes(caducaEnMs, ahoraMs = caducaEnMs))
        assertEquals(0, segundosRestantes(caducaEnMs, ahoraMs = caducaEnMs + 60_000L))
    }
}
