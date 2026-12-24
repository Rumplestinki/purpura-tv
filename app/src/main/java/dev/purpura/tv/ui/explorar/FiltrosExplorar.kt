package dev.purpura.tv.ui.explorar

import dev.purpura.tv.datos.catalogo.CategoriaCatalogo
import dev.purpura.tv.datos.catalogo.EtiquetaCatalogo
import dev.purpura.tv.datos.catalogo.FiltroDirectos
import dev.purpura.tv.datos.catalogo.FiltrosDisponibles
import dev.purpura.tv.datos.catalogo.GrupoCategorias
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.modelo.Directo

internal const val ETIQUETA_ESPORTS = "esports"
internal const val ID_CATEGORIA_MUSICA = "26936"
private const val MAX_ETIQUETAS_SUGERIDAS = 20

/** Twitch no admite etiquetas de canal más largas. */
internal const val LONGITUD_MAX_ETIQUETA = 25

/** Botones morados de arriba. Todos menos Música necesitan un filtro que solo da la web. */
internal enum class AccesoExplorar(val grupo: GrupoCategorias? = null, val necesitaWeb: Boolean = true) {
    IRL(grupo = GrupoCategorias.IRL),
    MUSICA(necesitaWeb = false),
    CREATIVE(grupo = GrupoCategorias.CREATIVE),
    ESPORTS,
}

internal fun accesosVisibles(webDisponible: Boolean): List<AccesoExplorar> =
    AccesoExplorar.entries.filter { webDisponible || !it.necesitaWeb }

/** Botones de la barra de filtros; todos menos [QUITAR] abren un panel. */
internal enum class BotonFiltro { ETIQUETAS, ORDEN_CATEGORIAS, IDIOMA, ETIQUETA, ORDEN_CANALES, QUITAR }

/** Con la web caída las categorías llegan sin filtrar: no queda ningún botón. */
internal fun botonesCategorias(
    disponibles: FiltrosDisponibles,
    eleccion: EleccionCategorias,
): List<BotonFiltro> {
    if (disponibles != FiltrosDisponibles.TODOS) return emptyList()
    return buildList {
        add(BotonFiltro.ETIQUETAS)
        add(BotonFiltro.ORDEN_CATEGORIAS)
        if (eleccion.etiquetas.isNotEmpty()) add(BotonFiltro.QUITAR)
    }
}

/** «Quitar filtros» solo cuenta los filtros que se ven. */
internal fun botonesCanales(
    disponibles: FiltrosDisponibles,
    eleccion: EleccionCanales,
): List<BotonFiltro> = buildList {
    val conWeb = disponibles == FiltrosDisponibles.TODOS
    add(BotonFiltro.IDIOMA)
    if (conWeb) {
        add(BotonFiltro.ETIQUETA)
        add(BotonFiltro.ORDEN_CANALES)
    }
    if (eleccion.idioma != null || (conWeb && eleccion.etiqueta != null)) add(BotonFiltro.QUITAR)
}

internal fun EleccionCanales.aFiltro(idCategoria: String? = null) = FiltroDirectos(
    idCategoria = idCategoria,
    idioma = idioma,
    etiqueta = etiqueta,
    orden = orden,
)

internal fun cumpleFiltroCategorias(eleccion: EleccionCategorias, disponibles: FiltrosDisponibles): Boolean =
    disponibles == FiltrosDisponibles.TODOS || eleccion.etiquetas.isEmpty()

internal fun cumpleFiltroCanales(filtro: FiltroDirectos, disponibles: FiltrosDisponibles): Boolean =
    disponibles == FiltrosDisponibles.TODOS || filtro.loCubreHelix

/** El orden en que se marcaron las etiquetas no importa: así cerrar sin cambios no recarga. */
internal fun mismaEleccion(una: EleccionCategorias, otra: EleccionCategorias): Boolean =
    una.orden == otra.orden &&
        una.etiquetas.mapTo(HashSet()) { it.id } == otra.etiquetas.mapTo(HashSet()) { it.id }

/** Sube las categorías de tus canales, en su orden; las demás se quedan como estaban. */
internal fun ordenarRecomendadas(
    categorias: List<CategoriaCatalogo>,
    idsSeguidas: List<String>,
): List<CategoriaCatalogo> {
    if (idsSeguidas.isEmpty()) return categorias
    val puestos = idsSeguidas.withIndex().associate { (puesto, id) -> id to puesto }
    val (tuyas, resto) = categorias.partition { it.id in puestos }
    return tuyas.sortedBy { puestos.getValue(it.id) } + resto
}

/** Las etiquetas más repetidas de los directos cargados, sin distinguir mayúsculas. */
internal fun etiquetasMasRepetidas(directos: List<Directo>): List<String> =
    directos
        .flatMap { directo -> directo.etiquetas.map(String::trim).distinctBy(String::lowercase) }
        .filter { it.isNotEmpty() }
        .groupBy(String::lowercase)
        .values
        .sortedWith(compareByDescending<List<String>> { it.size }.thenBy { it.first().lowercase() })
        .take(MAX_ETIQUETAS_SUGERIDAS)
        .map { it.first() }

/** La elegida siempre sale, aunque sea escrita a mano y no esté entre las repetidas. */
internal fun opcionesEtiquetaCanal(elegida: String?, sugeridas: List<String>): List<String> =
    if (elegida == null || sugeridas.any { it.equals(elegida, ignoreCase = true) }) {
        sugeridas
    } else {
        listOf(elegida) + sugeridas
    }

/** Las etiquetas de Twitch no llevan espacios ni «#». `null` si no queda nada. */
internal fun limpiarEtiquetaEscrita(texto: String): String? =
    texto.filterNot { it.isWhitespace() || it == '#' }.take(LONGITUD_MAX_ETIQUETA).ifEmpty { null }

/** «Shooter», «Shooter, RPG» o «Shooter y 2 más»: el botón no puede crecer sin fin. */
internal sealed interface ResumenEtiquetas {
    data object Ninguna : ResumenEtiquetas
    data class Nombres(val texto: String) : ResumenEtiquetas
    data class YMas(val primera: String, val otras: Int) : ResumenEtiquetas
}

internal fun resumirEtiquetas(etiquetas: List<EtiquetaCatalogo>): ResumenEtiquetas = when (etiquetas.size) {
    0 -> ResumenEtiquetas.Ninguna
    1, 2 -> ResumenEtiquetas.Nombres(etiquetas.joinToString(", ") { it.nombre })
    else -> ResumenEtiquetas.YMas(etiquetas.first().nombre, etiquetas.size - 1)
}

/** Desde Buscar o Inicio la categoría llega sin espectadores ni etiquetas: se toman de la lista. */
internal fun completarCategoria(
    abierta: CategoriaCatalogo,
    cargadas: List<CategoriaCatalogo>,
): CategoriaCatalogo {
    val cargada = cargadas.firstOrNull { it.id == abierta.id } ?: return abierta
    return cargada.copy(
        caratulaUrl = cargada.caratulaUrl ?: abierta.caratulaUrl,
        espectadores = cargada.espectadores ?: abierta.espectadores,
        etiquetas = cargada.etiquetas.ifEmpty { abierta.etiquetas },
    )
}

internal fun Categoria.aCatalogo() = CategoriaCatalogo(id = id, nombre = nombre, caratulaUrl = caratulaUrl)

internal fun CategoriaCatalogo.aCategoria() = Categoria(id = id, nombre = nombre, caratulaUrl = caratulaUrl)
