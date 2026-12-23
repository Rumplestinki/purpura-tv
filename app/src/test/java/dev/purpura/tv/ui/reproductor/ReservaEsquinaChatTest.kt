package dev.purpura.tv.ui.reproductor

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.purpura.tv.datos.chat.EsquinaChat
import org.junit.Assert.assertEquals
import org.junit.Test

class ReservaEsquinaChatTest {

    private fun reserva(modo: ModoChat, esquina: EsquinaChat) = calcularReservaLateralChat(
        mostrarChat = true,
        tieneChat = true,
        modoChat = modo,
        esquina = esquina,
        anchoPanelChat = 300.dp,
        margenSuperpuesto = 48.dp,
    )

    @Test
    fun superpuestoReservaElLadoDeLaEsquinaSumandoElMargen() {
        assertEquals(ReservaLateralChat(0.dp, 348.dp), reserva(ModoChat.SUPERPUESTO, EsquinaChat.ABAJO_DERECHA))
        assertEquals(ReservaLateralChat(0.dp, 348.dp), reserva(ModoChat.SUPERPUESTO, EsquinaChat.ARRIBA_DERECHA))
        assertEquals(ReservaLateralChat(348.dp, 0.dp), reserva(ModoChat.SUPERPUESTO, EsquinaChat.ABAJO_IZQUIERDA))
        assertEquals(ReservaLateralChat(348.dp, 0.dp), reserva(ModoChat.SUPERPUESTO, EsquinaChat.ARRIBA_IZQUIERDA))
    }

    @Test
    fun ladoALadoSiempreReservaLaDerechaSinMargenYSinMirarLaEsquina() {
        EsquinaChat.entries.forEach { esquina ->
            assertEquals(ReservaLateralChat(0.dp, 300.dp), reserva(ModoChat.LADO_A_LADO, esquina))
        }
    }

    @Test
    fun ocultoOSinChatNoReservaNada() {
        EsquinaChat.entries.forEach { esquina ->
            assertEquals(ReservaLateralChat.NINGUNA, reserva(ModoChat.OCULTO, esquina))
            assertEquals(
                ReservaLateralChat.NINGUNA,
                calcularReservaLateralChat(
                    mostrarChat = false,
                    tieneChat = true,
                    modoChat = ModoChat.SUPERPUESTO,
                    esquina = esquina,
                    anchoPanelChat = 300.dp,
                ),
            )
            assertEquals(
                ReservaLateralChat.NINGUNA,
                calcularReservaLateralChat(
                    mostrarChat = true,
                    tieneChat = false,
                    modoChat = ModoChat.SUPERPUESTO,
                    esquina = esquina,
                    anchoPanelChat = 300.dp,
                ),
            )
        }
    }

    @Test
    fun laDerechaPorDefectoConservaLaReservaDeSiempre() {
        val antes = calcularAnchoReservadoControles(
            mostrarChat = true,
            tieneChat = true,
            modoChat = ModoChat.SUPERPUESTO,
            anchoPanelChat = 300.dp,
            margenDerechoSuperpuesto = 48.dp,
        )
        assertEquals(antes, reserva(ModoChat.SUPERPUESTO, EsquinaChat.ABAJO_DERECHA).fin)
    }

    @Test
    fun filaCompactaYAnchoDisponibleRestanLaReservaDeAmbosLados() {
        assertEquals(
            1000.dp,
            calcularAnchoDisponibleControles(
                anchoPantalla = 1600.dp,
                anchoReservadoFin = 0.dp,
                margenHorizontal = 48.dp,
                anchoReservadoInicio = 504.dp,
            ),
        )
        assertEquals(
            calcularAnchoDisponibleControles(1600.dp, 504.dp, 48.dp),
            calcularAnchoDisponibleControles(1600.dp, 0.dp, 48.dp, anchoReservadoInicio = 504.dp),
        )
        assertEquals(
            decidirFilaCompacta(anchoPantalla = 1280.dp, anchoReservadoFin = 400.dp, margenHorizontal = 48.dp),
            decidirFilaCompacta(
                anchoPantalla = 1280.dp,
                anchoReservadoFin = 0.dp,
                margenHorizontal = 48.dp,
                anchoReservadoInicio = 400.dp,
            ),
        )
    }

    @Test
    fun panelDeEscribirSoloHaceSitioConElChatDeArriba() {
        fun escribir(modo: ModoChat, esquina: EsquinaChat, paddingFinVideo: Dp = 0.dp) =
            calcularReservaPanelEscribir(
                paddingFinVideo = paddingFinVideo,
                mostrarChat = true,
                tieneChat = true,
                modoChat = modo,
                esquina = esquina,
                anchoPanelChat = 300.dp,
                margenSuperpuesto = 48.dp,
            )

        assertEquals(ReservaLateralChat(0.dp, 348.dp), escribir(ModoChat.SUPERPUESTO, EsquinaChat.ARRIBA_DERECHA))
        assertEquals(ReservaLateralChat(348.dp, 0.dp), escribir(ModoChat.SUPERPUESTO, EsquinaChat.ARRIBA_IZQUIERDA))
        assertEquals(ReservaLateralChat.NINGUNA, escribir(ModoChat.SUPERPUESTO, EsquinaChat.ABAJO_DERECHA))
        assertEquals(ReservaLateralChat.NINGUNA, escribir(ModoChat.SUPERPUESTO, EsquinaChat.ABAJO_IZQUIERDA))
        // Lado a lado y oculto siguen como antes: solo el recorte del video a la derecha.
        assertEquals(
            ReservaLateralChat(0.dp, 300.dp),
            escribir(ModoChat.LADO_A_LADO, EsquinaChat.ARRIBA_IZQUIERDA, paddingFinVideo = 300.dp),
        )
        assertEquals(ReservaLateralChat.NINGUNA, escribir(ModoChat.OCULTO, EsquinaChat.ARRIBA_DERECHA))
    }
}
