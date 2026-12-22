package dev.purpura.tv.ui.explorar

import kotlin.math.floor
import kotlin.math.roundToInt

private const val ANCHO_OBJETIVO_CATEGORIA_DP = 155f
private const val MIN_COLUMNAS_CATEGORIAS = 2
private const val MAX_COLUMNAS_CATEGORIAS = 8

fun columnasCategorias(anchoDp: Float): Int {
    if (anchoDp <= 0f) return MIN_COLUMNAS_CATEGORIAS
    return (anchoDp / ANCHO_OBJETIVO_CATEGORIA_DP)
        .roundToInt()
        .coerceIn(MIN_COLUMNAS_CATEGORIAS, MAX_COLUMNAS_CATEGORIAS)
}

fun columnasCategorias(anchoDp: Int): Int = columnasCategorias(anchoDp.toFloat())

fun columnasDirectos(
    anchoDisponibleDp: Float,
    anchoTarjetaDp: Float,
    separacionDp: Float,
): Int {
    if (anchoDisponibleDp <= 0f || anchoTarjetaDp <= 0f) return 1
    val separacionSegura = separacionDp.coerceAtLeast(0f)
    val paso = anchoTarjetaDp + separacionSegura
    return floor((anchoDisponibleDp + separacionSegura) / paso)
        .toInt()
        .coerceAtLeast(1)
}
