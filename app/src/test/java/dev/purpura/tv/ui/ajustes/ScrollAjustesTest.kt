package dev.purpura.tv.ui.ajustes

import org.junit.Assert.assertEquals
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
}
