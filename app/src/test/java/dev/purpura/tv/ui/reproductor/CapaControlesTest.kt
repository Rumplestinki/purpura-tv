package dev.purpura.tv.ui.reproductor

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapaControlesTest {

    @Test
    fun sinReservaEn1080pNoUsaFilaCompacta() {
        val disponible = calcularAnchoDisponibleControles(
            anchoPantalla = 960.dp,
            anchoReservadoFin = 0.dp,
            margenHorizontal = 48.dp,
        )

        assertEquals(864.dp, disponible)
        assertFalse(
            decidirFilaCompacta(
                anchoPantalla = 960.dp,
                anchoReservadoFin = 0.dp,
                margenHorizontal = 48.dp,
            ),
        )
    }

    @Test
    fun conChatVisibleEn1080pUsaFilaCompactaEnTodosLosAnchos() {
        listOf(240.dp, 310.dp, 380.dp).forEach { anchoChat ->
            assertTrue(
                decidirFilaCompacta(
                    anchoPantalla = 960.dp,
                    anchoReservadoFin = anchoChat,
                    margenHorizontal = 48.dp,
                ),
            )
        }
    }

    @Test
    fun umbralExactoNoUsaFilaCompactaYUnDpMenosSi() {
        assertFalse(
            decidirFilaCompacta(
                anchoPantalla = UMBRAL_FILA_COMPACTA_DP + 200.dp,
                anchoReservadoFin = 120.dp,
                margenHorizontal = 40.dp,
            ),
        )
        assertTrue(
            decidirFilaCompacta(
                anchoPantalla = UMBRAL_FILA_COMPACTA_DP + 199.dp,
                anchoReservadoFin = 120.dp,
                margenHorizontal = 40.dp,
            ),
        )
    }

    @Test
    fun enPantallaPequenaSinChatUsaFilaCompacta() {
        val disponible = calcularAnchoDisponibleControles(
            anchoPantalla = 640.dp,
            anchoReservadoFin = 0.dp,
            margenHorizontal = 24.dp,
        )

        assertEquals(592.dp, disponible)
        assertTrue(
            decidirFilaCompacta(
                anchoPantalla = 640.dp,
                anchoReservadoFin = 0.dp,
                margenHorizontal = 24.dp,
            ),
        )
    }

    @Test
    fun reservaMayorQuePantallaNoProduceAnchoNegativo() {
        val disponible = calcularAnchoDisponibleControles(
            anchoPantalla = 640.dp,
            anchoReservadoFin = 700.dp,
            margenHorizontal = 32.dp,
        )

        assertEquals(0.dp, disponible)
        assertTrue(
            decidirFilaCompacta(
                anchoPantalla = 640.dp,
                anchoReservadoFin = 700.dp,
                margenHorizontal = 32.dp,
            ),
        )
    }

    @Test
    fun reservaOMargenNegativosSeTratanComoCero() {
        val disponible = calcularAnchoDisponibleControles(
            anchoPantalla = 960.dp,
            anchoReservadoFin = (-50).dp,
            margenHorizontal = (-10).dp,
        )

        assertEquals(960.dp, disponible)
        assertFalse(
            decidirFilaCompacta(
                anchoPantalla = 960.dp,
                anchoReservadoFin = (-50).dp,
                margenHorizontal = (-10).dp,
            ),
        )
    }

    @Test
    fun anchoReservadoControlesReservaEnModosConPanel() {
        assertEquals(
            300.dp,
            calcularAnchoReservadoControles(
                mostrarChat = true,
                tieneChat = true,
                modoChat = ModoChat.LADO_A_LADO,
                anchoPanelChat = 300.dp,
            ),
        )
        assertEquals(
            300.dp,
            calcularAnchoReservadoControles(
                mostrarChat = true,
                tieneChat = true,
                modoChat = ModoChat.SUPERPUESTO,
                anchoPanelChat = 300.dp,
            ),
        )
    }

    @Test
    fun anchoReservadoControlesEsCeroSinChatOConChatOculto() {
        assertEquals(
            0.dp,
            calcularAnchoReservadoControles(
                mostrarChat = true,
                tieneChat = true,
                modoChat = ModoChat.OCULTO,
                anchoPanelChat = 300.dp,
            ),
        )
        assertEquals(
            0.dp,
            calcularAnchoReservadoControles(
                mostrarChat = false,
                tieneChat = true,
                modoChat = ModoChat.LADO_A_LADO,
                anchoPanelChat = 300.dp,
            ),
        )
        assertEquals(
            0.dp,
            calcularAnchoReservadoControles(
                mostrarChat = true,
                tieneChat = false,
                modoChat = ModoChat.LADO_A_LADO,
                anchoPanelChat = 300.dp,
            ),
        )
    }
}
