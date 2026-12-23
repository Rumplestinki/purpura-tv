package dev.purpura.tv.datos.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MencionesTest {

    private fun menciona(texto: String, yo: String? = "rumple", autor: String = "ana", responde: String? = null) =
        Menciones.teMenciona(yo, autor, texto, responde)

    @Test
    fun loginConArroba() = assertTrue(menciona("@rumple mira esto"))

    @Test
    fun loginConSignosPegados() {
        assertTrue(menciona("Rumple, ven"))
        assertTrue(menciona("hola rumple!"))
        assertTrue(menciona("(rumple)"))
        assertTrue(menciona("¿rumple?"))
    }

    @Test
    fun sinDistinguirMayusculas() {
        assertTrue(menciona("RUMPLE"))
        assertTrue(menciona("@RuMpLe"))
        assertTrue(Menciones.teMenciona("RumPle", "ana", "hola rumple", null))
    }

    @Test
    fun dentroDeOtraPalabraNoCuenta() {
        assertFalse(menciona("rumplestinki10", yo = "rumplestinki"))
        assertFalse(menciona("superrumple", yo = "rumple"))
        assertFalse(menciona("rumple_fan", yo = "rumple"))
        assertFalse(menciona("rumple2", yo = "rumple"))
    }

    @Test
    fun encuentraLaPalabraTrasUnaFalsaCoincidencia() =
        assertTrue(menciona("rumplestinki10 y luego @rumplestinki", yo = "rumplestinki"))

    @Test
    fun respuestaATuMensajeAunSinEscribirTuNombre() {
        assertTrue(menciona("jaja sí", responde = "rumple"))
        assertTrue(menciona("jaja sí", responde = "Rumple"))
        assertFalse(menciona("jaja sí", responde = "otro"))
    }

    @Test
    fun tuPropioMensajeNoSeResalta() {
        assertFalse(menciona("@rumple", autor = "rumple"))
        assertFalse(menciona("hola", autor = "rumple", responde = "rumple"))
    }

    @Test
    fun sinSesionNoSeResaltaNada() {
        assertFalse(menciona("@rumple", yo = null))
        assertFalse(menciona("@rumple", yo = ""))
        assertFalse(menciona("hola", yo = "  ", responde = ""))
    }

    private fun parsear(linea: String, yo: String? = "rumple"): MensajeChat {
        val buscar: (String) -> Segmento.Emote? = { p ->
            if (p == "Kappa") Segmento.Emote("Kappa", "https://cdn/k", OrigenEmote.SEVEN_TV) else null
        }
        return (ParserIrc.parsear(linea, buscar, { null }, yo) as MensajeIrc.PrivMsg).mensaje
    }

    @Test
    fun partidoEntreTextoYEmotes() {
        val m = parsear("@id=1;display-name=Ana :ana!ana@ana.tmi.twitch.tv PRIVMSG #c :Kappa @rumple Kappa")
        assertTrue(m.teMenciona)
        assertEquals(3, m.segmentos.size)
    }

    @Test
    fun respuestaPorEtiquetaDelParser() {
        val m = parsear("@id=1;reply-parent-user-login=rumple :ana!ana@ana.tmi.twitch.tv PRIVMSG #c :sí")
        assertTrue(m.teMenciona)
    }

    @Test
    fun mensajePropioYSinSesionEnElParser() {
        val propio = parsear("@id=1 :rumple!rumple@rumple.tmi.twitch.tv PRIVMSG #c :@rumple")
        assertFalse(propio.teMenciona)
        val sin = parsear("@id=1 :ana!ana@ana.tmi.twitch.tv PRIVMSG #c :@rumple", yo = null)
        assertFalse(sin.teMenciona)
    }

    @Test
    fun accionTambienCuenta() {
        val m = parsear("@id=1 :ana!ana@ana.tmi.twitch.tv PRIVMSG #c :\u0001ACTION saluda a rumple\u0001")
        assertTrue(m.teMenciona)
    }

    @Test
    fun botQueTeMencionaConservaLaEtiquetaBot() {
        val m = parsear("@id=1;badges= :nightbot!nightbot@nightbot.tmi.twitch.tv PRIVMSG #c :hola @rumple")
        assertTrue(m.esBot)
        assertTrue(m.teMenciona)
    }

    @Test
    fun historialMarcaMencionesConLaSesionActual() {
        val lineas = listOf(
            "@id=1 :ana!ana@ana.tmi.twitch.tv PRIVMSG #c :hola rumple",
            "@id=2 :ana!ana@ana.tmi.twitch.tv PRIVMSG #c :hola todos",
        )
        val r = HistorialChat.parsearLineas(lineas, miLogin = "rumple")
        assertEquals(listOf(true, false), r.map { it.teMenciona })
        assertTrue(r.all { it.esHistorico })
    }

    @Test
    fun losAvisosNuncaSeResaltan() {
        val linea = "@id=1;msg-id=sub;login=ana;msg-param-sub-plan=1000;msg-param-cumulative-months=1 " +
            ":tmi.twitch.tv USERNOTICE #c :hola rumple"
        val r = HistorialChat.parsearLineas(listOf(linea), miLogin = "rumple")
        assertTrue(r.none { it.teMenciona })
    }
}
