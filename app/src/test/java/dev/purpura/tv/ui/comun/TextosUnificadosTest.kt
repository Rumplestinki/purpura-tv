package dev.purpura.tv.ui.comun

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Una palabra por concepto en los textos de la app: no deben volver las descartadas. */
class TextosUnificadosTest {

    private val palabrasDescartadas = listOf(
        "vídeo" to "video",
        "en directo" to "en vivo",
        "dispositivo" to "aparato",
        "añadir" to "agregar",
        "vetado" to "ban / no acepta",
        "decodificar" to "no pudo reproducir",
    )

    private fun archivosDeTextos(): List<File> {
        val carpeta = File("src/main/res/values")
        val archivos = carpeta.listFiles { f -> f.name.startsWith("strings") && f.extension == "xml" }
            .orEmpty()
            .toList()
        assertTrue("No se encontró ${carpeta.absolutePath}", archivos.isNotEmpty())
        return archivos
    }

    @Test
    fun ningunTextoUsaUnaPalabraDescartada() {
        val encontradas = archivosDeTextos().flatMap { archivo ->
            // Sin depender de saltos de línea (LF o CRLF).
            archivo.readText().lineSequence().flatMapIndexed { i, lineaXml ->
                // Los nombres de recurso no cambian: solo se mira el texto.
                // «EN DIRECTO» en mayúsculas es la insignia de la tarjeta, como en Twitch.
                if (lineaXml.contains("""name="insignia_en_vivo"""")) return@flatMapIndexed emptyList<String>()
                val linea = lineaXml.replace(Regex("""name="[^"]*""""), "")
                palabrasDescartadas
                    .filter { (palabra, _) -> linea.contains(palabra, ignoreCase = true) }
                    .map { (palabra, usar) -> "${archivo.name}:${i + 1} «$palabra» → $usar" }
            }
        }
        assertTrue("Palabras descartadas:\n${encontradas.joinToString("\n")}", encontradas.isEmpty())
    }
}
