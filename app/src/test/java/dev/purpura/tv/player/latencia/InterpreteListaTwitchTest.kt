package dev.purpura.tv.player.latencia

import dev.purpura.tv.player.latencia.ListasDePrueba.lista
import dev.purpura.tv.player.latencia.ListasDePrueba.url
import dev.purpura.tv.player.latencia.ListasDePrueba.urls
import dev.purpura.tv.player.latencia.ListasDePrueba.valor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InterpreteListaTwitchTest {

    private fun interpretar(texto: String, sostener: Boolean = false) =
        InterpreteListaTwitch.interpretar(texto, sostener)

    private fun retencion(texto: String) =
        valor(texto, "#EXT-X-SERVER-CONTROL:HOLD-BACK=")!!.toDouble()

    @Test
    fun `los adelantados pasan a ser segmentos normales al final`() {
        val resultado = interpretar(lista())!!

        assertEquals((100..115).map(::url), urls(resultado.texto))
        assertEquals(listOf(url(114), url(115)), resultado.urlsAdelantadas)
        assertEquals(16, resultado.texto.lines().count { it == "#EXTINF:2.000,live" })
        assertFalse(resultado.texto.contains("PREFETCH"))
        assertEquals("100", valor(resultado.texto, "#EXT-X-MEDIA-SEQUENCE:"))
    }

    @Test
    fun `el objetivo queda a tres segmentos del ultimo terminado y la recarga baja a tres segundos`() {
        val texto = interpretar(lista())!!.texto

        // 4 s adelantados + 6 s de margen, menos la holgura del arranque.
        assertEquals(9.95, retencion(texto), 0.001)
        assertEquals("3", valor(texto, "#EXT-X-TARGETDURATION:"))
    }

    @Test
    fun `con segmentos largos el margen cubre al menos dos`() {
        val texto = interpretar(lista(segmentos = 7, duracion = 4.167))!!.texto

        assertEquals(4 * 4.167 - 0.05, retencion(texto), 0.001)
        assertEquals("4", valor(texto, "#EXT-X-TARGETDURATION:"))
    }

    @Test
    fun `sin adelantados no se toca nada`() {
        assertNull(interpretar(lista(adelantados = 0)))
    }

    @Test
    fun `con anuncio no se toca nada`() {
        assertNull(interpretar(lista(titulo = { if (it > 110) "Amazon|123" else "live" })))
        assertNull(interpretar(lista(etiquetaExtra = "#EXT-X-DATERANGE:ID=\"b\",CLASS=\"twitch-stitched-ad\"")))
    }

    @Test
    fun `con discontinuidad no se toca nada`() {
        assertNull(interpretar(lista(antesDe = { if (it == 108) "#EXT-X-DISCONTINUITY" else null })))
        assertNull(
            interpretar(lista(antesDe = { if (it == 115) "#EXT-X-TWITCH-PREFETCH-DISCONTINUITY" else null })),
        )
    }

    @Test
    fun `una lista cortada en cualquier punto nunca falla ni inventa segmentos`() {
        val completa = lista()
        for (corte in 0 until completa.length) {
            val resultado = interpretar(completa.take(corte)) ?: continue
            // Solo se acepta si el corte cayó justo tras una línea entera.
            assertTrue(completa.take(corte).endsWith("\n"))
            assertTrue((100..115).map(::url).containsAll(urls(resultado.texto)))
        }
        assertNull(interpretar(completa.take(completa.length / 2)))
    }

    @Test
    fun `una lista rara no se toca aunque ya se estuviera cerca`() {
        val raras = listOf(
            "",
            "no es una lista\n",
            lista(etiquetaExtra = "#EXT-X-ENDLIST"),
            lista(etiquetaExtra = "#EXT-X-SERVER-CONTROL:CAN-BLOCK-RELOAD=YES"),
            lista(duracion = 0.0),
            lista(duracion = 60.0),
            lista(segmentos = 1),
            lista().replace("#EXTINF:2.000", "#EXTINF:abc"),
            lista().replace("#EXT-X-TARGETDURATION:6", "#EXT-X-TARGETDURATION:x"),
            lista().replace("PREFETCH:https", "PREFETCH:ftp"),
            lista() + "#EXTINF:2.000,live\n" + url(116) + "\n",
        )
        raras.forEach { assertNull(it.take(80), interpretar(it, sostener = true)) }
    }

    @Test
    fun `si ya se estaba cerca un anuncio conserva el retraso sin adelantar segmentos`() {
        val anuncio = lista(titulo = { if (it > 110) "Amazon|123" else "live" })
        val resultado = interpretar(anuncio, sostener = true)

        assertNotNull(resultado)
        assertEquals((100..113).map(::url), urls(resultado!!.texto))
        assertTrue(resultado.urlsAdelantadas.isEmpty())
        // La misma distancia al último segmento terminado que con adelantados.
        assertEquals(5.95, retencion(resultado.texto), 0.001)
        assertEquals("3", valor(resultado.texto, "#EXT-X-TARGETDURATION:"))
    }

    @Test
    fun `recargas seguidas mantienen la numeracion sin saltos ni repetidos`() {
        val vistos = sortedMapOf<Int, String>()
        listOf(100, 101, 103).forEach { primero ->
            val texto = interpretar(lista(primero = primero))!!.texto
            val secuencia = valor(texto, "#EXT-X-MEDIA-SEQUENCE:")!!.toInt()
            urls(texto).forEachIndexed { indice, direccion ->
                val anterior = vistos.put(secuencia + indice, direccion)
                assertTrue(anterior == null || anterior == direccion)
            }
        }
        assertEquals((100..118).toList(), vistos.keys.toList())
        assertEquals((100..118).map(::url), vistos.values.toList())
    }
}
