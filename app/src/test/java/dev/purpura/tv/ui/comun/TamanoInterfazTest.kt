package dev.purpura.tv.ui.comun

import androidx.compose.ui.unit.dp
import dev.purpura.tv.ui.explorar.columnasDirectos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TamanoInterfazTest {

    @Test
    fun factoresYValorPredeterminado() {
        assertEquals(0.80f, TamanoInterfaz.COMPACTO.factor, 0f)
        assertEquals(0.90f, TamanoInterfaz.NORMAL.factor, 0f)
        assertEquals(1.0f, TamanoInterfaz.GRANDE.factor, 0f)
        assertEquals(TamanoInterfaz.COMPACTO, TamanoInterfaz.PREDETERMINADO)
    }

    @Test
    fun desdeValorRecuperaCadaOpcionYCaeEnCompacto() {
        TamanoInterfaz.entries.forEach {
            assertEquals(it, TamanoInterfaz.desdeValor(it.valorPreferencia))
        }
        assertEquals(TamanoInterfaz.COMPACTO, TamanoInterfaz.desdeValor(null))
        assertEquals(TamanoInterfaz.COMPACTO, TamanoInterfaz.desdeValor("otro"))
    }

    @Test
    fun grandeMantieneCuatroDirectosPorFilaComoHoy() {
        assertEquals(4, columnasEnRejilla(TamanoInterfaz.GRANDE))
    }

    @Test
    fun compactoA960x540CabenCincoDirectosEnRejillas() {
        assertTrue(columnasEnRejilla(TamanoInterfaz.COMPACTO) >= 5)
    }

    @Test
    fun compactoA960x540CabenAlMenosCincoDirectosEnFilasDeInicio() {
        val d = dimensiones(TamanoInterfaz.COMPACTO)
        val visibles = calcularTarjetasVisibles(d.anchoDisponibleFila, d.anchoTarjeta, d.separacionTarjetas)
        assertTrue("visibles=$visibles", visibles >= 5f)
    }

    private fun dimensiones(tamano: TamanoInterfaz) = calcularDimensionesPantalla(
        ancho = (960f / tamano.factor).dp,
        alto = (540f / tamano.factor).dp,
    )

    // Replica PantallaCategoria: ancho interior = ancho - 2 * margen (cota alta: sin restar el menú).
    private fun columnasEnRejilla(tamano: TamanoInterfaz): Int {
        val d = dimensiones(tamano)
        return columnasDirectos(
            anchoDisponibleDp = d.anchoPantalla.value - d.margenHorizontal.value * 2f,
            anchoTarjetaDp = d.anchoTarjeta.value,
            separacionDp = d.separacionTarjetas.value,
        )
    }
}
