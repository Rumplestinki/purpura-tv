package dev.purpura.tv.ui.explorar

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

internal class PaginaRecargada<T, C : Any>(val elementos: List<T>, val cursorSiguiente: C?)

/**
 * Vuelve a pedir desde la primera página hasta tener tantos elementos como había, para que la
 * lista no se encoja bajo el foco. `null` si alguna página falla: entonces vale la lista anterior.
 */
internal suspend fun <T, C : Any> recargarPaginas(
    minimo: Int,
    clave: (T) -> String,
    pedirPagina: suspend (cursor: C?) -> PaginaRecargada<T, C>?,
): PaginaRecargada<T, C>? {
    val elementos = LinkedHashMap<String, T>()
    var cursor: C? = null
    do {
        val pagina = pedirPagina(cursor) ?: return null
        val habia = elementos.size
        pagina.elementos.forEach { elementos.getOrPut(clave(it)) { it } }
        cursor = pagina.cursorSiguiente?.takeIf { it != cursor }
    } while (cursor != null && elementos.size in (habia + 1) until minimo)
    return PaginaRecargada(elementos.values.toList(), cursor)
}

/** Los elementos nuevos, con el enfocado en el mismo puesto de antes (aunque ya no venga). */
internal fun <T> conservarEnfocado(
    anteriores: List<T>,
    nuevos: List<T>,
    claveEnfocada: String?,
    clave: (T) -> String,
): List<T> {
    val indice = anteriores.indexOfFirst { clave(it) == claveEnfocada }
    if (indice < 0) return nuevos
    val enfocado = nuevos.firstOrNull { clave(it) == claveEnfocada } ?: anteriores[indice]
    val resto = nuevos.filterNot { clave(it) == claveEnfocada }
    return resto.take(indice) + enfocado + resto.drop(indice)
}

/** Falso si solo se han añadido elementos al final, como al cargar más. */
internal fun cambioElOrden(antes: List<String>, ahora: List<String>): Boolean =
    antes !== ahora && antes != ahora.take(antes.size)

/**
 * La rejilla sigue por defecto a la primera tarjeta visible: si esa cambia de puesto, se mueve con
 * ella. Al actualizar en silencio se queda donde estaba.
 */
@Composable
internal fun ConservarPosicionAlReordenar(gridState: LazyGridState, claves: List<String>) {
    val anteriores = remember(gridState) { arrayOf(claves) }
    SideEffect {
        if (cambioElOrden(anteriores[0], claves)) {
            gridState.requestScrollToItem(
                index = gridState.firstVisibleItemIndex,
                scrollOffset = gridState.firstVisibleItemScrollOffset,
            )
        }
        anteriores[0] = claves
    }
}
