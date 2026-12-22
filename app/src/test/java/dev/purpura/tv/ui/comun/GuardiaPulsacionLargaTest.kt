package dev.purpura.tv.ui.comun

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardiaPulsacionLargaTest {

    @Test
    fun `ignora keyUp de confirmacion sin keyDown previo`() {
        val guardia = GuardiaConfirmacionDialogo()

        assertTrue(
            guardia.procesarEvento(
                esTeclaConfirmacion = true,
                tipo = TipoEventoTecla.UP,
            ),
        )
    }

    @Test
    fun `ignora keyDown repetido y el keyUp que le sigue`() {
        val guardia = GuardiaConfirmacionDialogo()

        assertTrue(
            guardia.procesarEvento(
                esTeclaConfirmacion = true,
                tipo = TipoEventoTecla.DOWN,
                repeatCount = 1,
            ),
        )
        assertTrue(
            guardia.procesarEvento(
                esTeclaConfirmacion = true,
                tipo = TipoEventoTecla.DOWN,
                repeatCount = 4,
            ),
        )
        assertTrue(
            guardia.procesarEvento(
                esTeclaConfirmacion = true,
                tipo = TipoEventoTecla.UP,
            ),
        )
    }

    @Test
    fun `permite confirmacion tras keyDown nuevo con repeatCount cero`() {
        val guardia = GuardiaConfirmacionDialogo()

        assertTrue(guardia.procesarEvento(true, TipoEventoTecla.UP))

        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.DOWN, repeatCount = 0))
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.UP))

        assertTrue(guardia.procesarEvento(true, TipoEventoTecla.UP))
    }

    @Test
    fun `no altera estado con otras teclas ni otros tipos de evento`() {
        val guardia = GuardiaConfirmacionDialogo()

        assertFalse(guardia.procesarEvento(false, TipoEventoTecla.DOWN, repeatCount = 0))
        assertFalse(guardia.procesarEvento(false, TipoEventoTecla.UP))
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.OTRO))
        assertTrue(guardia.procesarEvento(true, TipoEventoTecla.UP))

        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.DOWN, repeatCount = 0))
        assertFalse(guardia.procesarEvento(false, TipoEventoTecla.DOWN, repeatCount = 0))
        assertFalse(guardia.procesarEvento(false, TipoEventoTecla.UP))
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.OTRO))
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.UP))
    }

    @Test
    fun `permite flujo normal cuando se abre con tecla menu`() {
        val guardia = GuardiaConfirmacionDialogo()

        assertFalse(guardia.procesarEvento(false, TipoEventoTecla.UP))
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.DOWN, repeatCount = 0))
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.UP))
    }
}
