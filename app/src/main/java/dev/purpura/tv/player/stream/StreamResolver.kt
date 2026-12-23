package dev.purpura.tv.player.stream

sealed interface OrigenStream {
    data class Directo(val login: String) : OrigenStream
    data class Vod(val id: String) : OrigenStream
    data class Clip(val id: String) : OrigenStream
}

enum class FormatoStream {
    HLS,
    MP4,
}

interface StreamResolver {
    suspend fun resolver(origen: OrigenStream): ResultadoStream

    suspend fun resolverDirecto(login: String): ResultadoStream =
        resolver(OrigenStream.Directo(login))
}

sealed interface ResultadoStream {
    data class Disponible(
        val urlMaestra: String,
        val variantes: List<VarianteStream>,
        val formato: FormatoStream = FormatoStream.HLS,
    ) : ResultadoStream

    data object Desconectado : ResultadoStream

    data object Restringido : ResultadoStream

    data object NoEncontrado : ResultadoStream

    /** @property esDeRed fallo pasajero (sin conexión, tiempo agotado o 5xx) que conviene reintentar. */
    data class Error(val motivo: String, val esDeRed: Boolean = false) : ResultadoStream
}

data class VarianteStream(
    val nombre: String,
    val ancho: Int?,
    val alto: Int?,
    val bitrate: Int?,
    val fps: Double?,
    val url: String,
)
