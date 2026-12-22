package dev.purpura.tv.ui.reproductor

import dev.purpura.tv.datos.chat.OrigenEmote
import dev.purpura.tv.datos.chat.Segmento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InsigniasFilaChatTest {

    @Test
    fun tamanoInsigniaPxEsCuadradoYEscalaConLaLetra() {
        assertEquals(23, calcularTamanoInsigniaPx(20f))
        assertEquals(30, calcularTamanoInsigniaPx(26f))
        assertEquals(1, calcularTamanoInsigniaPx(0f))
    }

    @Test
    fun sinUrlsUsaRespaldosBMVSYOmiteLasDemas() {
        val resueltas = resolverInsigniasFila(
            insignias = listOf(
                "broadcaster/1",
                "glhf-pledge/1",
                "moderator/1",
                "vip/1",
                "founder/0",
                "subscriber/12",
                "bits/1000",
            ),
            urlsInsignias = emptyMap(),
        )

        assertEquals(
            listOf(
                InsigniaResuelta.Respaldo(InsigniaChat.BROADCASTER),
                InsigniaResuelta.Respaldo(InsigniaChat.MODERADOR),
                InsigniaResuelta.Respaldo(InsigniaChat.VIP),
                InsigniaResuelta.Respaldo(InsigniaChat.SUSCRIPTOR),
            ),
            resueltas,
        )
    }

    @Test
    fun conUrlsDibujaImagenesYMantieneOrdenConRespaldos() {
        val urls = mapOf(
            "moderator/1" to "https://static-cdn.jtvnw.net/badges/v1/mod/2",
            "bits/1000" to "https://static-cdn.jtvnw.net/badges/v1/bits1000/2",
        )

        val resueltas = resolverInsigniasFila(
            insignias = listOf("moderator/1", "subscriber/12", "bits/1000", "predictions/blue-1"),
            urlsInsignias = urls,
        )

        assertEquals(
            listOf(
                InsigniaResuelta.Imagen(
                    clave = "moderator/1",
                    url = "https://static-cdn.jtvnw.net/badges/v1/mod/2",
                ),
                InsigniaResuelta.Respaldo(InsigniaChat.SUSCRIPTOR),
                InsigniaResuelta.Imagen(
                    clave = "bits/1000",
                    url = "https://static-cdn.jtvnw.net/badges/v1/bits1000/2",
                ),
            ),
            resueltas,
        )
    }

    @Test
    fun alLlegarMapaNuevoReemplazaRespaldoPorImagenYSumaInsigniasNuevas() {
        val insignias = listOf("subscriber/12", "glhf-pledge/1")

        val antes = resolverInsigniasFila(insignias, emptyMap())
        assertEquals(listOf(InsigniaResuelta.Respaldo(InsigniaChat.SUSCRIPTOR)), antes)

        val despues = resolverInsigniasFila(
            insignias,
            mapOf(
                "subscriber/12" to "https://static-cdn.jtvnw.net/badges/v1/sub12/2",
                "glhf-pledge/1" to "https://static-cdn.jtvnw.net/badges/v1/glhf/2",
            ),
        )
        assertEquals(
            listOf(
                InsigniaResuelta.Imagen("subscriber/12", "https://static-cdn.jtvnw.net/badges/v1/sub12/2"),
                InsigniaResuelta.Imagen("glhf-pledge/1", "https://static-cdn.jtvnw.net/badges/v1/glhf/2"),
            ),
            despues,
        )
    }

    @Test
    fun tieneCuerpoVisibleDetectaTextoYEmotes() {
        assertFalse(tieneCuerpoVisible(emptyList()))
        assertFalse(tieneCuerpoVisible(listOf(Segmento.Texto("   "))))
        assertTrue(tieneCuerpoVisible(listOf(Segmento.Texto("hola"))))
        assertTrue(
            tieneCuerpoVisible(
                listOf(Segmento.Emote("Kappa", "https://static-cdn.jtvnw.net/emoticons/v2/25/default/dark/2.0", OrigenEmote.TWITCH)),
            ),
        )
    }
}
