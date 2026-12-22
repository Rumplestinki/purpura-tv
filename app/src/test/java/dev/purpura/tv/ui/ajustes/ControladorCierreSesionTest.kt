package dev.purpura.tv.ui.ajustes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControladorCierreSesionTest {

    @Test
    fun cancelarNoCierraLaSesion() {
        var cierres = 0
        val controlador = ControladorCierreSesion(onCerrarSesionConfirmado = { cierres++ })

        controlador.solicitarCierre()
        assertTrue(controlador.mostrandoDialogo.value)
        assertEquals(0, cierres)

        controlador.cancelar()
        assertFalse(controlador.mostrandoDialogo.value)
        assertEquals(0, cierres)
    }

    @Test
    fun pulsarAtrasCierraDialogoSinCerrarSesion() {
        var cierres = 0
        val controlador = ControladorCierreSesion(onCerrarSesionConfirmado = { cierres++ })

        assertFalse(controlador.alPulsarAtras())

        controlador.solicitarCierre()
        assertTrue(controlador.alPulsarAtras())
        assertFalse(controlador.mostrandoDialogo.value)
        assertEquals(0, cierres)
    }

    @Test
    fun confirmarSoloCierraSesionCuandoElDialogoEstaVisible() {
        var cierres = 0
        val controlador = ControladorCierreSesion(onCerrarSesionConfirmado = { cierres++ })

        controlador.confirmar()
        assertEquals(0, cierres)

        controlador.solicitarCierre()
        controlador.confirmar()
        assertFalse(controlador.mostrandoDialogo.value)
        assertEquals(1, cierres)

        controlador.confirmar()
        assertEquals(1, cierres)
    }
}
