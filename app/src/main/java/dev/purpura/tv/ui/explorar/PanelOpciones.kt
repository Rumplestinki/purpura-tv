package dev.purpura.tv.ui.explorar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Checkbox
import androidx.tv.material3.DenseListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.RadioButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.ignorarOkHastaNuevaPulsacion
import dev.purpura.tv.ui.theme.TextoSecundario

// Mismo aspecto que el panel de agregar canales del mosaico.
private val FondoPanel = Color(0xFF121212)
private val BordePanel = Color(0x28FFFFFF)
private val MargenPanel = 12.dp
private val FormaPanel = RoundedCornerShape(16.dp)
private const val OPCIONES_ANTES_DE_LA_ELEGIDA = 2

internal data class OpcionPanel(val clave: String, val texto: String, val elegida: Boolean)

/** Dónde empieza el foco: en la elegida o, si no hay, en la primera. */
internal fun indiceInicialPanel(opciones: List<OpcionPanel>): Int =
    opciones.indexOfFirst { it.elegida }.coerceAtLeast(0)

/**
 * Panel lateral derecho con una lista. Las flechas no sacan el foco de él; [onAtras] lo cierra.
 *
 * [encabezado] (un botón o un campo) queda fijo encima de la lista y recibe su foco. Con [multiple],
 * Derecha también lleva a él, para no tener que recorrer toda la lista.
 */
@Composable
internal fun PanelOpciones(
    titulo: String,
    opciones: List<OpcionPanel>,
    onElegir: (OpcionPanel) -> Unit,
    onAtras: () -> Unit,
    modifier: Modifier = Modifier,
    multiple: Boolean = false,
    aviso: String? = null,
    encabezado: (@Composable (FocusRequester) -> Unit)? = null,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focoEncabezado = remember { FocusRequester() }
    val focoOpcion = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val sinOpciones = opciones.isEmpty()
    // Solo al abrir o al llegar la lista: marcar etiquetas no debe mover el foco.
    val indiceInicial = remember(sinOpciones) { indiceInicialPanel(opciones) }

    BackHandler(onBack = onAtras)

    LaunchedEffect(sinOpciones) {
        val foco = if (sinOpciones) focoEncabezado else focoOpcion
        if (!sinOpciones) listState.scrollToItem((indiceInicial - OPCIONES_ANTES_DE_LA_ELEGIDA).coerceAtLeast(0))
        aplicarPeticionFoco(PeticionFoco.TRAS_UN_FOTOGRAMA, foco)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .ignorarOkHastaNuevaPulsacion()
            .focusProperties {
                onExit = { if (esFlecha(requestedFocusDirection)) cancelFocusChange() }
            }
            .focusGroup(),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Surface(
            modifier = Modifier
                .padding(MargenPanel)
                .width(dimensiones.anchoPanelChat.coerceAtMost(dimensiones.anchoPantalla * 0.48f))
                .fillMaxHeight()
                .semantics { paneTitle = titulo },
            shape = FormaPanel,
            colors = SurfaceDefaults.colors(containerColor = FondoPanel),
            border = Border(border = BorderStroke(1.dp, BordePanel), shape = FormaPanel),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding((dimensiones.paddingPanel * 0.65f).coerceIn(12.dp, 20.dp)),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = titulo,
                    style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                encabezado?.invoke(focoEncabezado)
                if (aviso != null) {
                    Text(
                        text = aviso,
                        style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                        color = TextoSecundario,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(opciones, key = { _, opcion -> opcion.clave }) { indice, opcion ->
                        FilaOpcion(
                            opcion = opcion,
                            multiple = multiple,
                            onClick = { onElegir(opcion) },
                            modifier = Modifier
                                .then(if (indice == indiceInicial) Modifier.focusRequester(focoOpcion) else Modifier)
                                .focusProperties {
                                    left = FocusRequester.Cancel
                                    right = if (multiple && encabezado != null) focoEncabezado else FocusRequester.Cancel
                                    if (indice == 0) {
                                        up = if (encabezado != null) focoEncabezado else FocusRequester.Cancel
                                    }
                                    if (indice == opciones.lastIndex) down = FocusRequester.Cancel
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilaOpcion(
    opcion: OpcionPanel,
    multiple: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DenseListItem(
        selected = opcion.elegida,
        onClick = onClick,
        modifier = modifier,
        headlineContent = {
            Text(text = opcion.texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = {
            if (multiple) {
                Checkbox(checked = opcion.elegida, onCheckedChange = null)
            } else {
                RadioButton(selected = opcion.elegida, onClick = null)
            }
        },
    )
}

private fun esFlecha(direccion: FocusDirection): Boolean =
    direccion == FocusDirection.Left || direccion == FocusDirection.Right ||
        direccion == FocusDirection.Up || direccion == FocusDirection.Down
