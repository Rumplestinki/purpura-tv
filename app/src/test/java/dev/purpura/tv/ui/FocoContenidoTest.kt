package dev.purpura.tv.ui

import dev.purpura.tv.ui.navegacion.Destino
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocoContenidoTest {

    @Test
    fun siAjustesYaTieneElFocoNoSeRepiteLaPeticion() {
        assertFalse(debePedirFocoContenido(Destino.Ajustes, contenidoTieneFoco = true))
    }

    @Test
    fun siAjustesAunNoTieneElFocoSePide() {
        assertTrue(debePedirFocoContenido(Destino.Ajustes, contenidoTieneFoco = false))
    }

    @Test
    fun enLasDemasSeccionesSePideSiempre() {
        (Destino.entries - Destino.Ajustes).forEach { destino ->
            assertTrue(debePedirFocoContenido(destino, contenidoTieneFoco = true))
            assertTrue(debePedirFocoContenido(destino, contenidoTieneFoco = false))
        }
    }
}
