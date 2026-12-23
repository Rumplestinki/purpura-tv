package dev.purpura.tv.datos.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ParserIrcGifTest {

    private val url = "https://media4.giphy.com/media/KaW6fNYZf6eSk/giphy.gif?cid=095d7a5d&ep=v1_gifs_search&rid=giphy.gif&ct=g"
    private val id = "KaW6fNYZf6eSk"

    private fun linea(gifs: String, texto: String, otrasTags: String = "emotes=") =
        "@$otrasTags;gifs=$gifs;id=m1;display-name=Ana :ana!ana@ana.tmi.twitch.tv PRIVMSG #canal :$texto"

    private fun segmentos(gifs: String, texto: String, otrasTags: String = "emotes="): List<Segmento> =
        (ParserIrc.parsear(linea(gifs, texto, otrasTags)) as MensajeIrc.PrivMsg).mensaje.segmentos

    @Test
    fun etiquetaRealDaElGifConSuDescripcionSinCorchetes() {
        val texto = "[Freezing Cold Weather GIF by SpongeBob SquarePants]"

        assertEquals(
            listOf<Segmento>(Segmento.Gif(id, "Freezing Cold Weather GIF by SpongeBob SquarePants")),
            segmentos("0-51|$id|$url", texto),
        )
    }

    @Test
    fun conservaElTextoDeAntesYDeDespues() {
        assertEquals(
            listOf(Segmento.Texto("mira "), Segmento.Gif(id, "Gato"), Segmento.Texto(" jaja")),
            segmentos("5-10|$id|$url", "mira [Gato] jaja"),
        )
    }

    @Test
    fun elRangoCuentaPuntosDeCodigoConEmojiDelante() {
        assertEquals(
            listOf(Segmento.Texto("😀😀 "), Segmento.Gif(id, "Gato")),
            segmentos("3-8|$id|$url", "😀😀 [Gato]"),
        )
    }

    @Test
    fun convivenEmotesDeTwitchYGif() {
        assertEquals(
            listOf(
                Segmento.Emote("Kappa", ParserIrc.urlEmoteTwitch("25"), OrigenEmote.TWITCH),
                Segmento.Texto(" "),
                Segmento.Gif(id, "Gato"),
            ),
            segmentos("6-11|$id|$url", "Kappa [Gato]", otrasTags = "emotes=25:0-4"),
        )
    }

    @Test
    fun unEmoteDentroDeLaDescripcionNoRompeElGif() {
        assertEquals(
            listOf<Segmento>(Segmento.Gif(id, "Kappa GIF")),
            segmentos("0-10|$id|$url", "[Kappa GIF]", otrasTags = "emotes=25:1-5"),
        )
    }

    @Test
    fun valeEnMensajesDeAccion() {
        assertEquals(
            listOf<Segmento>(Segmento.Gif(id, "Gato")),
            segmentos("0-5|$id|$url", "\u0001ACTION [Gato]\u0001"),
        )
    }

    @Test
    fun conIdInvalidoSeQuedaComoTexto() {
        val invalidos = listOf("", "../otro", "abc/def", "ab cd".replace(" ", "\\s"), "ñandú", "a".repeat(65))
        invalidos.forEach { malo ->
            assertEquals(malo, listOf<Segmento>(Segmento.Texto("[Gato]")), segmentos("0-5|$malo|$url", "[Gato]"))
        }
    }

    @Test
    fun conEtiquetaRotaSeQuedaComoTexto() {
        val rotas = listOf("", "|", "0-5", "0-5|$id", "0|$id|$url", "a-b|$id|$url", "5-0|$id|$url", "-1-5|$id|$url")
        rotas.forEach { rota ->
            assertEquals(rota, listOf<Segmento>(Segmento.Texto("[Gato]")), segmentos(rota, "[Gato]"))
        }
    }

    @Test
    fun conRangoFueraDelTextoSeQuedaComoTexto() {
        assertEquals(listOf<Segmento>(Segmento.Texto("[Gato]")), segmentos("0-6|$id|$url", "[Gato]"))
        assertEquals(listOf<Segmento>(Segmento.Texto("[Gato]")), segmentos("40-90|$id|$url", "[Gato]"))
    }

    @Test
    fun siElRangoNoMarcaUnTextoEntreCorchetesSeQuedaComoTexto() {
        assertEquals(listOf<Segmento>(Segmento.Texto("hola Gato")), segmentos("5-8|$id|$url", "hola Gato"))
        assertEquals(listOf<Segmento>(Segmento.Texto("[]")), segmentos("0-1|$id|$url", "[]"))
    }

    @Test
    fun elHistorialTambienTraeLosGif() {
        val mensajes = HistorialChat.parsearLineas(listOf(linea("0-5|$id|$url", "[Gato]")))

        assertEquals(listOf<Segmento>(Segmento.Gif(id, "Gato")), mensajes.single().segmentos)
    }

    @Test
    fun respuestasYMencionesConservanElGif() {
        val cruda = linea("5-10|$id|$url", "@yo: [Gato]", "emotes=;reply-parent-display-name=Yo;reply-parent-user-login=yo")
        val mensaje = (ParserIrc.parsear(cruda, miLogin = "yo") as MensajeIrc.PrivMsg).mensaje

        assertEquals("Yo", mensaje.respondeA)
        assertEquals(true, mensaje.teMenciona)
        assertEquals(listOf(Segmento.Texto("@yo: "), Segmento.Gif(id, "Gato")), mensaje.segmentos)
    }
}
