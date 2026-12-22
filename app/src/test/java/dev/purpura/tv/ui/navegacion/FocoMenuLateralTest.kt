package dev.purpura.tv.ui.navegacion

import androidx.compose.ui.focus.FocusDirection
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocoMenuLateralTest {

    @Test
    fun izquierdaDesdeElContenidoAbreElMenu() {
        assertTrue(menuAceptaFoco(FocusDirection.Left, peticionDelUsuario = false))
    }

    @Test
    fun unaPeticionExplicitaAbreElMenuConCualquierDireccion() {
        assertTrue(menuAceptaFoco(FocusDirection.Enter, peticionDelUsuario = true))
        assertTrue(menuAceptaFoco(FocusDirection.Next, peticionDelUsuario = true))
    }

    @Test
    fun laReasignacionAutomaticaDelFocoNoAbreElMenu() {
        assertFalse(menuAceptaFoco(FocusDirection.Enter, peticionDelUsuario = false))
        assertFalse(menuAceptaFoco(FocusDirection.Next, peticionDelUsuario = false))
        assertFalse(menuAceptaFoco(FocusDirection.Down, peticionDelUsuario = false))
        assertFalse(menuAceptaFoco(FocusDirection.Right, peticionDelUsuario = false))
    }

    @Test
    fun sinNadaEnfocadoSeRecuperaElFocoEnElContenido() {
        assertTrue(debeRecuperarFocoTrasRechazo(hayAlgoEnfocado = false, salirPendiente = false, ventanaEnfocada = true))
    }

    @Test
    fun noSeRecuperaSiHayFocoSiEstaElDialogoDeSalirONoHayVentana() {
        assertFalse(debeRecuperarFocoTrasRechazo(hayAlgoEnfocado = true, salirPendiente = false, ventanaEnfocada = true))
        assertFalse(debeRecuperarFocoTrasRechazo(hayAlgoEnfocado = false, salirPendiente = true, ventanaEnfocada = true))
        assertFalse(debeRecuperarFocoTrasRechazo(hayAlgoEnfocado = false, salirPendiente = false, ventanaEnfocada = false))
    }
}
