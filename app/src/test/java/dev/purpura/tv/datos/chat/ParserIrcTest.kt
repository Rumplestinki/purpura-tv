package dev.purpura.tv.datos.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserIrcTest {

    private fun leerRecurso(ruta: String): String {
        val flujo = requireNotNull(javaClass.classLoader?.getResourceAsStream(ruta)) {
            "No se encontró el fixture: $ruta"
        }
        return flujo.bufferedReader().use { it.readText() }
    }

    @Test
    fun parseaTagsIrcv3ConTodosLosEscapes() {
        val linea = """@display-name=Juan\sP\:rez\\A\rB\nC;literal=\\s;vacio=;solo-clave :juan!juan@juan.tmi.twitch.tv PRIVMSG #canal :hola"""

        val parsed = ParserIrc.parsearLinea(linea)

        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals("Juan P;rez\\A\rB\nC", parsed.tags["display-name"])
        assertEquals("\\s", parsed.tags["literal"])
        assertEquals("", parsed.tags["vacio"])
        assertEquals("", parsed.tags["solo-clave"])
        assertEquals("PRIVMSG", parsed.comando)
        assertEquals(listOf("#canal", "hola"), parsed.parametros)
    }

    @Test
    fun soportaAccionMeConEmoteTwitchRelativoAlTextoInterior() {
        val linea = "@id=act-1;display-name=Ana;color=#FF00AA;badges=vip/1;emotes=25:7-11 :ana!ana@ana.tmi.twitch.tv PRIVMSG #canal :\u0001ACTION saluda Kappa fuerte\u0001"

        val resultado = ParserIrc.parsear(linea)

        assertTrue(resultado is MensajeIrc.PrivMsg)
        val msg = (resultado as MensajeIrc.PrivMsg).mensaje
        assertTrue(msg.esAccion)
        assertEquals("act-1", msg.id)
        assertEquals("Ana", msg.usuario)
        assertEquals(0xFFFF00AA.toInt(), msg.colorUsuario)
        assertEquals(listOf("vip/1"), msg.insignias)
        assertEquals(
            listOf(
                Segmento.Texto("saluda "),
                Segmento.Emote(
                    nombre = "Kappa",
                    url = "https://static-cdn.jtvnw.net/emoticons/v2/25/default/dark/2.0",
                    origen = OrigenEmote.TWITCH,
                ),
                Segmento.Texto(" fuerte"),
            ),
            msg.segmentos,
        )
    }

    @Test
    fun emoteTwitchConEmojisSurrogatePairsAntesUsaCodePointsUnicode() {
        // "😀🔥 Kappa listo"
        // code points: 0='😀', 1='🔥', 2=' ', 3..7="Kappa", 8=' ', 9..13="listo"
        // En UTF-16 "Kappa" empieza en índice 5 (porque cada emoji ocupa 2 chars).
        val linea = "@id=cp-1;display-name=Tester;emotes=25:3-7 :tester!tester@tester.tmi.twitch.tv PRIVMSG #canal :😀🔥 Kappa listo"

        val resultado = ParserIrc.parsear(linea) as MensajeIrc.PrivMsg
        val msg = resultado.mensaje

        assertFalse(msg.esAccion)
        assertEquals(
            listOf(
                Segmento.Texto("😀🔥 "),
                Segmento.Emote(
                    nombre = "Kappa",
                    url = "https://static-cdn.jtvnw.net/emoticons/v2/25/default/dark/2.0",
                    origen = OrigenEmote.TWITCH,
                ),
                Segmento.Texto(" listo"),
            ),
            msg.segmentos,
        )
    }

    @Test
    fun parseaClearMsgYClearChatConYSinUsuario() {
        val clearMsg = ParserIrc.parsear(
            "@login=spammer;room-id=123;target-msg-id=msg-999 :tmi.twitch.tv CLEARMSG #canal :texto",
        )
        assertEquals(
            MensajeIrc.ClearMsg(canal = "canal", idMensaje = "msg-999", usuario = "spammer"),
            clearMsg,
        )

        val clearChatUsuario = ParserIrc.parsear(
            "@ban-duration=600;room-id=123;target-user-id=456 :tmi.twitch.tv CLEARCHAT #canal :baneado",
        )
        assertEquals(
            MensajeIrc.ClearChat(
                canal = "canal",
                usuario = "baneado",
                duracionSegundos = 600L,
                idAviso = "clearchat-canal-baneado-600",
            ),
            clearChatUsuario,
        )

        val clearChatCompleto = ParserIrc.parsear(
            "@room-id=123 :tmi.twitch.tv CLEARCHAT #canal",
        )
        assertEquals(
            MensajeIrc.ClearChat(
                canal = "canal",
                usuario = null,
                duracionSegundos = null,
                idAviso = "clearchat-canal-canal-ban",
            ),
            clearChatCompleto,
        )
    }

    @Test
    fun parseaRoomStateConRoomId() {
        val resultado = ParserIrc.parsear(
            "@emote-only=0;followers-only=-1;room-id=83232866 :tmi.twitch.tv ROOMSTATE #ibai",
        )

        assertEquals(
            MensajeIrc.RoomState(canal = "ibai", roomId = "83232866"),
            resultado,
        )
    }

    @Test
    fun mezclaTextoEmoteTwitchYEmoteTercerosUniendoTextoContiguo() {
        val emote7Tv = Segmento.Emote(
            nombre = "KEKW",
            url = "https://cdn.7tv.app/emote/7tv-kekw/2x.webp",
            origen = OrigenEmote.SEVEN_TV,
        )
        val linea = "@id=mix-1;badges=moderator/1,subscriber/12;color=#9146FF;display-name=;emotes=25:11-15 :usuario_login!usuario_login@usuario_login.tmi.twitch.tv PRIVMSG #ibai :hola mundo Kappa muy bueno KEKW hasta luego"

        val resultado = ParserIrc.parsear(linea, buscarEmote = { palabra ->
            if (palabra == "KEKW") emote7Tv else null
        }) as MensajeIrc.PrivMsg

        val msg = resultado.mensaje
        assertEquals("usuario_login", msg.usuario)
        assertEquals(0xFF9146FF.toInt(), msg.colorUsuario)
        assertEquals(listOf("moderator/1", "subscriber/12"), msg.insignias)
        assertEquals(
            listOf(
                Segmento.Texto("hola mundo "),
                Segmento.Emote(
                    nombre = "Kappa",
                    url = "https://static-cdn.jtvnw.net/emoticons/v2/25/default/dark/2.0",
                    origen = OrigenEmote.TWITCH,
                ),
                Segmento.Texto(" muy bueno "),
                emote7Tv,
                Segmento.Texto(" hasta luego"),
            ),
            msg.segmentos,
        )
    }

    @Test
    fun validaColorInvalidoYComandosPingReconnectNotice() {
        assertNull(ParserIrc.parsearColor(null))
        assertNull(ParserIrc.parsearColor(""))
        assertNull(ParserIrc.parsearColor("#12345"))
        assertNull(ParserIrc.parsearColor("#ZZZZZZ"))
        assertNull(ParserIrc.parsearColor("#-12345"))
        assertEquals(0xFF1A2B3C.toInt(), ParserIrc.parsearColor("#1a2B3c"))

        assertEquals(MensajeIrc.Ping("tmi.twitch.tv"), ParserIrc.parsear("PING :tmi.twitch.tv"))
        assertEquals(MensajeIrc.Reconnect, ParserIrc.parsear(":tmi.twitch.tv RECONNECT"))
        assertEquals(
            MensajeIrc.Notice(canal = "ibai", idMensaje = "slow_on", texto = "Modo lento activado"),
            ParserIrc.parsear("@msg-id=slow_on :tmi.twitch.tv NOTICE #ibai :Modo lento activado"),
        )
    }

    @Test
    fun parseaFixtureLineasIrcCompleto() {
        val lineas = leerRecurso("chat/lineas_irc.txt")
            .lines()
            .filter { it.isNotBlank() }

        val resultados = lineas.mapNotNull { ParserIrc.parsear(it) }

        assertEquals(6, resultados.size)
        assertTrue(resultados[0] is MensajeIrc.PrivMsg)
        assertEquals(MensajeIrc.RoomState("ibai", "83232866"), resultados[1])
        assertEquals(MensajeIrc.ClearMsg("ibai", "msg-borrar-77", "troll123"), resultados[2])
        assertEquals(
            MensajeIrc.ClearChat(
                canal = "ibai",
                usuario = "troll123",
                duracionSegundos = 600L,
                idAviso = "clearchat-ibai-troll123-600",
            ),
            resultados[3],
        )
        assertEquals(MensajeIrc.Reconnect, resultados[4])
        assertEquals(MensajeIrc.Ping("tmi.twitch.tv"), resultados[5])
    }

    @Test
    fun detectaBotPorInsigniaBotBadgeYPorListaDeConocidos() {
        val porInsignia = ParserIrc.parsear(
            "@id=b1;badges=bot-badge/1;display-name=MiBot :mibotcustom!mibotcustom@mibotcustom.tmi.twitch.tv PRIVMSG #canal :hola",
        ) as MensajeIrc.PrivMsg
        assertTrue(porInsignia.mensaje.esBot)
        assertEquals("mibotcustom", porInsignia.mensaje.login)

        val conocidos = listOf(
            "nightbot",
            "streamelements",
            "streamlabs",
            "moobot",
            "fossabot",
            "wizebot",
            "botrixoficial",
            "sery_bot",
            "soundalerts",
            "tangiabot",
            "pokemoncommunitygame",
            "restreambot",
            "own3d",
            "kofistreambot",
        )
        for (bot in conocidos) {
            val linea = "@id=bot-$bot;badges=moderator/1;display-name=${bot.uppercase()} :$bot!$bot@$bot.tmi.twitch.tv PRIVMSG #canal :comando"
            val msg = (ParserIrc.parsear(linea) as MensajeIrc.PrivMsg).mensaje
            assertTrue("Debe marcar como bot a $bot", msg.esBot)
            assertEquals(bot, msg.login)
        }

        val humano = ParserIrc.parsear(
            "@id=h1;badges=moderator/1;display-name=Ana :ana!ana@ana.tmi.twitch.tv PRIVMSG #canal :hola",
        ) as MensajeIrc.PrivMsg
        assertFalse(humano.mensaje.esBot)
        assertEquals("ana", humano.mensaje.login)
    }

    @Test
    fun extraeRespondeASinQuitarTextoYManejaTagsIncompletos() {
        val respuesta = ParserIrc.parsear(
            "@id=r1;badges=;display-name=Carlos;reply-parent-display-name=Ana\\sMaria;reply-parent-msg-id=m0 :carlos!carlos@carlos.tmi.twitch.tv PRIVMSG #canal :@AnaMaria totalmente cierto",
        ) as MensajeIrc.PrivMsg
        assertEquals("Ana Maria", respuesta.mensaje.respondeA)
        assertEquals(listOf(Segmento.Texto("@AnaMaria totalmente cierto")), respuesta.mensaje.segmentos)

        val sinTags = ParserIrc.parsear(
            ":alguien!alguien@alguien.tmi.twitch.tv PRIVMSG #canal :hola sin tags",
        ) as MensajeIrc.PrivMsg
        assertEquals("alguien", sinTags.mensaje.usuario)
        assertEquals("alguien", sinTags.mensaje.login)
        assertFalse(sinTags.mensaje.esBot)
        assertNull(sinTags.mensaje.respondeA)
        assertNull(sinTags.mensaje.aviso)

        val tagsVacios = ParserIrc.parsear(
            "@reply-parent-display-name=;badges=;display-name= PRIVMSG #canal :sin prefijo",
        ) as MensajeIrc.PrivMsg
        assertEquals("", tagsVacios.mensaje.login)
        assertEquals("", tagsVacios.mensaje.usuario)
        assertFalse(tagsVacios.mensaje.esBot)
        assertNull(tagsVacios.mensaje.respondeA)
    }

    @Test
    fun leeLaHoraDeTwitchEnMensajesAvisosYSanciones() {
        val mensaje = ParserIrc.parsear(
            "@id=m1;tmi-sent-ts=1700000000001 :ana!ana@ana.tmi.twitch.tv PRIVMSG #canal :hola",
        ) as MensajeIrc.PrivMsg
        val aviso = ParserIrc.parsear(
            "@id=a1;login=ana;msg-id=announcement;tmi-sent-ts=1700000000002 :tmi.twitch.tv USERNOTICE #canal :hola",
        ) as MensajeIrc.UserNotice
        val sancion = ParserIrc.parsear(
            "@tmi-sent-ts=1700000000003 :tmi.twitch.tv CLEARCHAT #canal :troll",
        ) as MensajeIrc.ClearChat
        val sinHora = ParserIrc.parsear(
            "@id=m2;tmi-sent-ts=raro :ana!ana@ana.tmi.twitch.tv PRIVMSG #canal :hola",
        ) as MensajeIrc.PrivMsg

        assertEquals(1_700_000_000_001L, mensaje.mensaje.enviadoEnMs)
        assertEquals(1_700_000_000_002L, aviso.mensaje.enviadoEnMs)
        assertEquals(1_700_000_000_003L, sancion.aMensajeAviso().enviadoEnMs)
        assertEquals(null, sinHora.mensaje.enviadoEnMs)
    }
}
