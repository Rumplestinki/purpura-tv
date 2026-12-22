package dev.purpura.tv.ui.reproductor

import org.junit.Assert.assertEquals
import org.junit.Test

class DecisionAtrasTest {

    @Test
    fun conPanelYTecladoAbiertosSoloOcultaElTeclado() {
        assertEquals(
            AccionAtras.OCULTAR_TECLADO,
            decidirAtras(panelAbierto = true, tecladoVisible = true, reproduciendo = true),
        )
    }

    @Test
    fun conPanelAbiertoSinTecladoCierraElPanelYNoElReproductor() {
        assertEquals(
            AccionAtras.CERRAR_PANEL,
            decidirAtras(panelAbierto = true, tecladoVisible = false, reproduciendo = true),
        )
    }

    @Test
    fun sinPanelReproduciendoIntentaPrimeroLaCapa() {
        assertEquals(
            AccionAtras.INTENTAR_CAPA,
            decidirAtras(panelAbierto = false, tecladoVisible = false, reproduciendo = true),
        )
    }

    @Test
    fun sinPanelYSinReproducirCierraElReproductor() {
        assertEquals(
            AccionAtras.CERRAR_REPRODUCTOR,
            decidirAtras(panelAbierto = false, tecladoVisible = false, reproduciendo = false),
        )
    }

    @Test
    fun unTecladoVisibleSinPanelNoCambiaLaDecision() {
        assertEquals(
            AccionAtras.INTENTAR_CAPA,
            decidirAtras(panelAbierto = false, tecladoVisible = true, reproduciendo = true),
        )
    }
}
