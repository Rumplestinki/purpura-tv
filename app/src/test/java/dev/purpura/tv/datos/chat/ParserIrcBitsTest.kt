package dev.purpura.tv.datos.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ParserIrcBitsTest {

    private fun buscarBits(palabra: String): Segmento.Bits? {
        val (prefijo, cantidad) = ProveedorBits.separarCheer(palabra) ?: return null
        return when (prefijo.lowercase()) {
            "cheer" -> Segmento.Bits(cantidad, "https://cdn.example/cheer.gif", 0xFF9C3EE8.toInt())
            "uni" -> Segmento.Bits(cantidad, "https://cdn.example/uni.gif", 0xFF1DB2A5.toInt())
            else -> null
        }
    }

    private val buscarEmote: (String) -> Segmento.Emote? = { null }

    private fun segmentos(tags: String, texto: String): List<Segmento> {
        val linea = "@id=m1;display-name=Ana;$tags :ana!ana@ana.tmi.twitch.tv PRIVMSG #canal :$texto"
        val mensaje = ParserIrc.parsear(linea, buscarEmote, ::buscarBits) as MensajeIrc.PrivMsg
        return mensaje.mensaje.segmentos
    }

    @Test
    fun sinEtiquetaBitsNoSeTocaNada() {
        assertEquals(listOf<Segmento>(Segmento.Texto("Cheer200")), segmentos("color=#FF0000", "Cheer200"))
    }

    @Test
    fun conBitsEnCeroNoSeTocaNada() {
        assertEquals(listOf<Segmento>(Segmento.Texto("Cheer200")), segmentos("bits=0", "Cheer200"))
    }

    @Test
    fun conBitsSeCambiaCadaPalabraPrefijoMasNumero() {
        val resultado = segmentos("bits=300", "hola Cheer200 y uni100 gracias")
        assertEquals(
            listOf(
                Segmento.Texto("hola "),
                Segmento.Bits(200, "https://cdn.example/cheer.gif", 0xFF9C3EE8.toInt()),
                Segmento.Texto(" y "),
                Segmento.Bits(100, "https://cdn.example/uni.gif", 0xFF1DB2A5.toInt()),
                Segmento.Texto(" gracias"),
            ),
            resultado,
        )
    }

    @Test
    fun prefijoDesconocidoQuedaComoTextoYMayusculasNoImportan() {
        val resultado = segmentos("bits=100", "Raro100 CHEER100")
        assertEquals(
            listOf(
                Segmento.Texto("Raro100 "),
                Segmento.Bits(100, "https://cdn.example/cheer.gif", 0xFF9C3EE8.toInt()),
            ),
            resultado,
        )
    }

    @Test
    fun lasPosicionesDeLosEmotesDeTwitchNoSeDescuadran() {
        // «Cheer100 Kappa Cheer50 Kappa»: los rangos de Kappa son 9-13 y 23-27
        val resultado = segmentos("bits=150;emotes=25:9-13,23-27", "Cheer100 Kappa Cheer50 Kappa")
        assertEquals(7, resultado.size)
        assertEquals(Segmento.Bits(100, "https://cdn.example/cheer.gif", 0xFF9C3EE8.toInt()), resultado[0])
        assertEquals("Kappa", (resultado[2] as Segmento.Emote).nombre)
        assertEquals(50, (resultado[4] as Segmento.Bits).cantidad)
        assertEquals("Kappa", (resultado[6] as Segmento.Emote).nombre)
    }
}
