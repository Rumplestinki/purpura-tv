package dev.purpura.tv.ui.siguiendo

import androidx.compose.runtime.Stable
import androidx.compose.ui.focus.FocusRequester

/**
 * Qué tarjeta tuvo el foco la última vez en una pestaña, y cómo llegar a ella. Es lo que hace que
 * «abajo» desde las pestañas lleve a la última tarjeta usada. Solo guarda datos al enfocar: no
 * provoca recomposiciones.
 */
@Stable
class MemoriaFoco {
    private val focosPorFila = HashMap<String, MutableMap<String, FocusRequester>>()
    private val ultimaPorFila = HashMap<String, String>()

    /** La última tarjeta enfocada de toda la pestaña. */
    var ultima: UltimaTarjeta? = null
        private set

    /** La tarjeta a la que ir si la última ya no está; la fija la pestaña al pintarse. */
    var primera: UltimaTarjeta? = null

    /** Los `FocusRequester` de las tarjetas de [fila] que están en pantalla, por clave. */
    fun focos(fila: String): MutableMap<String, FocusRequester> = focosPorFila.getOrPut(fila) { mutableMapOf() }

    /** La última tarjeta enfocada de [fila]; una fila que se vuelve a pintar parte de ahí. */
    fun ultimaDeFila(fila: String): String? = ultimaPorFila[fila]

    fun recordar(fila: String, clave: String) {
        ultima = UltimaTarjeta(fila, clave)
        ultimaPorFila[fila] = clave
    }

    private fun foco(tarjeta: UltimaTarjeta): FocusRequester? = focosPorFila[tarjeta.fila]?.get(tarjeta.clave)

    /** Lleva el foco a la última tarjeta usada (o a la primera). `false` si no hay ninguna a la vista. */
    fun enfocarAlBajar(): Boolean {
        val destino = tarjetaAlBajar(ultima, primera) { foco(it) != null } ?: return false
        return runCatching { foco(destino)?.requestFocus() }.getOrNull() == true
    }
}
