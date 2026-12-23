package dev.purpura.tv.ui.ajustes

import dev.purpura.tv.datos.actualizacion.PreferenciasMemoria
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferenciaMenosRetrasoTest {

    @Test
    fun `viene encendida`() {
        assertTrue(PreferenciaMenosRetraso(PreferenciasMemoria()).activado())
    }

    @Test
    fun `se guarda y la lee el siguiente directo`() {
        val prefs = PreferenciasMemoria()
        PreferenciaMenosRetraso(prefs).guardar(false)
        assertFalse(PreferenciaMenosRetraso(prefs).activado())

        PreferenciaMenosRetraso(prefs).guardar(true)
        assertTrue(PreferenciaMenosRetraso(prefs).activado())
    }
}
