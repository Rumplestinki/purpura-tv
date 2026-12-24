package dev.purpura.tv.datos.helix

import dev.purpura.tv.datos.modelo.Directo
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.Locale

data class PaginaDirectos(
    val directos: List<Directo>,
    val cursorSiguiente: String?,
)

data class Categoria(
    val id: String,
    val nombre: String,
    val caratulaUrl: String?,
)

data class PaginaCategorias(
    val categorias: List<Categoria>,
    val cursorSiguiente: String?,
)

data class CanalBusqueda(
    val id: String,
    val login: String,
    val nombreVisible: String,
    val avatarUrl: String?,
    val enVivo: Boolean,
    val titulo: String,
    val categoria: String,
)

data class PaginaCanalesBusqueda(
    val canales: List<CanalBusqueda>,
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
    @SerialName("user_id") val userId: String? = null,
    @SerialName("user_login") val userLogin: String? = null,
    @SerialName("user_name") val userName: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("game_id") val gameId: String? = null,
    @SerialName("game_name") val gameName: String? = null,
    @SerialName("viewer_count") val viewerCount: Int? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("started_at") val startedAt: String? = null,
    @SerialName("tags") val tags: List<String?>? = null,
    @SerialName("language") val language: String? = null,
)

@Serializable
internal data class PaginacionHelixDto(
    @SerialName("cursor") val cursor: String? = null,
)

@Serializable
internal data class RespuestaCategoriasHelixDto(
    @SerialName("data") val data: List<CategoriaHelixDto> = emptyList(),
    @SerialName("pagination") val pagination: PaginacionHelixDto? = null,
)

@Serializable
internal data class CategoriaHelixDto(
    @SerialName("id") val id: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("box_art_url") val boxArtUrl: String? = null,
)

@Serializable
internal data class RespuestaCanalesBusquedaHelixDto(
    @SerialName("data") val data: List<CanalBusquedaHelixDto> = emptyList(),
    @SerialName("pagination") val pagination: PaginacionHelixDto? = null,
)

@Serializable
internal data class CanalBusquedaHelixDto(
    @SerialName("id") val id: String? = null,
    @SerialName("broadcaster_login") val broadcasterLogin: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("is_live") val isLive: Boolean = false,
    @SerialName("title") val title: String? = null,
    @SerialName("game_name") val gameName: String? = null,
)

data class PerfilCanal(
    val id: String,
    val login: String,
    val nombreVisible: String,
    val descripcion: String,
    val avatarUrl: String?,
    val bannerUrl: String?,
    val creadoEn: String?,
    val titulo: String,
    val categoria: String,
    val enVivo: Boolean,
    val espectadores: Int,
    val seguidores: Int?,
)

data class Vod(
    val id: String,
    val titulo: String,
    val miniaturaUrl: String?,
    val duracion: String,
    val fecha: String,
    val vistas: Int,
)

data class PaginaVods(
    val vods: List<Vod>,
    val cursorSiguiente: String?,
)

data class Clip(
    val id: String,
    val titulo: String,
    val miniaturaUrl: String?,
    val duracionSegundos: Int,
    val vistas: Int,
    val creador: String,
    val fecha: String,
)

data class PaginaClips(
    val clips: List<Clip>,
    val cursorSiguiente: String?,
)

/** Directo del calendario del canal. [fin] es `null` si el canal no indicó la duración. */
data class DirectoProgramado(
    val id: String,
    val inicio: Instant,
    val fin: Instant?,
    val titulo: String,
    val categoria: String,
)

/** Datos del directo para la capa de controles del reproductor. */
data class InfoDirectoHelix(
    val nombreVisible: String? = null,
    val avatarUrl: String? = null,
    val titulo: String? = null,
    val categoria: String? = null,
    val espectadores: Int? = null,
    val iniciadoEn: Instant? = null,
    val enVivo: Boolean = false,
    val usuarioCargado: Boolean = false,
    val streamCargado: Boolean = false,
)

private val REGEX_DURACION_HELIX = Regex("^(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?$")

fun formatearDuracionHelix(duracion: String?): String {
    val limpia = duracion?.trim().orEmpty()
    if (limpia.isEmpty()) return ""
    val coincidencia = REGEX_DURACION_HELIX.matchEntire(limpia) ?: return ""
    val horasTexto = coincidencia.groupValues[1]
    val minutosTexto = coincidencia.groupValues[2]
    val segundosTexto = coincidencia.groupValues[3]
    if (horasTexto.isEmpty() && minutosTexto.isEmpty() && segundosTexto.isEmpty()) return ""

    val horas = horasTexto.toLongOrNull() ?: 0L
    val minutos = minutosTexto.toLongOrNull() ?: 0L
    val segundos = segundosTexto.toLongOrNull() ?: 0L
    return formatearSegundosDuracion(horas * 3600L + minutos * 60L + segundos)
}

fun formatearSegundosDuracion(totalSegundos: Long): String {
    if (totalSegundos < 0L) return ""
    val horas = totalSegundos / 3600L
    val minutos = (totalSegundos % 3600L) / 60L
    val segundos = totalSegundos % 60L
    return if (horas > 0L) {
        "%d:%02d:%02d".format(Locale.US, horas, minutos, segundos)
    } else {
        "%d:%02d".format(Locale.US, minutos, segundos)
    }
}

@Serializable
internal data class RespuestaUsuariosHelixDto(
    @SerialName("data") val data: List<UsuarioHelixDto> = emptyList(),
)

@Serializable
internal data class UsuarioHelixDto(
    @SerialName("id") val id: String? = null,
    @SerialName("login") val login: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("profile_image_url") val profileImageUrl: String? = null,
    @SerialName("offline_image_url") val offlineImageUrl: String? = null,
    @SerialName("broadcaster_type") val broadcasterType: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
internal data class RespuestaCanalesInfoHelixDto(
    @SerialName("data") val data: List<CanalInfoHelixDto> = emptyList(),
)

@Serializable
internal data class CanalInfoHelixDto(
    @SerialName("broadcaster_id") val broadcasterId: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("game_name") val gameName: String? = null,
)

@Serializable
internal data class RespuestaSeguidoresCanalHelixDto(
    @SerialName("total") val total: Int? = null,
)

@Serializable
internal data class RespuestaVideosHelixDto(
    @SerialName("data") val data: List<VideoHelixDto> = emptyList(),
    @SerialName("pagination") val pagination: PaginacionHelixDto? = null,
)

@Serializable
internal data class VideoHelixDto(
    @SerialName("id") val id: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("duration") val duration: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("user_login") val userLogin: String? = null,
    @SerialName("user_name") val userName: String? = null,
    @SerialName("view_count") val viewCount: Int = 0,
)

@Serializable
internal data class RespuestaClipsHelixDto(
    @SerialName("data") val data: List<ClipHelixDto> = emptyList(),
    @SerialName("pagination") val pagination: PaginacionHelixDto? = null,
)

@Serializable
internal data class ClipHelixDto(
    @SerialName("id") val id: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("duration") val duration: Double = 0.0,
    @SerialName("view_count") val viewCount: Int = 0,
    @SerialName("creator_name") val creatorName: String? = null,
    @SerialName("broadcaster_id") val broadcasterId: String? = null,
    @SerialName("broadcaster_name") val broadcasterName: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
internal data class RespuestaCalendarioHelixDto(
    @SerialName("data") val data: CalendarioHelixDto? = null,
)

@Serializable
internal data class CalendarioHelixDto(
    @SerialName("segments") val segments: List<SegmentoCalendarioHelixDto>? = null,
    @SerialName("vacation") val vacation: VacacionesHelixDto? = null,
)

@Serializable
internal data class SegmentoCalendarioHelixDto(
    @SerialName("id") val id: String? = null,
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("end_time") val endTime: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("canceled_until") val canceledUntil: String? = null,
    @SerialName("category") val category: CategoriaHelixDto? = null,
)

@Serializable
internal data class VacacionesHelixDto(
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("end_time") val endTime: String? = null,
)

@Serializable
internal data class RespuestaInsigniasHelixDto(
    @SerialName("data") val data: List<ConjuntoInsigniasHelixDto> = emptyList(),
)

@Serializable
internal data class ConjuntoInsigniasHelixDto(
    @SerialName("set_id") val setId: String? = null,
    @SerialName("versions") val versions: List<VersionInsigniaHelixDto> = emptyList(),
)

@Serializable
internal data class VersionInsigniaHelixDto(
    @SerialName("id") val id: String? = null,
    @SerialName("image_url_2x") val imageUrl2x: String? = null,
)

/** Un nivel de un cheermote: desde [minBits] bits se usa esta imagen y este color (ARGB). */
data class NivelCheermote(
    val minBits: Int,
    val url: String,
    val color: Int,
)

/** Cheermotes de Helix: el prefijo en minúsculas con sus niveles ordenados por `minBits`. */
typealias CheermotesHelix = Map<String, List<NivelCheermote>>

@Serializable
internal data class RespuestaCheermotesHelixDto(
    @SerialName("data") val data: List<CheermoteHelixDto> = emptyList(),
)

@Serializable
internal data class CheermoteHelixDto(
    @SerialName("prefix") val prefix: String? = null,
    @SerialName("tiers") val tiers: List<NivelCheermoteHelixDto> = emptyList(),
)

@Serializable
internal data class NivelCheermoteHelixDto(
    @SerialName("min_bits") val minBits: Int? = null,
    @SerialName("color") val color: String? = null,
    @SerialName("images") val images: ImagenesCheermoteHelixDto? = null,
)

@Serializable
internal data class ImagenesCheermoteHelixDto(
    @SerialName("dark") val dark: FondoImagenesCheermoteHelixDto? = null,
)

@Serializable
internal data class FondoImagenesCheermoteHelixDto(
    @SerialName("animated") val animated: Map<String, String> = emptyMap(),
    @SerialName("static") val static: Map<String, String> = emptyMap(),
)
