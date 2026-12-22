package dev.purpura.tv.ui.mosaico

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelAgregarMosaicoTest {

    @Test
    fun perdidaDeFocoAntesDeTenerFocoEnEdicionNoTerminaEdicion() {
        assertFalse(
            debeSalirDeEdicionAlPerderFoco(
                editando = true,
                tuvoFocoEnEdicion = false,
            ),
        )
    }

    @Test
    fun perdidaDeFocoDespuesDeTenerFocoEnEdicionTerminaEdicion() {
        assertTrue(
            debeSalirDeEdicionAlPerderFoco(
                editando = true,
                tuvoFocoEnEdicion = true,
            ),
        )
    }

    @Test
    fun perdidaDeFocoSinEstarEditandoNoTerminaEdicion() {
        assertFalse(
            debeSalirDeEdicionAlPerderFoco(
                editando = false,
                tuvoFocoEnEdicion = false,
            ),
        )
        assertFalse(
            debeSalirDeEdicionAlPerderFoco(
                editando = false,
                tuvoFocoEnEdicion = true,
            ),
        )
    }
}
