package dev.purpura.tv.ui.comun

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.purpura.tv.ui.reproductor.AnchoChat
import dev.purpura.tv.ui.reproductor.LetraChat
import org.junit.Assert.assertEquals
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
            val limiteInferior = minOf(ANCHO_PANEL_CHAT_MIN_DP, escenario.ancho.value * 0.5f)

            assertTrue(
                "${escenario.nombre}: anchoPanelChat=${dim.anchoPanelChat} fuera de limites",
                dim.anchoPanelChat.value in limiteInferior..ANCHO_PANEL_CHAT_MAX_DP,
            )
            assertTrue(
                "${escenario.nombre}: anchoPanelChat=${dim.anchoPanelChat} debe dejar al menos la mitad al video (${escenario.ancho})",
                dim.anchoPanelChat.value <= escenario.ancho.value * 0.5f + 0.01f,
            )
            assertTrue(
                "${escenario.nombre}: tamanoTextoChat=${dim.tamanoTextoChat} fuera de limites",
                dim.tamanoTextoChat.value in TAMANO_TEXTO_CHAT_MIN_SP..TAMANO_TEXTO_CHAT_MAX_SP,
            )
        }
    }

    @Test
    fun calcularAnchoPanelChatRespetaLimitesYMitadParaVideoEn720p1080pY4k() {
        val anchosTv = listOf(
            "720p xhdpi" to 640.dp,
            "1080p xhdpi / 4K xxxhdpi" to 960.dp,
            "720p mdpi / 4K xxhdpi" to 1280.dp,
            "1080p mdpi / 4K xhdpi" to 1920.dp,
            "4K mdpi" to 3840.dp,
        )

        anchosTv.forEach { (nombre, anchoPantalla) ->
            val chico = calcularAnchoPanelChat(anchoPantalla, AnchoChat.CHICO)
            val mediano = calcularAnchoPanelChat(anchoPantalla, AnchoChat.MEDIANO)
            val grande = calcularAnchoPanelChat(anchoPantalla, AnchoChat.GRANDE)

            listOf(
                AnchoChat.CHICO to chico,
                AnchoChat.MEDIANO to mediano,
                AnchoChat.GRANDE to grande,
            ).forEach { (opcion, resultado) ->
                val anchoVideo = anchoPantalla - resultado
                assertTrue(
                    "$nombre ($opcion): anchoVideo=$anchoVideo debe ser al menos la mitad de $anchoPantalla",
                    anchoVideo.value >= anchoPantalla.value * 0.5f - 0.01f,
                )
            }

            assertTrue("$nombre: CHICO ($chico) <= MEDIANO ($mediano)", chico <= mediano)
            assertTrue("$nombre: MEDIANO ($mediano) <= GRANDE ($grande)", mediano <= grande)
        }

        // Valores exactos por resolucion
        assertEquals(200f, calcularAnchoPanelChat(640.dp, AnchoChat.CHICO).value, 0.01f)
        assertEquals(260f, calcularAnchoPanelChat(640.dp, AnchoChat.MEDIANO).value, 0.01f)
        assertEquals(320f, calcularAnchoPanelChat(640.dp, AnchoChat.GRANDE).value, 0.01f)

        assertEquals(211.2f, calcularAnchoPanelChat(960.dp, AnchoChat.CHICO).value, 0.01f)
        assertEquals(268.8f, calcularAnchoPanelChat(960.dp, AnchoChat.MEDIANO).value, 0.01f)
        assertEquals(345.6f, calcularAnchoPanelChat(960.dp, AnchoChat.GRANDE).value, 0.01f)

        assertEquals(281.6f, calcularAnchoPanelChat(1280.dp, AnchoChat.CHICO).value, 0.01f)
        assertEquals(358.4f, calcularAnchoPanelChat(1280.dp, AnchoChat.MEDIANO).value, 0.01f)
        assertEquals(460.8f, calcularAnchoPanelChat(1280.dp, AnchoChat.GRANDE).value, 0.01f)

        assertEquals(330f, calcularAnchoPanelChat(1920.dp, AnchoChat.CHICO).value, 0.01f)
        assertEquals(420f, calcularAnchoPanelChat(1920.dp, AnchoChat.MEDIANO).value, 0.01f)
        assertEquals(560f, calcularAnchoPanelChat(1920.dp, AnchoChat.GRANDE).value, 0.01f)

        assertEquals(330f, calcularAnchoPanelChat(3840.dp, AnchoChat.CHICO).value, 0.01f)
        assertEquals(420f, calcularAnchoPanelChat(3840.dp, AnchoChat.MEDIANO).value, 0.01f)
        assertEquals(560f, calcularAnchoPanelChat(3840.dp, AnchoChat.GRANDE).value, 0.01f)
    }

    @Test
    fun medianoYMedianaDanExactamenteLasMedidasDeHoy() {
        listOf(
            640.dp to 360.dp,
            960.dp to 540.dp,
            1280.dp to 720.dp,
            1920.dp to 1080.dp,
            3840.dp to 2160.dp,
        ).forEach { (ancho, alto) ->
            val dim = calcularDimensionesPantalla(ancho, alto)
            val esperadoAnchoHoy = (ancho.value * 0.28f)
                .coerceIn(ANCHO_PANEL_CHAT_MIN_DP, ANCHO_PANEL_CHAT_MAX_DP)
            assertEquals(esperadoAnchoHoy, calcularAnchoPanelChat(ancho, AnchoChat.MEDIANO).value, 0.001f)
            assertEquals(esperadoAnchoHoy, dim.anchoPanelChat.value, 0.001f)
            assertEquals(dim.tamanoTextoChat, calcularTamanoTextoChat(dim.tamanoTextoChat, LetraChat.MEDIANA))
            assertEquals(
                dim.tamanoTextoChat.value * 0.85f,
                calcularTamanoTextoChat(dim.tamanoTextoChat, LetraChat.CHICA).value,
                0.001f,
            )
            assertEquals(
                dim.tamanoTextoChat.value * 1.3f,
                calcularTamanoTextoChat(dim.tamanoTextoChat, LetraChat.GRANDE).value,
                0.001f,
            )
        }
    }

    @Test
    fun mismosPixelesConOtraDensidadDanOtrasMedidas() {
        // 1920x1080 px: Compacto (1,6) = 1200 dp, Normal (1,8) = 1066,7 dp, Grande (2,0) = 960 dp.
        val compacto = calcularDimensionesDesdePixeles(1920, 1080, 1.6f)
        val normal = calcularDimensionesDesdePixeles(1920, 1080, 1.8f)
        val grande = calcularDimensionesDesdePixeles(1920, 1080, 2.0f)

        assertEquals(1200f, compacto.anchoPantalla.value, 0.01f)
        assertEquals(675f, compacto.altoPantalla.value, 0.01f)
        assertEquals(1920f / 1.8f, normal.anchoPantalla.value, 0.01f)
        assertEquals(1080f / 1.8f, normal.altoPantalla.value, 0.01f)
        assertEquals(960f, grande.anchoPantalla.value, 0.01f)
        assertEquals(540f, grande.altoPantalla.value, 0.01f)

        // Volver a una densidad ya usada da exactamente las mismas medidas que la primera vez.
        assertEquals(compacto, calcularDimensionesDesdePixeles(1920, 1080, 1.6f))
        assertEquals(calcularDimensionesPantalla(960.dp, 540.dp), grande)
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
            assertTrue(
                "${escenario.nombre}: tamanoAvatarInfoDirecto=${dim.tamanoAvatarInfoDirecto} fuera de limites",
                dim.tamanoAvatarInfoDirecto.value in TAMANO_AVATAR_INFO_DIRECTO_MIN_DP..TAMANO_AVATAR_INFO_DIRECTO_MAX_DP,
            )
        }
    }
}
