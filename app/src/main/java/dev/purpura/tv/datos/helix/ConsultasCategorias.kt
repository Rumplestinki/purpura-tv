package dev.purpura.tv.datos.helix

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.temporal.ChronoUnit

private const val ANCHO_CARATULA = "285"
private const val ALTO_CARATULA = "380"
private const val RESPUESTA_INVALIDA = "Respuesta inválida de Helix"

/** Clip con el idioma de su canal, que es `null` si Twitch no lo dice. */
data class ClipConIdioma(
    val clip: ClipDeCanal,
    val idioma: String?,
)

/** Categorías por id, de 1 a 100. Las que Twitch no conoce no salen. */
suspend fun ClienteHelix.categoriasPorId(
    accessToken: String,
    ids: List<String>,
): ResultadoHelix<List<Categoria>> = categoriasPorIdONombre(accessToken, ids = ids)

/** Categorías por su nombre exacto en inglés, de 1 a 100. Las que Twitch no conoce no salen. */
suspend fun ClienteHelix.categoriasPorNombre(
    accessToken: String,
    nombres: List<String>,
): ResultadoHelix<List<Categoria>> = categoriasPorIdONombre(accessToken, nombres = nombres)

/** Twitch acepta ids y nombres en la misma petición, hasta 100 entre los dos. */
suspend fun ClienteHelix.categoriasPorIdONombre(
    accessToken: String,
    ids: List<String> = emptyList(),
    nombres: List<String> = emptyList(),
): ResultadoHelix<List<Categoria>> {
    validarCredenciales(accessToken)?.let { return it }
    val idsUnicos = ids.distinct()
    val nombresUnicos = nombres.map(String::trim).distinct()
    val total = idsUnicos.size + nombresUnicos.size
    if (total !in 1..MAXIMO_HELIX || !idsUnicos.all(::esIdHelix) || "" in nombresUnicos) {
        return ResultadoHelix.Error("Categorías no válidas")
    }

    val url = construirUrl("games")
        .apply {
            idsUnicos.forEach { addQueryParameter("id", it) }
            nombresUnicos.forEach { addQueryParameter("name", it) }
        }
        .build()

    return consultarHelix(url, accessToken, { cuerpo ->
        try {
            val dto = json.decodeFromString<RespuestaCategoriasHelixDto>(cuerpo)
            ResultadoHelix.Ok(dto.data.mapNotNull { it.aCategoriaConCaratula() })
        } catch (_: IllegalArgumentException) {
            ResultadoHelix.Error(RESPUESTA_INVALIDA)
        }
    })
}

/** Como `clipsDeCategoria`, pero con el idioma de cada clip y sin más páginas. */
suspend fun ClienteHelix.clipsConIdioma(
    accessToken: String,
    idCategoria: String,
    desde: Instant,
    hasta: Instant,
    limite: Int = MAXIMO_HELIX,
): ResultadoHelix<List<ClipConIdioma>> {
    validarCredenciales(accessToken)?.let { return it }
    if (!esIdHelix(idCategoria)) return ResultadoHelix.Error("ID de categoría no válido")
    if (desde >= hasta) return ResultadoHelix.Error("Fechas no válidas")

    val url = construirUrl("clips")
        .addQueryParameter("game_id", idCategoria)
        .addQueryParameter("started_at", desde.truncatedTo(ChronoUnit.SECONDS).toString())
        .addQueryParameter("ended_at", hasta.truncatedTo(ChronoUnit.SECONDS).toString())
        .addQueryParameter("first", limite.coerceIn(1, MAXIMO_HELIX).toString())
        .build()

    return consultarHelix(url, accessToken, { cuerpo ->
        try {
            val clips = json.decodeFromString<RespuestaClipsHelixDto>(cuerpo).data
            val idiomas = json.decodeFromString<RespuestaIdiomasClipsHelixDto>(cuerpo).data
            ResultadoHelix.Ok(
                clips.zip(idiomas).mapNotNull { (clip, idioma) -> clip.aClipConIdioma(this, idioma.language) },
            )
        } catch (_: IllegalArgumentException) {
            ResultadoHelix.Error(RESPUESTA_INVALIDA)
        }
    })
}

@Serializable
private data class RespuestaIdiomasClipsHelixDto(
    @SerialName("data") val data: List<IdiomaClipHelixDto> = emptyList(),
)

@Serializable
private data class IdiomaClipHelixDto(
    @SerialName("language") val language: String? = null,
)

private fun ClipHelixDto.aClipConIdioma(cliente: ClienteHelix, idioma: String?): ClipConIdioma? {
    val clip = with(cliente) { aClip() } ?: return null
    val idCanal = broadcasterId?.trim().orEmpty()
    if (idCanal.isEmpty()) return null
    return ClipConIdioma(
        clip = ClipDeCanal(clip = clip, idCanal = idCanal, nombreCanal = broadcasterName?.trim().orEmpty()),
        idioma = idioma?.trim()?.takeIf { it.isNotEmpty() },
    )
}

private fun CategoriaHelixDto.aCategoriaConCaratula(): Categoria? {
    val idLimpio = id?.trim().orEmpty()
    val nombreLimpio = name?.trim().orEmpty()
    if (idLimpio.isEmpty() || nombreLimpio.isEmpty()) return null
    return Categoria(
        id = idLimpio,
        nombre = nombreLimpio,
        caratulaUrl = boxArtUrl
            ?.takeIf { it.isNotBlank() }
            ?.replace("{width}", ANCHO_CARATULA)
            ?.replace("{height}", ALTO_CARATULA),
    )
}
