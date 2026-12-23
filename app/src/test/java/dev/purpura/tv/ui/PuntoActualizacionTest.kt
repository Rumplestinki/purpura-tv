package dev.purpura.tv.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PuntoActualizacionTest {

    @Test
    fun soloSaleConVersionNuevaYAvisosActivados() {
        assertTrue(mostrarPuntoActualizacion(hayVersion = true, avisar = true))
        assertFalse(mostrarPuntoActualizacion(hayVersion = true, avisar = false))
        assertFalse(mostrarPuntoActualizacion(hayVersion = false, avisar = true))
        assertFalse(mostrarPuntoActualizacion(hayVersion = false, avisar = false))
    }
}
