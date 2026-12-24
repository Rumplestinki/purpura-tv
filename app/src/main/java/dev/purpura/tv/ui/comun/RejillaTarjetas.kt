package dev.purpura.tv.ui.comun

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp

/** Separación horizontal de una rejilla cuyas tarjetas usan [tarjetaEnRejilla]. */
internal val DimensionesPantalla.separacionRejilla: Dp
    get() = separacionTarjetas + RellenoTarjeta * 2

/**
 * Para tarjetas con `TarjetaTwitch` dentro de una rejilla: llenan la columna y su relleno sobresale
 * por los lados, así la miniatura queda alineada con los títulos. Va con [separacionRejilla].
 */
internal fun Modifier.tarjetaEnRejilla(): Modifier = sobresalirHorizontal(RellenoTarjeta)

/** Ocupa todo el ancho disponible más [extra] por cada lado, sin mover a sus vecinos. */
internal fun Modifier.sobresalirHorizontal(extra: Dp): Modifier = layout { medible, restricciones ->
    if (!restricciones.hasBoundedWidth) {
        val pieza = medible.measure(restricciones)
        return@layout layout(pieza.width, pieza.height) { pieza.place(0, 0) }
    }
    val extraPx = extra.roundToPx()
    val ancho = restricciones.maxWidth + extraPx * 2
    val pieza = medible.measure(restricciones.copy(minWidth = ancho, maxWidth = ancho))
    layout(restricciones.maxWidth, pieza.height) { pieza.place(-extraPx, 0) }
}
