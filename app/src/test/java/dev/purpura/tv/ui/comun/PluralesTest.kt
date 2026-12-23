package dev.purpura.tv.ui.comun

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class PluralesTest {

    @Test
    fun `con una sola unidad los contadores salen en singular`() {
        val esperados = mapOf(
            "canal_seguidores" to "%1\$s seguidor",
            "canal_espectadores" to "%1\$s espectador",
            "canal_vistas" to "%1\$s vista",
            "cambio_canal_espectadores" to "%1\$s espectador",
            "tarjeta_directo_descripcion" to "%1\$s, en vivo, %2\$s espectador, %3\$s, %4\$s",
        )
        val singulares = leerSingulares()

        esperados.forEach { (nombre, texto) -> assertEquals(nombre, texto, singulares[nombre]) }
    }

    private fun leerSingulares(): Map<String, String> {
        val lector = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        return File("src/main/res/values").listFiles { archivo -> archivo.name.startsWith("strings") }
            .orEmpty()
            .flatMap { archivo ->
                val items = lector.parse(archivo).getElementsByTagName("item")
                (0 until items.length).map { items.item(it) }
            }
            .filter { it.attributes.getNamedItem("quantity")?.nodeValue == "one" }
            .associate { it.parentNode.attributes.getNamedItem("name").nodeValue to it.textContent }
    }
}
