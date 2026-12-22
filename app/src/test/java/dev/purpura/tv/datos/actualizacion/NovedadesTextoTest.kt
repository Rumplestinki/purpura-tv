package dev.purpura.tv.datos.actualizacion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovedadesTextoTest {

    @Test
    fun quitaMarcasDeMarkdown() {
        val md = "## Novedades\r\n* Se puede **actualizar** desde la `app`\r\n- Ver [la web](https://example.com/x)\r\n\r\n> *nota*"
        val texto = NovedadesTexto.limpiar(md)

        assertEquals(
            "Novedades\n• Se puede actualizar desde la app\n• Ver la web\n\nnota",
            texto,
        )
        listOf("#", "*", "](", "`", "https://").forEach { assertFalse("«$it» sigue en «$texto»", it in texto) }
    }

    @Test
    fun imagenesDejanSoloElTexto() {
        assertEquals("captura", NovedadesTexto.limpiar("![captura](https://x/y.png)"))
    }

    @Test
    fun bloquesDeCodigoConservanElContenidoSinLasValas() {
        assertEquals("Uso:\nadb install -r x.apk", NovedadesTexto.limpiar("Uso:\n```\nadb install -r x.apk\n```"))
    }

    @Test
    fun colapsaLineasEnBlancoYRecortaLosExtremos() {
        assertEquals("a\n\nb", NovedadesTexto.limpiar("\n\n\na\n\n\n\nb\n\n"))
        assertEquals("", NovedadesTexto.limpiar("   \n\n"))
        assertEquals("", NovedadesTexto.limpiar(""))
    }

    @Test
    fun maximoDoceLineasConPuntosSuspensivos() {
        val md = (1..30).joinToString("\n") { "* línea $it" }
        val lineas = NovedadesTexto.limpiar(md).lines()

        assertEquals(12, lineas.size)
        assertEquals("• línea 1", lineas.first())
        assertTrue(lineas.last().endsWith("línea 12…"))
    }

    @Test
    fun docelineasExactasNoSeCortan() {
        val md = (1..12).joinToString("\n") { "l$it" }
        assertEquals(md, NovedadesTexto.limpiar(md))
    }
}
