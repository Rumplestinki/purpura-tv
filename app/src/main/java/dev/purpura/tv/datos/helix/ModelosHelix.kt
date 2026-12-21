package dev.purpura.tv.datos.helix

import dev.purpura.tv.datos.modelo.Directo
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

data class PaginaDirectos(
    val directos: List<Directo>,
    val cursorSiguiente: String?,
)

sealed interface ResultadoHelix<out T> {
    data class Ok<T>(val datos: T) : ResultadoHelix<T>
    data object NoAutorizado : ResultadoHelix<Nothing>
    data class LimiteExcedido(val reintentarEnSeg: Long?) : ResultadoHelix<Nothing>
    data class Error(val mensaje: String) : ResultadoHelix<Nothing>
}

@Serializable
internal data class RespuestaStreamsHelixDto(
    @SerialName("data") val data: List<StreamHelixDto> = emptyList(),
    @SerialName("pagination") val pagination: PaginacionHelixDto? = null,
)

@Serializable
internal data class StreamHelixDto(
    @SerialName("user_login") val userLogin: String? = null,
    @SerialName("user_name") val userName: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("game_name") val gameName: String? = null,
    @SerialName("viewer_count") val viewerCount: Int = 0,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
)

@Serializable
internal data class PaginacionHelixDto(
    @SerialName("cursor") val cursor: String? = null,
)
