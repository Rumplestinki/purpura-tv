package dev.purpura.tv.datos.avisos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContadorPrimerPlanoTest {

    @Test
    fun ceroAUnoDisparaPrimerPlano() {
        var entradas = 0
        var salidas = 0
        val contador = ContadorPrimerPlano(
            alEntrarEnPrimerPlano = { entradas++ },
            alSalirDePrimerPlano = { salidas++ },
        )

        assertFalse(contador.enPrimerPlano)
        contador.alIniciarActividad()

        assertTrue(contador.enPrimerPlano)
        assertEquals(1, entradas)
        assertEquals(0, salidas)
    }

    @Test
    fun pasarDeInicioAReproductorNoCuentaComoSalirDeLaApp() {
        var entradas = 0
        var salidas = 0
        val contador = ContadorPrimerPlano(
            alEntrarEnPrimerPlano = { entradas++ },
            alSalirDePrimerPlano = { salidas++ },
        )

        // 0 -> 1 (MainActivity onStart)
        contador.alIniciarActividad()
        // 1 -> 2 (ReproductorActivity onStart)
        contador.alIniciarActividad()
        // 2 -> 1 (MainActivity onStop)
        contador.alDetenerActividad()

        assertTrue(contador.enPrimerPlano)
        assertEquals(1, entradas)
        assertEquals(0, salidas)
    }

    @Test
    fun unoACeroDisparaSegundoPlanoYVolverAEntrarReactiva() {
        var entradas = 0
        var salidas = 0
        val contador = ContadorPrimerPlano(
            alEntrarEnPrimerPlano = { entradas++ },
            alSalirDePrimerPlano = { salidas++ },
        )

        contador.alIniciarActividad()
        contador.alDetenerActividad()

        assertFalse(contador.enPrimerPlano)
        assertEquals(1, entradas)
        assertEquals(1, salidas)

        // Un stop extra en 0 no dispara salida de nuevo ni deja el contador negativo
        contador.alDetenerActividad()
        assertEquals(1, salidas)

        // Volver a la app (0 -> 1) dispara primer plano otra vez
        contador.alIniciarActividad()
        assertTrue(contador.enPrimerPlano)
        assertEquals(2, entradas)
        assertEquals(1, salidas)
    }
}
