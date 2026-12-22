package dev.purpura.tv.ui.reproductor

import androidx.compose.ui.graphics.Color
import dev.purpura.tv.R
import dev.purpura.tv.datos.chat.AvisoChat
import dev.purpura.tv.datos.chat.ColorAnuncio
import dev.purpura.tv.datos.chat.MensajeChat
import dev.purpura.tv.datos.chat.PlanSuscripcion
import dev.purpura.tv.datos.chat.Segmento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelChatTest {

    private fun msg(id: String, historico: Boolean) = MensajeChat(
        id = id,
        usuario = "u",
        colorUsuario = null,
        insignias = emptyList(),
        segmentos = listOf(Segmento.Texto(id)),
        esAccion = false,
        esHistorico = historico,
    )

    @Test
    fun listaVaciaNoTieneTramosNiSeparador() {
        val tramos = repartirTramosChat(emptyList())
        assertTrue(tramos.directos.isEmpty())
        assertTrue(tramos.anteriores.isEmpty())
        assertFalse(tramos.hayDeAmbosTipos)
    }

    @Test
    fun soloDirectosSinSeparadorYEnOrdenInvertido() {
        val tramos = repartirTramosChat(listOf(msg("1", false), msg("2", false)))
        assertEquals(listOf("2", "1"), tramos.directos.map { it.id })
        assertTrue(tramos.anteriores.isEmpty())
        assertFalse(tramos.hayDeAmbosTipos)
    }

    @Test
    fun soloAnterioresSinSeparador() {
        val tramos = repartirTramosChat(listOf(msg("1", true), msg("2", true)))
        assertTrue(tramos.directos.isEmpty())
        assertEquals(listOf("2", "1"), tramos.anteriores.map { it.id })
        assertFalse(tramos.hayDeAmbosTipos)
    }

    @Test
    fun deAmbosTiposSeparaYMuestraSeparador() {
        val tramos = repartirTramosChat(
            listOf(msg("h1", true), msg("h2", true), msg("d1", false), msg("d2", false)),
        )
        assertEquals(listOf("d2", "d1"), tramos.directos.map { it.id })
        assertEquals(listOf("h2", "h1"), tramos.anteriores.map { it.id })
        assertTrue(tramos.hayDeAmbosTipos)
    }

    @Test
    fun estadoChatPrecalculaTramosEquivalentesARepartir() {
        val mensajes = listOf(msg("h1", true), msg("d1", false), msg("d2", false))
        val conectado = EstadoChat.Conectado(mensajes = mensajes)
        val reconectando = EstadoChat.Reconectando(enMs = 2_000L, mensajes = mensajes)

        assertEquals(repartirTramosChat(mensajes), conectado.tramos)
        assertEquals(repartirTramosChat(mensajes), reconectando.tramos)
    }

    @Test
    fun tamanoEmotePxEscalaConLaLetraYNoBajaDeUno() {
        val (anchoNormal, altoNormal) = calcularTamanoEmotePx(20f)
        val (anchoGrande, altoGrande) = calcularTamanoEmotePx(26f)
        val (anchoMinimo, altoMinimo) = calcularTamanoEmotePx(0f)

        assertEquals(35, anchoNormal)
        assertEquals(32, altoNormal)
        assertTrue(anchoGrande > anchoNormal)
        assertTrue(altoGrande > altoNormal)
        assertEquals(1, anchoMinimo)
        assertEquals(1, altoMinimo)
    }

    @Test
    fun tipoContenidoDistingueMensajesTarjetasYAvisosDiscretos() {
        val normal = msg("1", false)
        val sub = normal.copy(aviso = AvisoChat.Suscripcion(PlanSuscripcion.PRIME, 1, null))
        val anuncio = normal.copy(aviso = AvisoChat.Anuncio(ColorAnuncio.VERDE))
        val sancion = normal.copy(aviso = AvisoChat.Sancion(600L))
        val borrado = normal.copy(aviso = AvisoChat.ChatBorrado)

        assertEquals(TIPO_MENSAJE_CHAT, tipoContenidoMensaje(normal))
        assertEquals(TIPO_AVISO_TARJETA_CHAT, tipoContenidoMensaje(sub))
        assertEquals(TIPO_AVISO_TARJETA_CHAT, tipoContenidoMensaje(anuncio))
        assertEquals(TIPO_AVISO_DISCRETO_CHAT, tipoContenidoMensaje(sancion))
        assertEquals(TIPO_AVISO_DISCRETO_CHAT, tipoContenidoMensaje(borrado))
    }

    @Test
    fun aspectoAvisoMapeaColoresIconosYModoDiscreto() {
        val acento = Color(0xFF9146FF)

        val sub = aspectoAvisoChat(AvisoChat.Suscripcion(PlanSuscripcion.NIVEL_1, 1, null), acento)
        assertEquals(R.drawable.ic_aviso_suscripcion, sub.iconoRes)
        assertEquals(acento, sub.color)
        assertFalse(sub.esDiscreto)

        val regalo = aspectoAvisoChat(AvisoChat.RegaloSuscripcion(PlanSuscripcion.NIVEL_1, 5, null, false), acento)
        assertEquals(R.drawable.ic_aviso_regalo, regalo.iconoRes)
        assertEquals(acento, regalo.color)
        assertFalse(regalo.esDiscreto)

        val racha = aspectoAvisoChat(AvisoChat.Racha(5), acento)
        assertEquals(R.drawable.ic_aviso_racha, racha.iconoRes)
        assertEquals(ColorAvisoRacha, racha.color)
        assertFalse(racha.esDiscreto)

        val raid = aspectoAvisoChat(AvisoChat.Raid(200), acento)
        assertEquals(R.drawable.ic_aviso_raid, raid.iconoRes)
        assertEquals(acento, raid.color)
        assertFalse(raid.esDiscreto)

        assertEquals(acento, aspectoAvisoChat(AvisoChat.Anuncio(ColorAnuncio.PRINCIPAL), acento).color)
        assertEquals(ColorAvisoAnuncioAzul, aspectoAvisoChat(AvisoChat.Anuncio(ColorAnuncio.AZUL), acento).color)
        assertEquals(ColorAvisoAnuncioVerde, aspectoAvisoChat(AvisoChat.Anuncio(ColorAnuncio.VERDE), acento).color)
        assertEquals(ColorAvisoAnuncioNaranja, aspectoAvisoChat(AvisoChat.Anuncio(ColorAnuncio.NARANJA), acento).color)
        assertEquals(ColorAvisoAnuncioMorado, aspectoAvisoChat(AvisoChat.Anuncio(ColorAnuncio.MORADO), acento).color)

        val sancion = aspectoAvisoChat(AvisoChat.Sancion(null), acento)
        assertEquals(R.drawable.ic_aviso_moderacion, sancion.iconoRes)
        assertEquals(ColorAvisoModeracion, sancion.color)
        assertTrue(sancion.esDiscreto)

        val borrado = aspectoAvisoChat(AvisoChat.ChatBorrado, acento)
        assertEquals(R.drawable.ic_aviso_moderacion, borrado.iconoRes)
        assertTrue(borrado.esDiscreto)
    }

    @Test
    fun mezclarFondoAvisoProduceColorOpacoIntermedio() {
        val mezclado = mezclarFondoAviso(FondoLadoALado, ColorAvisoRacha, 0.14f)
        assertEquals(1f, mezclado.alpha, 0.0001f)
        assertTrue(mezclado.red > FondoLadoALado.red)
        assertTrue(mezclado.red < ColorAvisoRacha.red)
    }

    @Test
    fun colorAvisoSobreVideoAclaraElMoradoYEsOpaco() {
        val moradoApp = Color(0xFF9146FF)
        val sobreVideo = colorAvisoSobreVideo(moradoApp)

        assertEquals(1f, sobreVideo.alpha, 0.0001f)
        assertTrue(sobreVideo.red > moradoApp.red)
        assertTrue(sobreVideo.green > moradoApp.green)
        assertTrue(sobreVideo.blue >= moradoApp.blue)
        val lumOriginal = 0.2126f * moradoApp.red + 0.7152f * moradoApp.green + 0.0722f * moradoApp.blue
        val lumSobreVideo = 0.2126f * sobreVideo.red + 0.7152f * sobreVideo.green + 0.0722f * sobreVideo.blue
        assertTrue(lumSobreVideo > lumOriginal)
    }
}
