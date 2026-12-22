package dev.purpura.tv.ui.ajustes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollAjustesTest {

    @Test
    fun `elemento visible al entrar no desplaza la pantalla`() {
        assertEquals(
            0f,
            calcularDesplazamientoAjustes(
                offset = 209f,
                size = 44f,
                containerSize = 540f,
                margen = 20f,
            ),
            0.01f,
        )
        assertEquals(
            0f,
            calcularDesplazamientoAjustes(
                offset = 385f,
                size = 88f,
                containerSize = 540f,
                margen = 20f,
            ),
            0.01f,
        )
    }

    @Test
    fun `elemento fuera por abajo desplaza lo minimo necesario con margen`() {
        assertEquals(
            49f,
            calcularDesplazamientoAjustes(
                offset = 505f,
                size = 64f,
                containerSize = 540f,
                margen = 20f,
            ),
            0.01f,
        )
    }

    @Test
    fun `elemento fuera por arriba desplaza hacia arriba con margen`() {
        assertEquals(
            -60f,
            calcularDesplazamientoAjustes(
                offset = -40f,
                size = 44f,
                containerSize = 540f,
                margen = 20f,
            ),
            0.01f,
        )
    }

    @Test
    fun `elemento mas alto que el contenedor alinea el borde sin pasarse`() {
        assertEquals(
            30f,
            calcularDesplazamientoAjustes(
                offset = 30f,
                size = 600f,
                containerSize = 540f,
                margen = 20f,
            ),
            0.01f,
        )
        assertEquals(
            0f,
            calcularDesplazamientoAjustes(
                offset = -20f,
                size = 600f,
                containerSize = 540f,
                margen = 20f,
            ),
            0.01f,
        )
    }

    @Test
    fun `sube al tope si el control de cuenta cabe entero en el viewport en scroll cero`() {
        assertTrue(
            debeSubirAlTopeAjustes(
                scrollActual = 180,
                topControlEnScrollCero = 209f,
                bottomControlEnScrollCero = 253f,
                altoViewport = 540f,
                margenInferior = 4f,
            ),
        )
        assertTrue(
            debeSubirAlTopeAjustes(
                scrollActual = 90,
                topControlEnScrollCero = 380f,
                bottomControlEnScrollCero = 430f,
                altoViewport = 540f,
                margenInferior = 4f,
            ),
        )
    }

    @Test
    fun `no fuerza scroll cero si el boton de cancelar queda cortado o fuera en 360dp con fontScale 1_3`() {
        // Caso esperado con QR y codigo en 640x360 dp con fontScale = 1.3:
        // en scroll = 0 el boton de cancelar queda por debajo del borde inferior (360 dp).
        assertFalse(
            debeSubirAlTopeAjustes(
                scrollActual = 120,
                topControlEnScrollCero = 355f,
                bottomControlEnScrollCero = 407f,
                altoViewport = 360f,
                margenInferior = 4f,
            ),
        )
        // Tambien si queda parcialmente cortado dentro del margen de foco inferior.
        assertFalse(
            debeSubirAlTopeAjustes(
                scrollActual = 60,
                topControlEnScrollCero = 310f,
                bottomControlEnScrollCero = 358f,
                altoViewport = 360f,
                margenInferior = 4f,
            ),
        )
    }

    @Test
    fun `no solicita subir al tope si ya esta en cero o el viewport no es valido`() {
        assertFalse(
            debeSubirAlTopeAjustes(
                scrollActual = 0,
                topControlEnScrollCero = 209f,
                bottomControlEnScrollCero = 253f,
                altoViewport = 540f,
                margenInferior = 4f,
            ),
        )
        assertFalse(
            debeSubirAlTopeAjustes(
                scrollActual = 100,
                topControlEnScrollCero = 209f,
                bottomControlEnScrollCero = 253f,
                altoViewport = 0f,
                margenInferior = 4f,
            ),
        )
    }
}
