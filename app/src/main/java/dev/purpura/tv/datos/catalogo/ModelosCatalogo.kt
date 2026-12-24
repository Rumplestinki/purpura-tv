package dev.purpura.tv.datos.catalogo

import androidx.compose.runtime.Immutable

/** Etiqueta de categoría (Shooter, RPG…), con el nombre ya traducido por Twitch. */
@Immutable
data class EtiquetaCatalogo(
    val id: String,
    val nombre: String,
)

/** [id] es el mismo que usa Helix. [espectadores] es `null` cuando la categoría viene de Helix. */
@Immutable
data class CategoriaCatalogo(
    val id: String,
    val nombre: String,
    val caratulaUrl: String?,
    val espectadores: Int? = null,
    val etiquetas: List<EtiquetaCatalogo> = emptyList(),
    val esNueva: Boolean = false,
)

/** Grupos de la cabecera de Explorar que en Twitch equivalen a una etiqueta de categoría. */
enum class GrupoCategorias(val idEtiqueta: String) {
    IRL("2610cff9-10ae-4cb3-8500-778e6722fbb5"),
    CREATIVE("e36d0169-268a-4c62-a4f4-ddf61a0b3ae4"),
}

/** Con varias etiquetas, la categoría tiene que cumplirlas todas. Siempre de más a menos vista. */
data class FiltroCategorias(
    val idsEtiquetas: List<String> = emptyList(),
) {
    internal val estaVacio: Boolean get() = idsEtiquetas.isEmpty()
}

enum class OrdenDirectos(internal val valorWeb: String) {
    MAS_ESPECTADORES("VIEWER_COUNT"),
    MENOS_ESPECTADORES("VIEWER_COUNT_ASC"),
    RECIENTES("RECENT"),
}

/** Idiomas de emisión que acepta Twitch y que tiene sentido ofrecer. */
enum class IdiomaDirecto(internal val valorWeb: String) {
    ESPANOL("ES"),
    INGLES("EN"),
    PORTUGUES("PT"),
    FRANCES("FR"),
    ALEMAN("DE"),
    ITALIANO("IT"),
    CATALAN("CA"),
    JAPONES("JA"),
    COREANO("KO"),
    CHINO("ZH"),
    RUSO("RU"),
    POLACO("PL"),
    TURCO("TR"),
    ARABE("AR"),
    ;

    /** Helix usa los mismos códigos, en minúsculas. */
    internal val codigoHelix: String get() = valorWeb.lowercase()
}

/** [etiqueta] es la etiqueta libre del canal («DropsActivados»); sin [idCategoria], todo Twitch. */
data class FiltroDirectos(
    val idCategoria: String? = null,
    val idioma: IdiomaDirecto? = null,
    val etiqueta: String? = null,
    val orden: OrdenDirectos = OrdenDirectos.MAS_ESPECTADORES,
) {
    /** Lo que Helix sabe continuar: categoría e idioma, de más a menos espectadores. */
    internal val loCubreHelix: Boolean
        get() = etiqueta.isNullOrBlank() && orden == OrdenDirectos.MAS_ESPECTADORES
}

/** Lo que la pantalla puede ofrecer con la lista recibida; el resto se esconde. */
enum class FiltrosDisponibles {
    TODOS,

    /** Directos con la web caída: la lista respeta el idioma, pero no la etiqueta ni el orden. */
    SOLO_IDIOMA,

    /** Categorías con la web caída: la lista llega sin filtrar. */
    NINGUNO,
}

/** Por dónde seguir. La pantalla solo lo guarda y lo devuelve con el mismo filtro. */
class CursorCatalogo internal constructor(
    internal val cursorHelix: String?,
    internal val clavesVistas: Set<String>,
    internal val filtrosDisponibles: FiltrosDisponibles,
)

/**
 * [cursorSiguiente] es `null` si no hay más. Si [filtrosDisponibles] no es `TODOS`, la web falló y
 * la lista viene de Helix, sin aplicar los filtros que faltan.
 */
@Immutable
data class PaginaCatalogo<T>(
    val elementos: List<T>,
    val cursorSiguiente: CursorCatalogo?,
    val filtrosDisponibles: FiltrosDisponibles,
)
