package dev.purpura.tv.ui.comun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import dev.purpura.tv.ui.theme.TextoClaro

internal const val MAXIMO_ETIQUETAS_TARJETA = 3

private val FondoEtiqueta = Color(0xFF33333B)
private val SeparacionEtiquetas = 4.dp

/**
 * Cuántas píldoras se pintan, según lo que mide cada una. Solo cuenta las que caben enteras, en orden;
 * la primera siempre cuenta (si no cabe sola, se recorta con puntos suspensivos al medirla).
 */
internal fun contarEtiquetasVisibles(
    anchos: List<Int>,
    anchoDisponible: Int,
    separacion: Int,
): Int {
    if (anchos.isEmpty() || anchoDisponible <= 0) return 0
    var usado = anchos[0].coerceAtMost(anchoDisponible)
    var visibles = 1
    for (i in 1 until anchos.size) {
        val siguiente = usado + separacion + anchos[i]
        if (siguiente > anchoDisponible) break
        usado = siguiente
        visibles++
    }
    return visibles
}

/** Una sola línea de píldoras; la altura es la que le da quien la usa, haya etiquetas o no. */
@Composable
internal fun FilaEtiquetas(
    etiquetas: List<String>,
    estilos: EstilosTarjeta,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            etiquetas.forEach { etiqueta ->
                Box(
                    modifier = Modifier
                        .height(estilos.altoEtiquetas)
                        .background(FondoEtiqueta, RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = etiqueta,
                        color = TextoClaro,
                        style = estilos.etiqueta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 7.dp),
                    )
                }
            }
        },
        modifier = modifier,
    ) { medibles, restricciones ->
        val ancho = restricciones.maxWidth
        val alto = if (restricciones.hasBoundedHeight) restricciones.maxHeight else 0
        val separacion = SeparacionEtiquetas.roundToPx()
        val restriccionHijo = Constraints(maxWidth = ancho, maxHeight = if (alto > 0) alto else Constraints.Infinity)
        val colocables = medibles.map { it.measure(restriccionHijo) }
        val visibles = contarEtiquetasVisibles(colocables.map { it.width }, ancho, separacion)
        layout(ancho, alto) {
            var x = 0
            for (i in 0 until visibles) {
                val pieza = colocables[i]
                pieza.placeRelative(x, (alto - pieza.height) / 2)
                x += pieza.width + separacion
            }
        }
    }
}
