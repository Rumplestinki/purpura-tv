package dev.purpura.tv.ui.explorar

import androidx.compose.runtime.Immutable
import dev.purpura.tv.datos.catalogo.EtiquetaCatalogo
import dev.purpura.tv.datos.catalogo.IdiomaDirecto
import dev.purpura.tv.datos.catalogo.OrdenDirectos

/** Una lista de Explorar: categorías, canales en vivo o canales de una categoría. */
sealed interface EstadoLista<out T> {
    data object Cargando : EstadoLista<Nothing>
    data object SinSesion : EstadoLista<Nothing>
    data object SesionCaducada : EstadoLista<Nothing>
    data class Error(val mensaje: String) : EstadoLista<Nothing>

    @Immutable
    data class Listo<T>(
        val elementos: List<T>,
        val hayMasPaginas: Boolean = false,
        val cargandoMas: Boolean = false,
    ) : EstadoLista<T>
}

enum class PestanaExplorar { CATEGORIAS, CANALES }

enum class OrdenCategorias {
    MAS_ESPECTADORES,

    /** Primero las que están jugando los canales que sigues. */
    RECOMENDADO,
}

@Immutable
data class EleccionCategorias(
    val etiquetas: List<EtiquetaCatalogo> = emptyList(),
    val orden: OrdenCategorias = OrdenCategorias.MAS_ESPECTADORES,
)

/** Filtros de una lista de canales: la de la pestaña o la de una categoría. */
@Immutable
data class EleccionCanales(
    val idioma: IdiomaDirecto? = null,
    val etiqueta: String? = null,
    val orden: OrdenDirectos = OrdenDirectos.MAS_ESPECTADORES,
)

/** A dónde va el foco al salir de una categoría. */
sealed interface RetornoFoco {
    data class Tarjeta(val idCategoria: String) : RetornoFoco
    data object AccesoMusica : RetornoFoco
}
