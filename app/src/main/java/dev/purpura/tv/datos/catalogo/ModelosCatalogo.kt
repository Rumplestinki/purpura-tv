package dev.purpura.tv.datos.catalogo

import dev.purpura.tv.datos.modelo.Directo

/** Etiqueta de categoría (Shooter, RPG…), con el nombre ya traducido por Twitch. */
data class EtiquetaCatalogo(
    val id: String,
    val nombre: String,
)

/** [id] es el mismo que usa Helix. [espectadores] es `null` cuando la categoría viene de Helix. */
data class CategoriaCatalogo(
    val id: String,
    val nombre: String,
    val caratulaUrl: String?,
    val espectadores: Int? = null,
    val etiquetas: List<EtiquetaCatalogo> = emptyList(),
    val esNueva: Boolean = false,
)

/** Un [Directo] con lo que solo da la web; si viene de Helix, los demás campos quedan vacíos. */
data class DirectoCatalogo(
    val directo: Directo,
    val avatarUrl: String? = null,
    val etiquetas: List<String> = emptyList(),
    /** Código en minúsculas, como en Helix («es»). */
    val idioma: String? = null,
    val idCategoria: String? = null,
    val esPartner: Boolean? = null,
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
}

/** [etiqueta] es la etiqueta libre del canal («DropsActivados»); sin [idCategoria], todo Twitch. */
data class FiltroDirectos(
    val idCategoria: String? = null,
    val idioma: IdiomaDirecto? = null,
    val etiqueta: String? = null,
    val orden: OrdenDirectos = OrdenDirectos.MAS_ESPECTADORES,
) {
    /** Lo que Helix sabe continuar: solo la categoría, de más a menos espectadores. */
    internal val loCubreHelix: Boolean
        get() = idioma == null && etiqueta.isNullOrBlank() && orden == OrdenDirectos.MAS_ESPECTADORES
}

/** Por dónde seguir. La pantalla solo lo guarda y lo devuelve con el mismo filtro. */
class CursorCatalogo internal constructor(
    internal val cursorHelix: String?,
    internal val clavesVistas: Set<String>,
    internal val filtrosDisponibles: Boolean,
)

/**
 * [cursorSiguiente] es `null` si no hay más. Si [filtrosDisponibles] es falso, la lista viene de
 * Helix **sin filtrar** y la pantalla debe esconder los filtros y el orden.
 */
data class PaginaCatalogo<T>(
    val elementos: List<T>,
    val cursorSiguiente: CursorCatalogo?,
    val filtrosDisponibles: Boolean,
)
