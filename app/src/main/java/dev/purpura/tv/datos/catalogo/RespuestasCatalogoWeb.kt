package dev.purpura.tv.datos.catalogo

import dev.purpura.tv.datos.modelo.Directo
import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeParseException

@Serializable
internal data class RespuestaWebDto(val data: DatosWebDto? = null)

@Serializable
internal data class DatosWebDto(
    val games: ConexionCategoriasDto? = null,
    val streams: ConexionDirectosDto? = null,
    val game: CategoriaConDirectosDto? = null,
    val searchCategoryTags: List<EtiquetaDto?>? = null,
)

@Serializable
internal data class ConexionCategoriasDto(val edges: List<AristaCategoriaDto?>? = null)

@Serializable
internal data class AristaCategoriaDto(val node: CategoriaDto? = null)

@Serializable
internal data class CategoriaDto(
    val id: String? = null,
    val name: String? = null,
    val displayName: String? = null,
    val viewersCount: Int? = null,
    val boxArtURL: String? = null,
    val originalReleaseDate: String? = null,
    val tags: List<EtiquetaDto?>? = null,
)

@Serializable
internal data class EtiquetaDto(val id: String? = null, val localizedName: String? = null)

@Serializable
internal data class CategoriaConDirectosDto(val streams: ConexionDirectosDto? = null)

@Serializable
internal data class ConexionDirectosDto(val edges: List<AristaDirectoDto?>? = null)

@Serializable
internal data class AristaDirectoDto(val node: DirectoDto? = null)

@Serializable
internal data class DirectoDto(
    val title: String? = null,
    val viewersCount: Int? = null,
    val previewImageURL: String? = null,
    val broadcaster: EmisorDto? = null,
    val game: CategoriaDto? = null,
    val freeformTags: List<EtiquetaLibreDto?>? = null,
)

@Serializable
internal data class EmisorDto(
    val id: String? = null,
    val login: String? = null,
    val displayName: String? = null,
    val profileImageURL: String? = null,
    val roles: RolesDto? = null,
    val broadcastSettings: AjustesEmisionDto? = null,
)

@Serializable
internal data class RolesDto(val isPartner: Boolean? = null)

@Serializable
internal data class AjustesEmisionDto(val language: String? = null)

@Serializable
internal data class EtiquetaLibreDto(val name: String? = null)

internal fun EtiquetaDto.aEtiqueta(): EtiquetaCatalogo? {
    val idLimpio = id.limpio() ?: return null
    // Twitch devuelve alguna etiqueta sin nombre: no se puede mostrar.
    val nombre = localizedName.limpio() ?: return null
    return EtiquetaCatalogo(id = idLimpio, nombre = nombre)
}

internal fun CategoriaDto.aCategoria(ahora: Instant): CategoriaCatalogo? {
    val idLimpio = id.limpio() ?: return null
    val nombre = displayName.limpio() ?: name.limpio() ?: return null
    return CategoriaCatalogo(
        id = idLimpio,
        nombre = nombre,
        caratulaUrl = boxArtURL.limpio(),
        espectadores = viewersCount?.coerceAtLeast(0),
        etiquetas = tags.orEmpty().mapNotNull { it?.aEtiqueta() },
        esNueva = esLanzamientoReciente(originalReleaseDate, ahora),
    )
}

internal fun DirectoDto.aDirecto(): DirectoCatalogo? {
    val login = broadcaster?.login.limpio() ?: return null
    return DirectoCatalogo(
        directo = Directo(
            login = login,
            nombreVisible = broadcaster?.displayName.limpio() ?: login,
            titulo = title.orEmpty(),
            categoria = game?.displayName.orEmpty(),
            espectadores = (viewersCount ?: 0).coerceAtLeast(0),
            miniaturaUrl = previewImageURL.limpio(),
            idCanal = broadcaster?.id.limpio(),
        ),
        avatarUrl = broadcaster?.profileImageURL.limpio(),
        etiquetas = freeformTags.orEmpty().mapNotNull { it?.name.limpio() },
        idioma = broadcaster?.broadcastSettings?.language.limpio()?.lowercase(),
        idCategoria = game?.id.limpio(),
        esPartner = broadcaster?.roles?.isPartner,
    )
}

/** La web no manda la marca «NUEVO»: se deduce de la fecha de salida. */
internal fun esLanzamientoReciente(fecha: String?, ahora: Instant): Boolean {
    val salida = try {
        Instant.parse(fecha.limpio() ?: return false)
    } catch (_: DateTimeParseException) {
        return false
    }
    return salida <= ahora && Duration.between(salida, ahora) <= DURACION_NUEVO
}

private fun String?.limpio(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

private val DURACION_NUEVO: Duration = Duration.ofDays(30)
