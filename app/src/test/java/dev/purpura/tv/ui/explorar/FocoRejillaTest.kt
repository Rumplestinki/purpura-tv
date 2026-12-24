package dev.purpura.tv.ui.explorar

import org.junit.Assert.assertEquals
import org.junit.Test

class FocoRejillaTest {

    @Test
    fun `arriba en la primera fila no hay tarjeta`() {
        assertEquals(SIN_TARJETA, indiceArriba(0, 4))
        assertEquals(SIN_TARJETA, indiceArriba(3, 4))
    }

    @Test
    fun `arriba conserva la columna`() {
        assertEquals(1, indiceArriba(5, 4))
        assertEquals(7, indiceArriba(11, 4))
    }

    @Test
    fun `abajo conserva la columna`() {
        assertEquals(7, indiceAbajo(3, 4, 12))
        assertEquals(8, indiceAbajo(4, 4, 12))
    }

    @Test
    fun `abajo con la ultima fila incompleta cae en la ultima tarjeta`() {
        // 10 tarjetas, 4 columnas: la última fila tiene las columnas 0 y 1.
        assertEquals(9, indiceAbajo(7, 4, 10))
        assertEquals(9, indiceAbajo(6, 4, 10))
        assertEquals(9, indiceAbajo(5, 4, 10))
        assertEquals(8, indiceAbajo(4, 4, 10))
        assertEquals(5, indiceAbajo(1, 4, 10))
    }

    @Test
    fun `abajo desde la ultima fila no hay tarjeta`() {
        assertEquals(SIN_TARJETA, indiceAbajo(9, 4, 10))
        assertEquals(SIN_TARJETA, indiceAbajo(8, 4, 10))
        assertEquals(SIN_TARJETA, indiceAbajo(11, 4, 12))
        assertEquals(SIN_TARJETA, indiceAbajo(0, 4, 3))
    }
}
