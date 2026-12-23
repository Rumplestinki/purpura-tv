package dev.purpura.tv.player

import dev.purpura.tv.player.stream.OrigenStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class IntentReproductorTest {

    private fun leer(vararg extras: Pair<String, String>) = leerPedido(mapOf(*extras)::get)

    @Test
    fun `sin extras es un directo sin canal`() {
        assertEquals(PedidoReproductor(OrigenStream.Directo(""), "", "", null), leer())
    }

    @Test
    fun `sin tipo o con un tipo desconocido se lee como directo`() {
        assertEquals(OrigenStream.Directo("midudev"), leer("login" to " midudev ").origen)
        assertEquals(OrigenStream.Directo("midudev"), leer("tipo" to "otro", "login" to "midudev").origen)
    }

    @Test
    fun `vod y clip leen el id y no el login`() {
        assertEquals(OrigenStream.Vod("12"), leer("tipo" to " vod ", "id" to " 12 ", "login" to "x").origen)
        assertEquals(OrigenStream.Clip("abc"), leer("tipo" to "clip", "id" to "abc", "login" to "x").origen)
        assertEquals(OrigenStream.Vod(""), leer("tipo" to "vod", "login" to "x").origen)
    }

    @Test
    fun `los textos llegan sin espacios y una miniatura en blanco es null`() {
        val pedido = leer("titulo" to " Mi video ", "canal" to " canal ", "miniatura_url" to "  ")
        assertEquals("Mi video", pedido.titulo)
        assertEquals("canal", pedido.canal)
        assertNull(pedido.miniaturaUrl)
        assertEquals("https://a/b.jpg", leer("miniatura_url" to " https://a/b.jpg ").miniaturaUrl)
    }

    @Test
    fun `lo que se envia es lo que se vuelve a leer`() {
        listOf(OrigenStream.Directo("canal"), OrigenStream.Vod("1"), OrigenStream.Clip("c")).forEach { origen ->
            val extras = extrasDePedido(origen, "Título", "canal", " https://a/b.jpg ")
            assertEquals(
                PedidoReproductor(origen, "Título", "canal", "https://a/b.jpg"),
                leerPedido(extras::get),
            )
        }
    }

    @Test
    fun `los textos vacios no se envian`() {
        val extras = extrasDePedido(OrigenStream.Directo("canal"), titulo = " ", canal = "", miniaturaUrl = null)
        assertEquals(mapOf("tipo" to "directo", "login" to "canal"), extras)
        assertFalse(extras.containsKey("id"))
    }
}
