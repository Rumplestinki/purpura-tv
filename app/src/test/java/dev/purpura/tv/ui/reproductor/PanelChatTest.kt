package dev.purpura.tv.ui.reproductor

import dev.purpura.tv.datos.chat.MensajeChat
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
}
