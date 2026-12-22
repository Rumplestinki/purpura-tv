package dev.purpura.tv.ui.explorar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColumnasCategoriasTest {

    @Test
    fun calculaColumnasCategoriasParaAnchosEstandar() {
        assertEquals(6, columnasCategorias(960))
        assertEquals(8, columnasCategorias(1280))
        assertEquals(4, columnasCategorias(640))
        assertEquals(3, columnasCategorias(411))
    }

    @Test
    fun acotaColumnasCategoriasEnExtremos() {
        assertEquals(2, columnasCategorias(0))
        assertEquals(2, columnasCategorias(200))
        assertEquals(8, columnasCategorias(2400))
    }

    @Test
    fun columnasDirectosRespetaAnchoDeTarjetaYSeparacion() {
        assertEquals(4, columnasDirectos(anchoDisponibleDp = 792f, anchoTarjetaDp = 172f, separacionDp = 16f))
        assertEquals(1, columnasDirectos(anchoDisponibleDp = 150f, anchoTarjetaDp = 172f, separacionDp = 16f))
        assertTrue(columnasDirectos(anchoDisponibleDp = 1100f, anchoTarjetaDp = 196f, separacionDp = 20f) >= 5)
    }
}
