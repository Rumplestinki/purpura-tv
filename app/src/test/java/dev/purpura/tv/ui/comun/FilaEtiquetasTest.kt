package dev.purpura.tv.ui.comun

import org.junit.Assert.assertEquals
import org.junit.Test

class FilaEtiquetasTest {

    @Test
    fun `sin etiquetas o sin ancho no se pinta ninguna`() {
        assertEquals(0, contarEtiquetasVisibles(emptyList(), 200, 4))
        assertEquals(0, contarEtiquetasVisibles(listOf(40), 0, 4))
    }

    @Test
    fun `si caben las tres se pintan las tres`() {
        assertEquals(3, contarEtiquetasVisibles(listOf(50, 50, 50), 158, 4))
    }

    @Test
    fun `la que no cabe entera no se pinta`() {
        assertEquals(2, contarEtiquetasVisibles(listOf(50, 50, 50), 157, 4))
        assertEquals(1, contarEtiquetasVisibles(listOf(50, 50, 50), 103, 4))
    }

    @Test
    fun `no salta una grande para meter una pequena de detras`() {
        assertEquals(1, contarEtiquetasVisibles(listOf(50, 120, 10), 100, 4))
    }

    @Test
    fun `la primera siempre se pinta aunque sola no quepa`() {
        assertEquals(1, contarEtiquetasVisibles(listOf(300, 20), 100, 4))
    }

    @Test
    fun `ajuste exacto cuenta como que cabe`() {
        assertEquals(2, contarEtiquetasVisibles(listOf(48, 48), 100, 4))
    }
}
