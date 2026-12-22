package dev.purpura.tv.ui.mosaico

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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

    private fun separacionConTeclado(anchoPantalla: Float, ancho: Dp): Float =
        (anchoPantalla - 12f - ancho.value) - (anchoPantalla / 2f + 210f)

    @Test
    fun anchoDelPanelDejaAlMenos16dpConElTecladoCuandoLaPantallaLoPermite() {
        listOf(960f, 1280f, 1920f).forEach { pantalla ->
            val ancho = anchoPanelAgregar(anchoPanelChat = 500.dp, anchoPantalla = pantalla.dp)
            assertTrue(
                "pantalla $pantalla: separación ${separacionConTeclado(pantalla, ancho)}",
                separacionConTeclado(pantalla, ancho) >= 16f,
            )
        }
    }

    @Test
    fun anchoDelPanelNoPasaDelAnchoDeHoyEnPantallasGrandes() {
        assertEquals(500.dp, anchoPanelAgregar(anchoPanelChat = 500.dp, anchoPantalla = 1920.dp))
    }

    @Test
    fun anchoDelPanelSeLimitaPorElTecladoEn960y1280() {
        assertEquals(242.dp, anchoPanelAgregar(anchoPanelChat = 500.dp, anchoPantalla = 960.dp))
        assertEquals(402.dp, anchoPanelAgregar(anchoPanelChat = 500.dp, anchoPantalla = 1280.dp))
    }

    @Test
    fun anchoDelPanelNuncaBajaDe220dp() {
        assertEquals(220.dp, anchoPanelAgregar(anchoPanelChat = 500.dp, anchoPantalla = 640.dp))
        assertEquals(220.dp, anchoPanelAgregar(anchoPanelChat = 100.dp, anchoPantalla = 1920.dp))
    }
}
