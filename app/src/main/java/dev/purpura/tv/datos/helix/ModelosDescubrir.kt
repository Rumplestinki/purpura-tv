package dev.purpura.tv.datos.helix

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * Filtros de `/streams`, hasta 100 valores de cada uno. Una lista vacía es «sin filtro»: con las
 * tres vacías salen los más vistos del mundo.
 */
data class FiltrosDirectos(
    val idsCategoria: List<String> = emptyList(),
    val idiomas: List<String> = emptyList(),
    val idsCanal: List<String> = emptyList(),
)

/** Lo que `/users` cuenta de un canal y no viene con sus directos ni con sus clips. */
data class PerfilBreve(
    val login: String,
    val avatarUrl: String?,
    val esPartner: Boolean,
)

data class CanalSeguido(
    val id: String,
    val login: String,
    val nombreVisible: String,
    val seguidoDesde: Instant?,
)

data class PaginaCanalesSeguidos(
    val canales: List<CanalSeguido>,
    val total: Int?,
    val cursorSiguiente: String?,
)

/** Clip con su canal. Helix no da aquí el login: sale de los perfiles, con [idCanal]. */
data class ClipDeCanal(
    val clip: Clip,
    val idCanal: String,
    val nombreCanal: String,
)

data class PaginaClipsDeCanales(
    val clips: List<ClipDeCanal>,
    val cursorSiguiente: String?,
)

/** Video con su dueño y su fecha como instante, para mezclar y ordenar videos de varios canales. */
data class VideoDeCanal(
    val vod: Vod,
    val idCanal: String,
    val loginCanal: String,
    val nombreCanal: String,
    val creadoEn: Instant?,
)

data class PaginaVideosDeCanal(
    val videos: List<VideoDeCanal>,
    val cursorSiguiente: String?,
)

@Serializable
internal data class RespuestaCanalesSeguidosHelixDto(
    @SerialName("total") val total: Int? = null,
    @SerialName("data") val data: List<CanalSeguidoHelixDto> = emptyList(),
    @SerialName("pagination") val pagination: PaginacionHelixDto? = null,
)

@Serializable
internal data class CanalSeguidoHelixDto(
    @SerialName("broadcaster_id") val broadcasterId: String? = null,
    @SerialName("broadcaster_login") val broadcasterLogin: String? = null,
    @SerialName("broadcaster_name") val broadcasterName: String? = null,
    @SerialName("followed_at") val followedAt: String? = null,
)
