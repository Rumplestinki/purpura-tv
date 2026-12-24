package dev.purpura.tv.ui.comun

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario
import dev.purpura.tv.ui.theme.TextoSobreAcento

private val FondoPestanaReposo = Color(0xFF16161F)
private val FormaPestana = RoundedCornerShape(20.dp)

/** Hueco entre la pestaña enfocada y el borde de la barra: ahí caben el aumento y el marco del foco. */
private val MargenPestanas = 8.dp

@Immutable
data class Pestana<T>(
    val valor: T,
    val texto: String,
    val foco: FocusRequester,
)

enum class CambioPestana {
    /** Basta con llevar el foco a la pestaña. */
    AL_ENFOCAR,

    /** Solo con OK; para pestañas que cargan de la red. */
    AL_PULSAR,
}

/**
 * Cuánto se desplaza la barra para que la pestaña enfocada quede entera, con [margen] a los lados.
 * Si no cabe entera, se ve desde su principio.
 */
internal fun desplazamientoPestana(
    inicio: Float,
    ancho: Float,
    anchoVisible: Float,
    margen: Float,
): Float {
    val sobraInicio = inicio - margen
    val sobraFin = inicio + ancho + margen - anchoVisible
    return when {
        sobraInicio < 0f -> sobraInicio
        sobraFin > 0f -> minOf(sobraFin, sobraInicio)
        else -> 0f
    }
}

/**
 * Fila de pestañas. [arriba] y [abajo] dicen a dónde va el foco: `Default` deja decidir a Compose y
 * `Cancel` no lo deja salir por ahí.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun <T> BarraPestanas(
    pestanas: List<Pestana<T>>,
    activa: T,
    onSeleccionar: (T) -> Unit,
    modifier: Modifier = Modifier,
    cambio: CambioPestana = CambioPestana.AL_ENFOCAR,
    arriba: FocusRequester = FocusRequester.Default,
    abajo: FocusRequester = FocusRequester.Default,
) {
    val margenPx = with(LocalDensity.current) { MargenPestanas.toPx() }
    val acercarPestana = remember(margenPx) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                desplazamientoPestana(offset, size, containerSize, margenPx)
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides acercarPestana) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .selectableGroup()
                // El desplazamiento recorta por los lados: sin este margen cortaría el marco del foco.
                .sobresalirHorizontal(MargenPestanas)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = MargenPestanas, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            pestanas.forEachIndexed { indice, pestana ->
                Box(
                    modifier = Modifier.onFocusChanged { estadoFoco ->
                        if (estadoFoco.hasFocus && cambio == CambioPestana.AL_ENFOCAR) {
                            onSeleccionar(pestana.valor)
                        }
                    },
                ) {
                    BotonPestana(
                        texto = pestana.texto,
                        seleccionada = pestana.valor == activa,
                        onClick = { onSeleccionar(pestana.valor) },
                        modifier = Modifier
                            .focusRequester(pestana.foco)
                            .focusProperties {
                                up = arriba
                                down = abajo
                                pestanas.getOrNull(indice - 1)?.let { left = it.foco }
                                pestanas.getOrNull(indice + 1)?.let { right = it.foco }
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun BotonPestana(
    texto: String,
    seleccionada: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val escala = LocalDimensionesPantalla.current.escalaTitulos
    val bordeFoco = Border(border = BorderStroke(2.dp, Color.White), shape = FormaPestana)
    Surface(
        selected = seleccionada,
        onClick = onClick,
        modifier = modifier,
        shape = SelectableSurfaceDefaults.shape(shape = FormaPestana),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = FondoPestanaReposo,
            contentColor = TextoSecundario,
            selectedContainerColor = AcentoTenue,
            selectedContentColor = TextoClaro,
            focusedContainerColor = AcentoPurpura,
            focusedContentColor = TextoSobreAcento,
            focusedSelectedContainerColor = AcentoPurpura,
            focusedSelectedContentColor = TextoSobreAcento,
        ),
        scale = SelectableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = SelectableSurfaceDefaults.border(
            selectedBorder = Border(
                border = BorderStroke(1.5.dp, AcentoPurpuraClaro),
                shape = FormaPestana,
            ),
            focusedBorder = bordeFoco,
            focusedSelectedBorder = bordeFoco,
        ),
    ) {
        Text(
            text = texto,
            fontSize = (15f * escala).sp,
            lineHeight = (20f * escala).sp,
            fontWeight = if (seleccionada) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 640, heightDp = 80)
@Composable
private fun PreviewBarraPestanas() {
    val textos = listOf(
        "Categorías",
        "Canales en vivo",
        "Una pestaña con un nombre larguísimo que apenas cabe",
        "日本語の配信",
        "Clips",
    )
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            BarraPestanas(
                pestanas = remember { textos.map { Pestana(it, it, FocusRequester()) } },
                activa = textos[1],
                onSeleccionar = {},
                modifier = Modifier.padding(16.dp),
                cambio = CambioPestana.AL_PULSAR,
            )
        }
    }
}
