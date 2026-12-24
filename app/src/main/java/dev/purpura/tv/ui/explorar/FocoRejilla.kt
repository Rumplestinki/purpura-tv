package dev.purpura.tv.ui.explorar

/** Sin tarjeta de destino. */
internal const val SIN_TARJETA = -1

/** Tarjeta de la fila de arriba, o [SIN_TARJETA] si [indice] está en la primera fila. */
internal fun indiceArriba(indice: Int, columnas: Int): Int =
    if (indice < columnas) SIN_TARJETA else indice - columnas

/**
 * Tarjeta de la fila de abajo, o [SIN_TARJETA] si ya está en la última. Si esa fila es la última y
 * no llega a la columna de [indice], la última tarjeta.
 */
internal fun indiceAbajo(indice: Int, columnas: Int, total: Int): Int {
    val abajo = indice + columnas
    if (abajo < total) return abajo
    val ultimaFila = (total - 1) / columnas
    return if (indice / columnas >= ultimaFila) SIN_TARJETA else total - 1
}
