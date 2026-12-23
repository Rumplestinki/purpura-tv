package dev.purpura.tv.ui.reproductor

import androidx.compose.ui.unit.dp
import dev.purpura.tv.R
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

    @Test
    fun anchoReservadoEnSuperpuestoSumaElMargenDerechoDelPanel() {
        assertEquals(
            348.dp,
            calcularAnchoReservadoControles(
                mostrarChat = true,
                tieneChat = true,
                modoChat = ModoChat.SUPERPUESTO,
                anchoPanelChat = 300.dp,
                margenDerechoSuperpuesto = 48.dp,
            ),
        )
        // En lado a lado el panel llega al borde: el margen no cuenta.
        assertEquals(
            300.dp,
            calcularAnchoReservadoControles(
                mostrarChat = true,
                tieneChat = true,
                modoChat = ModoChat.LADO_A_LADO,
                anchoPanelChat = 300.dp,
                margenDerechoSuperpuesto = 48.dp,
            ),
        )
        assertEquals(
            0.dp,
            calcularAnchoReservadoControles(
                mostrarChat = true,
                tieneChat = true,
                modoChat = ModoChat.OCULTO,
                anchoPanelChat = 300.dp,
                margenDerechoSuperpuesto = 48.dp,
            ),
        )
        assertEquals(
            0.dp,
            calcularAnchoReservadoControles(
                mostrarChat = true,
                tieneChat = false,
                modoChat = ModoChat.SUPERPUESTO,
                anchoPanelChat = 300.dp,
                margenDerechoSuperpuesto = 48.dp,
            ),
        )
    }

    @Test
    fun degradadoCubreTodoElAnchoEnSuperpuesto() {
        assertEquals(
            1920.dp,
            calcularAnchoScrimControles(
                anchoPantalla = 1920.dp,
                anchoReservadoFin = 348.dp,
                scrimAnchoCompleto = true,
            ),
        )
    }

    @Test
    fun degradadoTerminaDondeEmpiezaElPanelEnLadoALadoOcultoYSinChat() {
        // Lado a lado: termina en el borde del panel.
        assertEquals(
            1620.dp,
            calcularAnchoScrimControles(
                anchoPantalla = 1920.dp,
                anchoReservadoFin = 300.dp,
                scrimAnchoCompleto = false,
            ),
        )
        // Oculto o sin chat: no hay reserva, ocupa todo el ancho.
        assertEquals(
            1920.dp,
            calcularAnchoScrimControles(
                anchoPantalla = 1920.dp,
                anchoReservadoFin = 0.dp,
                scrimAnchoCompleto = false,
            ),
        )
        // Reserva negativa o mayor que la pantalla no produce anchos inválidos.
        assertEquals(
            1920.dp,
            calcularAnchoScrimControles(
                anchoPantalla = 1920.dp,
                anchoReservadoFin = (-5).dp,
                scrimAnchoCompleto = false,
            ),
        )
        assertEquals(
            0.dp,
            calcularAnchoScrimControles(
                anchoPantalla = 100.dp,
                anchoReservadoFin = 300.dp,
                scrimAnchoCompleto = false,
            ),
        )
    }

    @Test
    fun ordenBotonesEnDirectoYSinVelocidadNiBotonesSueltosDeChat() {
        assertEquals(
            listOf(
                BotonControlId.PAUSA,
                BotonControlId.SILENCIAR,
                BotonControlId.CALIDAD,
                BotonControlId.CHAT,
                BotonControlId.ESCRIBIR,
            ),
            construirBotonesControl(
                tieneOpcionesCalidad = true,
                permiteControlTiempo = false,
                mostrarChat = true,
                mostrarEscribir = true,
            ),
        )

        assertEquals(
            listOf(
                BotonControlId.PAUSA,
                BotonControlId.SILENCIAR,
                BotonControlId.CALIDAD,
                BotonControlId.CHAT,
            ),
            construirBotonesControl(
                tieneOpcionesCalidad = true,
                permiteControlTiempo = false,
                mostrarChat = true,
                mostrarEscribir = false,
            ),
        )
    }

    @Test
    fun ordenBotonesEnVodIncluyeVelocidadSinChat() {
        assertEquals(
            listOf(
                BotonControlId.PAUSA,
                BotonControlId.SILENCIAR,
                BotonControlId.CALIDAD,
                BotonControlId.VELOCIDAD,
            ),
            construirBotonesControl(
                tieneOpcionesCalidad = true,
                permiteControlTiempo = true,
                mostrarChat = false,
                mostrarEscribir = false,
            ),
        )
    }

    @Test
    fun ordenCompletoDeBotonesRespetaEspecificacion() {
        assertEquals(
            listOf(
                BotonControlId.PAUSA,
                BotonControlId.SILENCIAR,
                BotonControlId.CALIDAD,
                BotonControlId.VELOCIDAD,
                BotonControlId.CHAT,
                BotonControlId.ESCRIBIR,
            ),
            construirBotonesControl(
                tieneOpcionesCalidad = true,
                permiteControlTiempo = true,
                mostrarChat = true,
                mostrarEscribir = true,
            ),
        )
    }

    @Test
    fun enModoCompactoSoloPausaYSilenciarSonSoloIcono() {
        assertTrue(mostrarSoloIcono(BotonControlId.PAUSA, filaCompacta = true))
        assertTrue(mostrarSoloIcono(BotonControlId.SILENCIAR, filaCompacta = true))
        assertFalse(mostrarSoloIcono(BotonControlId.CALIDAD, filaCompacta = true))
        assertFalse(mostrarSoloIcono(BotonControlId.VELOCIDAD, filaCompacta = true))
        assertFalse(mostrarSoloIcono(BotonControlId.CHAT, filaCompacta = true))
        assertFalse(mostrarSoloIcono(BotonControlId.ESCRIBIR, filaCompacta = true))

        BotonControlId.entries.forEach { id ->
            assertFalse(mostrarSoloIcono(id, filaCompacta = false))
        }
    }

    @Test
    fun focoInicialEnDirectoEsPausaYEnVodEsBarraProgreso() {
        assertEquals(
            DestinoFocoControles.BOTON_PAUSA,
            decidirDestinoFocoControles(
                listaAbierta = ListaControlesAbierta.NINGUNA,
                listaAnterior = ListaControlesAbierta.NINGUNA,
                permiteControlTiempo = false,
                tieneOpcionesCalidad = true,
                mostrarChat = true,
            ),
        )

        assertEquals(
            DestinoFocoControles.BARRA_PROGRESO,
            decidirDestinoFocoControles(
                listaAbierta = ListaControlesAbierta.NINGUNA,
                listaAnterior = ListaControlesAbierta.NINGUNA,
                permiteControlTiempo = true,
                tieneOpcionesCalidad = true,
                mostrarChat = false,
            ),
        )
    }

    @Test
    fun focoAlAbrirYCerrarListasVuelveAlBotonQueLasAbrio() {
        assertEquals(
            DestinoFocoControles.LISTA_CALIDAD,
            decidirDestinoFocoControles(
                listaAbierta = ListaControlesAbierta.CALIDAD,
                listaAnterior = ListaControlesAbierta.NINGUNA,
                permiteControlTiempo = false,
                tieneOpcionesCalidad = true,
                mostrarChat = true,
            ),
        )
        assertEquals(
            DestinoFocoControles.BOTON_CALIDAD,
            decidirDestinoFocoControles(
                listaAbierta = ListaControlesAbierta.NINGUNA,
                listaAnterior = ListaControlesAbierta.CALIDAD,
                permiteControlTiempo = true,
                tieneOpcionesCalidad = true,
                mostrarChat = false,
            ),
        )
        assertEquals(
            DestinoFocoControles.LISTA_CHAT,
            decidirDestinoFocoControles(
                listaAbierta = ListaControlesAbierta.CHAT,
                listaAnterior = ListaControlesAbierta.NINGUNA,
                permiteControlTiempo = false,
                tieneOpcionesCalidad = true,
                mostrarChat = true,
            ),
        )
        assertEquals(
            DestinoFocoControles.BOTON_CHAT,
            decidirDestinoFocoControles(
                listaAbierta = ListaControlesAbierta.NINGUNA,
                listaAnterior = ListaControlesAbierta.CHAT,
                permiteControlTiempo = false,
                tieneOpcionesCalidad = true,
                mostrarChat = true,
            ),
        )
    }

    @Test
    fun etiquetasEIconosDePausaYSilenciarReflejanElEstado() {
        assertEquals(R.string.reproductor_boton_pausa, etiquetaResBotonPausa(reproduciendo = true))
        assertEquals(R.string.reproductor_boton_reanudar, etiquetaResBotonPausa(reproduciendo = false))
        assertEquals(R.drawable.ic_control_pausa, iconoResBotonPausa(reproduciendo = true))
        assertEquals(R.drawable.ic_control_reanudar, iconoResBotonPausa(reproduciendo = false))

        assertEquals(R.string.reproductor_boton_silenciar, etiquetaResBotonSilenciar(silenciado = false))
        assertEquals(R.string.reproductor_boton_activar_sonido, etiquetaResBotonSilenciar(silenciado = true))
        assertEquals(R.drawable.ic_control_volumen, iconoResBotonSilenciar(silenciado = false))
        assertEquals(R.drawable.ic_control_silenciado, iconoResBotonSilenciar(silenciado = true))
    }

    @Test
    fun listaAjustesChatOcultoMuestraSoloModoYVisibleMuestraModoAnchoLetra() {
        assertEquals(
            listOf(AjusteChat.MODO),
            construirAjustesChat(ModoChat.OCULTO),
        )
        assertEquals(
            listOf(AjusteChat.MODO, AjusteChat.ANCHO, AjusteChat.LETRA),
            construirAjustesChat(ModoChat.LADO_A_LADO),
        )
        assertEquals(
            listOf(AjusteChat.MODO, AjusteChat.POSICION, AjusteChat.ANCHO, AjusteChat.LETRA),
            construirAjustesChat(ModoChat.SUPERPUESTO),
        )
    }

    @Test
    fun bloqueInfoDirectoSoloSeMuestraEnDirectosSinListasAbiertas() {
        assertTrue(debeMostrarBloqueInfoDirecto(tieneInfoDirecto = true, listaAbierta = ListaControlesAbierta.NINGUNA))
        assertFalse(debeMostrarBloqueInfoDirecto(tieneInfoDirecto = true, listaAbierta = ListaControlesAbierta.CALIDAD))
        assertFalse(debeMostrarBloqueInfoDirecto(tieneInfoDirecto = true, listaAbierta = ListaControlesAbierta.CHAT))
        assertFalse(debeMostrarBloqueInfoDirecto(tieneInfoDirecto = false, listaAbierta = ListaControlesAbierta.NINGUNA))
    }

    @Test
    fun nombreSuperiorDesapareceEnDirectosYSeMantieneEnVideosYClips() {
        assertFalse(debeMostrarNombreSuperior(tieneInfoDirecto = true))
        assertTrue(debeMostrarNombreSuperior(tieneInfoDirecto = false))
    }

    @Test
    fun scrimInferiorCreceConBloqueInfoDirectoYRespetaTopeDePantalla() {
        val base1080 = 172.8.dp
        val conInfo1080 = calcularAltoScrimInferiorControles(
            altoScrimBase = base1080,
            altoPantalla = 540.dp,
            permiteControlTiempo = false,
            mostrarBloqueInfoDirecto = true,
        )
        assertTrue(conInfo1080 > base1080)
        assertTrue(conInfo1080 <= 540.dp * 0.56f)

        val conInfo720 = calcularAltoScrimInferiorControles(
            altoScrimBase = 120.dp,
            altoPantalla = 360.dp,
            permiteControlTiempo = false,
            mostrarBloqueInfoDirecto = true,
        )
        assertTrue(conInfo720 > 120.dp)
        assertTrue(conInfo720 <= 360.dp * 0.56f)

        assertEquals(
            120.dp,
            calcularAltoScrimInferiorControles(
                altoScrimBase = 120.dp,
                altoPantalla = 360.dp,
                permiteControlTiempo = false,
                mostrarBloqueInfoDirecto = false,
            ),
        )
        assertEquals(
            192.dp,
            calcularAltoScrimInferiorControles(
                altoScrimBase = 120.dp,
                altoPantalla = 360.dp,
                permiteControlTiempo = true,
                mostrarBloqueInfoDirecto = false,
            ),
        )
    }
}
