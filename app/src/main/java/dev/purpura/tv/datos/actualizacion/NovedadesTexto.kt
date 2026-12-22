package dev.purpura.tv.datos.actualizacion

/** Convierte las notas de la release (Markdown) en texto plano legible de pocas líneas. */
object NovedadesTexto {
    const val MAX_LINEAS = 12

    private val imagenOEnlace = Regex("""!?\[([^\]]*)]\([^)]*\)""")
    private val etiquetaHtml = Regex("""<[^>]*>""")
    private val encabezado = Regex("""^\s{0,3}#{1,6}\s*""")
    private val vineta = Regex("""^\s*[-*+]\s+""")
    private val citaOReglaMarcas = Regex("""^\s*>+\s?""")
    private val reglaHorizontal = Regex("""^\s*([-*_])(\s*\1){2,}\s*$""")
    private val enfasis = Regex("""(\*\*|__|\*|~~)""")

    fun limpiar(markdown: String, maxLineas: Int = MAX_LINEAS): String {
        val lineas = ArrayList<String>()
        var dentroDeBloque = false
        for (original in markdown.lineSequence()) {
            if (original.trimStart().startsWith("```")) {
                dentroDeBloque = !dentroDeBloque
                continue
            }
            val linea = if (dentroDeBloque) original.trim() else limpiarLinea(original)
            if (linea.isEmpty()) {
                if (lineas.isNotEmpty() && lineas.last().isNotEmpty()) lineas.add("")
            } else {
                lineas.add(linea)
            }
        }
        while (lineas.isNotEmpty() && lineas.last().isEmpty()) lineas.removeAt(lineas.lastIndex)
        if (lineas.size <= maxLineas) return lineas.joinToString("\n")
        return lineas.take(maxLineas).joinToString("\n").trimEnd() + "…"
    }

    private fun limpiarLinea(original: String): String {
        if (reglaHorizontal.matches(original)) return ""
        var linea = original
        linea = linea.replace(citaOReglaMarcas, "")
        val eraEncabezado = encabezado.containsMatchIn(linea)
        linea = linea.replace(encabezado, "")
        val eraViñeta = !eraEncabezado && vineta.containsMatchIn(linea)
        linea = linea.replace(vineta, "")
        linea = linea.replace(imagenOEnlace, "$1")
        linea = linea.replace(etiquetaHtml, "")
        linea = linea.replace("`", "").replace(enfasis, "")
        linea = linea.trim()
        return if (eraViñeta && linea.isNotEmpty()) "• $linea" else linea
    }
}
