package dev.purpura.tv.ui.comun

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PulsacionOkTest {

    @Test
    fun `pulsacion corta dispara solo onCorta`() {
        val controlador = ControladorPulsacionOk()

        val down = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )
        assertTrue(down.consumido)
        assertTrue(down.programarTemporizadorLarga)
        assertFalse(down.ejecutarCorta)

        val up = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.UP,
        )
        assertTrue(up.consumido)
        assertTrue(up.cancelarTemporizadorLarga)
        assertTrue(up.ejecutarCorta)
        assertFalse(controlador.alVencerTemporizadorLarga())
    }

    @Test
    fun `pulsacion larga dispara solo onLarga una sola vez y al soltar no pasa nada`() {
        val controlador = ControladorPulsacionOk()

        val down = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )
        assertTrue(down.consumido)
        assertTrue(down.programarTemporizadorLarga)

        assertTrue(controlador.alVencerTemporizadorLarga())
        assertFalse(controlador.alVencerTemporizadorLarga())

        val up = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.UP,
        )
        assertTrue(up.consumido)
        assertFalse(up.ejecutarCorta)
    }

    @Test
    fun `perder el foco a mitad cancela sin disparar ninguna accion`() {
        val controlador = ControladorPulsacionOk()

        controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )
        assertTrue(controlador.hayPulsacionActiva)
        assertTrue(controlador.cancelar())
        assertFalse(controlador.hayPulsacionActiva)

        assertFalse(controlador.alVencerTemporizadorLarga())
        val up = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.UP,
        )
        assertTrue(up.consumido)
        assertFalse(up.ejecutarCorta)
    }

    @Test
    fun `deshabilitar a mitad cancela sin disparar ninguna accion`() {
        val controlador = ControladorPulsacionOk()

        controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )
        assertTrue(controlador.actualizarHabilitado(false))
        assertFalse(controlador.alVencerTemporizadorLarga())

        val upDeshabilitado = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.UP,
        )
        assertFalse(upDeshabilitado.consumido)
        assertFalse(upDeshabilitado.ejecutarCorta)

        val downDeshabilitado = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )
        assertFalse(downDeshabilitado.consumido)
        assertFalse(downDeshabilitado.programarTemporizadorLarga)
    }

    @Test
    fun `tras pulsacion larga sin recibir keyUp la siguiente pulsacion corta funciona a la primera`() {
        val controlador = ControladorPulsacionOk()

        controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )
        assertTrue(controlador.alVencerTemporizadorLarga())
        // El diálogo toma el foco y se queda con el KeyUp; la tarjeta nunca lo recibe.
        controlador.cancelar()

        val nuevoDown = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )
        assertTrue(nuevoDown.consumido)
        assertTrue(nuevoDown.programarTemporizadorLarga)

        val nuevoUp = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.UP,
        )
        assertTrue(nuevoUp.consumido)
        assertTrue(nuevoUp.ejecutarCorta)
    }

    @Test
    fun `tras pulsacion larga cancelada la siguiente pulsacion corta funciona a la primera`() {
        val controlador = ControladorPulsacionOk()

        controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )
        assertTrue(controlador.actualizarHabilitado(false))
        assertFalse(controlador.actualizarHabilitado(true))

        val down = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )
        assertTrue(down.consumido)
        assertTrue(down.programarTemporizadorLarga)

        val up = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.UP,
        )
        assertTrue(up.consumido)
        assertTrue(up.ejecutarCorta)
    }

    @Test
    fun `repeticiones de tecla no disparan nada extra`() {
        val controlador = ControladorPulsacionOk()

        val primero = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )
        assertTrue(primero.consumido)
        assertTrue(primero.programarTemporizadorLarga)

        val rep1 = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 1,
        )
        val rep2 = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 3,
        )
        val downDuplicado = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )

        assertTrue(rep1.consumido)
        assertFalse(rep1.programarTemporizadorLarga)
        assertFalse(rep1.ejecutarCorta)

        assertTrue(rep2.consumido)
        assertFalse(rep2.programarTemporizadorLarga)
        assertFalse(rep2.ejecutarCorta)

        assertTrue(downDuplicado.consumido)
        assertFalse(downDuplicado.programarTemporizadorLarga)
        assertFalse(downDuplicado.ejecutarCorta)

        assertTrue(controlador.alVencerTemporizadorLarga())

        val repTrasLarga = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 4,
        )
        assertTrue(repTrasLarga.consumido)
        assertFalse(repTrasLarga.programarTemporizadorLarga)
        assertFalse(controlador.hayPulsacionActiva)
    }

    @Test
    fun `sin accion larga no programa temporizador y permite pulsacion corta`() {
        val controlador = ControladorPulsacionOk()

        val down = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
            tieneAccionLarga = false,
        )
        assertTrue(down.consumido)
        assertFalse(down.programarTemporizadorLarga)

        val up = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.UP,
            tieneAccionLarga = false,
        )
        assertTrue(up.consumido)
        assertTrue(up.ejecutarCorta)
    }

    @Test
    fun `no altera estado con otras teclas ni otros tipos de evento`() {
        val controlador = ControladorPulsacionOk()

        controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )
        val otraTeclaDown = controlador.procesarEvento(
            esTeclaConfirmacion = false,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
        )
        val otraTeclaUp = controlador.procesarEvento(
            esTeclaConfirmacion = false,
            tipo = TipoEventoTecla.UP,
        )
        val otroTipo = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.OTRO,
        )

        assertFalse(otraTeclaDown.consumido)
        assertFalse(otraTeclaUp.consumido)
        assertFalse(otroTipo.consumido)
        assertTrue(controlador.hayPulsacionActiva)

        val up = controlador.procesarEvento(
            esTeclaConfirmacion = true,
            tipo = TipoEventoTecla.UP,
        )
        assertTrue(up.ejecutarCorta)
    }
}
