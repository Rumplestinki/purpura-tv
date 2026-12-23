package dev.purpura.tv.ui.reproductor

import androidx.compose.ui.unit.sp
import dev.purpura.tv.datos.chat.AvisoChat
import dev.purpura.tv.datos.chat.MensajeChat
import dev.purpura.tv.datos.chat.Segmento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GifChatTest {

    private val gif = Segmento.Gif("KaW6fNYZf6eSk", "Gato")

    private fun msg(id: String, conGif: Boolean, historico: Boolean = false) = MensajeChat(
        id = id,
        usuario = "u",
        colorUsuario = null,
        insignias = emptyList(),
        segmentos = if (conGif) listOf(Segmento.Texto("a "), gif) else listOf(Segmento.Texto("a")),
        esAccion = false,
        esHistorico = historico,
    )

    @Test
    fun construyeLasUrlLigerasSoloConElId() {
        assertEquals("https://media.giphy.com/media/KaW6fNYZf6eSk/200w_s.gif", urlGifQuieto(gif.id))
        assertEquals("https://media.giphy.com/media/KaW6fNYZf6eSk/200w.webp", urlGifAnimado(gif.id))
    }

    @Test
    fun seAnimanSoloLosDosMasRecientes() {
        val tramos = repartirTramosChat(
            listOf(msg("1", true), msg("2", true), msg("3", false), msg("4", true), msg("5", false)),
        )

        assertEquals(setOf("4", "2"), idsConGifAnimado(tramos))
    }

    @Test
    fun alLlegarOtroGifElMasViejoDejaDeAnimarse() {
        val antes = listOf(msg("1", true), msg("2", true))
        assertEquals(setOf("1", "2"), idsConGifAnimado(repartirTramosChat(antes)))

        assertEquals(setOf("2", "3"), idsConGifAnimado(repartirTramosChat(antes + msg("3", true))))
    }

    @Test
    fun losDirectosVanAntesQueElHistorial() {
        val tramos = repartirTramosChat(
            listOf(msg("h1", true, historico = true), msg("h2", true, historico = true), msg("d1", true)),
        )

        assertEquals(setOf("d1", "h2"), idsConGifAnimado(tramos))
    }

    @Test
    fun sinGifOEnAvisosNoSeAnimaNada() {
        val aviso = msg("1", true).copy(aviso = AvisoChat.Racha(3))

        assertTrue(idsConGifAnimado(TramosChat.VACIO).isEmpty())
        assertTrue(idsConGifAnimado(repartirTramosChat(listOf(aviso, msg("2", false)))).isEmpty())
    }

    @Test
    fun soloSeAnimaConLaPreferenciaYDesdeAndroid9() {
        assertTrue(sePuedeAnimarGif(preferenciaActivada = true, versionSdk = 28))
        assertFalse(sePuedeAnimarGif(preferenciaActivada = true, versionSdk = 27))
        assertFalse(sePuedeAnimarGif(preferenciaActivada = false, versionSdk = 34))
    }

    @Test
    fun elHuecoCreceConLaLetraYEsMasBajoEnElSuperpuesto() {
        assertEquals(88f, calcularAltoGif(16.sp, conSombra = false).value, 0.01f)
        assertEquals(64f, calcularAltoGif(16.sp, conSombra = true).value, 0.01f)
        assertTrue(calcularAltoGif(20.sp, conSombra = false).value > calcularAltoGif(16.sp, conSombra = false).value)
    }

    @Test
    fun encuentraElGifDelMensajeYCuentaComoCuerpoVisible() {
        assertEquals(gif, gifDelMensaje(msg("1", true)))
        assertNull(gifDelMensaje(msg("2", false)))
        assertTrue(tieneCuerpoVisible(listOf(gif)))
    }
}
