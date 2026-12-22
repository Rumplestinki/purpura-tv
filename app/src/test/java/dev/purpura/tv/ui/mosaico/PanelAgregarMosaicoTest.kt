package dev.purpura.tv.ui.mosaico

import org.junit.Assert.assertEquals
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

    @Test
    fun atrasConTecladoVisibleCierraTecladoConYSinTexto() {
        assertEquals(
            AccionAtrasPanelAgregar.CerrarTeclado,
            accionAtrasPanelAgregar(tecladoVisible = true, consulta = ""),
        )
        assertEquals(
            AccionAtrasPanelAgregar.CerrarTeclado,
            accionAtrasPanelAgregar(tecladoVisible = true, consulta = "minecraft"),
        )
    }

    @Test
    fun atrasSinTecladoYConTextoLimpiaConsulta() {
        assertEquals(
            AccionAtrasPanelAgregar.LimpiarConsulta,
            accionAtrasPanelAgregar(tecladoVisible = false, consulta = "minecraft"),
        )
        assertEquals(
            AccionAtrasPanelAgregar.LimpiarConsulta,
            accionAtrasPanelAgregar(tecladoVisible = false, consulta = "a"),
        )
    }

    @Test
    fun atrasSinTecladoYSinTextoCierraPanel() {
        assertEquals(
            AccionAtrasPanelAgregar.CerrarPanel,
            accionAtrasPanelAgregar(tecladoVisible = false, consulta = ""),
        )
    }
}
