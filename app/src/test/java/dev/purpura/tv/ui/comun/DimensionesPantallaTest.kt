package dev.purpura.tv.ui.comun

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.floor

class DimensionesPantallaTest {

    private data class EscenarioPantalla(
        val nombre: String,
        val ancho: Dp,
        val alto: Dp,
        val minTarjetas: Float,
        val maxTarjetas: Float,
        val esperaAjustesEnColumna: Boolean,
    )

    private val escenarios = listOf(
        EscenarioPantalla(
            nombre = "TV 1080p/4K tipica (960x540)",
            ancho = 960.dp,
            alto = 540.dp,
            minTarjetas = 3.5f,
            maxTarjetas = 6.0f,
            esperaAjustesEnColumna = false,
        ),
        EscenarioPantalla(
            nombre = "TV 720p a xhdpi (640x360)",
            ancho = 640.dp,
            alto = 360.dp,
            minTarjetas = 3.5f,
            maxTarjetas = 6.0f,
            esperaAjustesEnColumna = false,
        ),
        EscenarioPantalla(
            nombre = "Pantalla 1280x720",
            ancho = 1280.dp,
            alto = 720.dp,
            minTarjetas = 3.5f,
            maxTarjetas = 6.0f,
            esperaAjustesEnColumna = false,
        ),
        EscenarioPantalla(
            nombre = "Telefono vertical (411x891)",
            ancho = 411.dp,
            alto = 891.dp,
            minTarjetas = 1.5f,
            maxTarjetas = 2.5f,
            esperaAjustesEnColumna = true,
        ),
        EscenarioPantalla(
            nombre = "Tablet horizontal (1280x800)",
            ancho = 1280.dp,
            alto = 800.dp,
            minTarjetas = 3.5f,
            maxTarjetas = 6.0f,
            esperaAjustesEnColumna = false,
        ),
    )

    @Test
    fun tarjetasVisiblesPorFilaEnRangoYConTarjetaParcialDeScroll() {
        escenarios.forEach { escenario ->
            val dim = calcularDimensionesPantalla(escenario.ancho, escenario.alto)
            val visibles = calcularTarjetasVisibles(
                anchoDisponible = dim.anchoDisponibleFila,
                anchoTarjeta = dim.anchoTarjeta,
                separacion = dim.separacionTarjetas,
            )

            assertTrue(
                "${escenario.nombre}: tarjetas visibles ($visibles) fuera de [${escenario.minTarjetas}, ${escenario.maxTarjetas}]",
                visibles in escenario.minTarjetas..escenario.maxTarjetas,
            )

            val fraccion = visibles - floor(visibles)
            assertTrue(
                "${escenario.nombre}: debe mostrar tarjeta parcial como pista de scroll (fraccion=$fraccion)",
                fraccion in 0.2f..0.85f,
            )
        }
    }

    @Test
    fun margenesDentroDeSusLimitesEnTodosLosEscenarios() {
        escenarios.forEach { escenario ->
            val dim = calcularDimensionesPantalla(escenario.ancho, escenario.alto)

            assertTrue(
                "${escenario.nombre}: margenHorizontal=${dim.margenHorizontal} fuera de limites",
                dim.margenHorizontal.value in MARGEN_HORIZONTAL_MIN_DP..MARGEN_HORIZONTAL_MAX_DP,
            )
            assertTrue(
                "${escenario.nombre}: margenVertical=${dim.margenVertical} fuera de limites",
                dim.margenVertical.value in MARGEN_VERTICAL_MIN_DP..MARGEN_VERTICAL_MAX_DP,
            )
            assertTrue(
                "${escenario.nombre}: anchoMenuCerrado=${dim.anchoMenuCerrado} fuera de limites",
                dim.anchoMenuCerrado.value in ANCHO_MENU_CERRADO_MIN_DP..ANCHO_MENU_CERRADO_MAX_DP,
            )
            assertTrue(
                "${escenario.nombre}: anchoMenuAbierto=${dim.anchoMenuAbierto} fuera de limites",
                dim.anchoMenuAbierto.value in ANCHO_MENU_ABIERTO_MIN_DP..ANCHO_MENU_ABIERTO_MAX_DP,
            )
        }
    }

    @Test
    fun codigoQrCabeDentroDelAltoYAnchoDisponible() {
        escenarios.forEach { escenario ->
            val dim = calcularDimensionesPantalla(escenario.ancho, escenario.alto)
            val altoUtil = escenario.alto - dim.margenVertical * 2
            val anchoUtil = escenario.ancho - dim.anchoMenuCerrado - dim.margenHorizontal * 2

            assertTrue(
                "${escenario.nombre}: tamanoQr=${dim.tamanoQr} fuera de limites",
                dim.tamanoQr.value in TAMANO_QR_MIN_DP..TAMANO_QR_MAX_DP,
            )
            assertTrue(
                "${escenario.nombre}: tamanoQr=${dim.tamanoQr} debe caber en altoUtil=$altoUtil",
                dim.tamanoQr < altoUtil,
            )
            assertTrue(
                "${escenario.nombre}: tamanoQr=${dim.tamanoQr} debe caber en anchoUtil=$anchoUtil",
                dim.tamanoQr < anchoUtil,
            )
        }
    }

    @Test
    fun ajustesEnColumnaSoloCuandoAnchoMenorQueAltoOMenorQue600dp() {
        escenarios.forEach { escenario ->
            val dim = calcularDimensionesPantalla(escenario.ancho, escenario.alto)
            if (escenario.esperaAjustesEnColumna) {
                assertTrue("${escenario.nombre}: esperaba ajustesEnColumna=true", dim.ajustesEnColumna)
            } else {
                assertFalse("${escenario.nombre}: esperaba ajustesEnColumna=false", dim.ajustesEnColumna)
            }
        }

        // Casos limite adicionales: paisaje estrecho (< 600 dp) y vertical ancho (ancho < alto)
        assertTrue(calcularDimensionesPantalla(580.dp, 400.dp).ajustesEnColumna)
        assertTrue(calcularDimensionesPantalla(700.dp, 900.dp).ajustesEnColumna)
        assertFalse(calcularDimensionesPantalla(600.dp, 600.dp).ajustesEnColumna)
    }

    @Test
    fun panelChatYTipografiaDentroDeSusLimitesEnLosCincoTamanos() {
        escenarios.forEach { escenario ->
            val dim = calcularDimensionesPantalla(escenario.ancho, escenario.alto)

            assertTrue(
                "${escenario.nombre}: anchoPanelChat=${dim.anchoPanelChat} fuera de limites",
                dim.anchoPanelChat.value in ANCHO_PANEL_CHAT_MIN_DP..ANCHO_PANEL_CHAT_MAX_DP,
            )
            assertTrue(
                "${escenario.nombre}: anchoPanelChat=${dim.anchoPanelChat} debe ser menor que la pantalla (${escenario.ancho})",
                dim.anchoPanelChat < escenario.ancho,
            )
            assertTrue(
                "${escenario.nombre}: tamanoTextoChat=${dim.tamanoTextoChat} fuera de limites",
                dim.tamanoTextoChat.value in TAMANO_TEXTO_CHAT_MIN_SP..TAMANO_TEXTO_CHAT_MAX_SP,
            )
        }
    }

    @Test
    fun caratulaBusquedaDentroDeLimitesYProporcion3A4() {
        escenarios.forEach { escenario ->
            val dim = calcularDimensionesPantalla(escenario.ancho, escenario.alto)
            val altoUtil = escenario.alto - dim.margenVertical * 2

            assertTrue(
                "${escenario.nombre}: altoCaratulaBusqueda=${dim.altoCaratulaBusqueda} fuera de limites",
                dim.altoCaratulaBusqueda.value in ALTO_CARATULA_BUSQUEDA_MIN_DP..ALTO_CARATULA_BUSQUEDA_MAX_DP,
            )
            assertTrue(
                "${escenario.nombre}: altoCaratulaBusqueda=${dim.altoCaratulaBusqueda} debe caber en altoUtil=$altoUtil",
                dim.altoCaratulaBusqueda < altoUtil * 0.5f,
            )
            assertTrue(
                "${escenario.nombre}: anchoCategoriaBusqueda=${dim.anchoCategoriaBusqueda} debe respetar relacion 3:4",
                kotlin.math.abs(dim.anchoCategoriaBusqueda.value - dim.altoCaratulaBusqueda.value * 0.75f) < 0.01f,
            )
        }
    }
}
