package dev.purpura.tv.player.stream

import kotlin.math.roundToInt

object ParserPlaylistMaestra {

    private const val PREFIJO_MEDIA = "#EXT-X-MEDIA:"
    private const val PREFIJO_STREAM_INF = "#EXT-X-STREAM-INF:"
    private val REGEX_ATRIBUTO = Regex("""([A-Z0-9-]+)=("([^"]*)"|[^,]*)""")

    fun parsear(texto: String): List<VarianteStream> {
        if (texto.isBlank()) return emptyList()

        val nombresPorGrupo = mutableMapOf<String, String>()
        val variantes = mutableListOf<VarianteStream>()
        var ultimoNombreMedia: String? = null
        var atributosPendientes: Map<String, String>? = null

        for (lineaCruda in texto.lineSequence()) {
            val linea = lineaCruda.trim()
            if (linea.isEmpty()) continue

            when {
                linea.startsWith(PREFIJO_MEDIA) -> {
                    val atributos = parsearAtributos(linea.removePrefix(PREFIJO_MEDIA))
                    val groupId = atributos["GROUP-ID"]?.takeIf { it.isNotBlank() }
                    val nombre = atributos["NAME"]?.takeIf { it.isNotBlank() }
                    if (groupId != null && nombre != null) {
                        nombresPorGrupo[groupId] = nombre
                    }
                    ultimoNombreMedia = nombre ?: groupId
                }

                linea.startsWith(PREFIJO_STREAM_INF) -> {
                    atributosPendientes = parsearAtributos(linea.removePrefix(PREFIJO_STREAM_INF))
                }

                linea.startsWith("#") -> {
                    // Otras directivas HLS informativas se ignoran.
                }

                atributosPendientes != null -> {
                    variantes += construirVariante(
                        atributos = atributosPendientes,
                        url = linea,
                        nombresPorGrupo = nombresPorGrupo,
                        ultimoNombreMedia = ultimoNombreMedia,
                    )
                    atributosPendientes = null
                    ultimoNombreMedia = null
                }
            }
        }

        return variantes
    }

    private fun construirVariante(
        atributos: Map<String, String>,
        url: String,
        nombresPorGrupo: Map<String, String>,
        ultimoNombreMedia: String?,
    ): VarianteStream {
        val (ancho, alto) = parsearResolucion(atributos["RESOLUTION"])
        val bitrate = atributos["BANDWIDTH"]?.toIntOrNull()
        val fps = atributos["FRAME-RATE"]?.toDoubleOrNull()

        val grupoVideo = atributos["VIDEO"]?.takeIf { it.isNotBlank() }
        val grupoAudio = atributos["AUDIO"]?.takeIf { it.isNotBlank() }

        val nombre = resolverNombre(
            grupoVideo = grupoVideo,
            grupoAudio = grupoAudio,
            nombresPorGrupo = nombresPorGrupo,
            ultimoNombreMedia = ultimoNombreMedia,
            alto = alto,
            fps = fps,
        )

        return VarianteStream(
            nombre = nombre,
            ancho = ancho,
            alto = alto,
            bitrate = bitrate,
            fps = fps,
            url = url,
        )
    }

    private fun resolverNombre(
        grupoVideo: String?,
        grupoAudio: String?,
        nombresPorGrupo: Map<String, String>,
        ultimoNombreMedia: String?,
        alto: Int?,
        fps: Double?,
    ): String {
        val nombreMedia = grupoVideo?.let(nombresPorGrupo::get)
            ?: grupoAudio?.let(nombresPorGrupo::get)
            ?: ultimoNombreMedia

        if (!nombreMedia.isNullOrBlank()) {
            return nombreMedia
        }
        if (grupoVideo != null) {
            return grupoVideo
        }
        if (alto != null) {
            return if (fps != null && fps >= 50.0) {
                "${alto}p${fps.roundToInt()}"
            } else {
                "${alto}p"
            }
        }
        if (grupoAudio != null) {
            return grupoAudio
        }
        return "desconocida"
    }

    private fun parsearResolucion(valor: String?): Pair<Int?, Int?> {
        if (valor.isNullOrBlank()) return null to null
        val partes = valor.split('x', 'X')
        if (partes.size != 2) return null to null
        val ancho = partes[0].toIntOrNull()
        val alto = partes[1].toIntOrNull()
        return if (ancho != null && alto != null) ancho to alto else null to null
    }

    private fun parsearAtributos(seccion: String): Map<String, String> {
        val resultado = LinkedHashMap<String, String>()
        for (coincidencia in REGEX_ATRIBUTO.findAll(seccion)) {
            val clave = coincidencia.groupValues[1]
            val valorEntreComillas = coincidencia.groups[3]?.value
            val valor = valorEntreComillas ?: coincidencia.groupValues[2]
            resultado[clave] = valor.trim()
        }
        return resultado
    }
}
