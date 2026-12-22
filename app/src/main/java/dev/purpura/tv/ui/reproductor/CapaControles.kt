package dev.purpura.tv.ui.reproductor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.DenseListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.RadioButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.player.OpcionCalidad
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar

private val ScrimSuperior = Brush.verticalGradient(
    colors = listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent),
)

private val ScrimInferior = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
)

private val FondoPanelCalidad = Color(0xEB121212)
private val FondoBotonInactivo = Color(0xCC1E1E1E)

@Composable
fun CapaControles(
    canal: String,
    opciones: List<OpcionCalidad>,
    calidadSeleccionada: OpcionCalidad,
    listaCalidadAbierta: Boolean,
    onAbrirListaCalidad: () -> Unit,
    onSeleccionarCalidad: (OpcionCalidad) -> Unit,
    modifier: Modifier = Modifier,
    modoChat: ModoChat = ModoChat.LADO_A_LADO,
    onCiclarModoChat: () -> Unit = {},
) {
    val focoBotonCalidad = remember { FocusRequester() }
    val focoBotonChat = remember { FocusRequester() }
    val focoOpcionActual = remember { FocusRequester() }
    val indiceSeleccionado = remember(opciones, calidadSeleccionada) {
        opciones.indexOf(calidadSeleccionada).takeIf { it >= 0 } ?: 0
    }

    LaunchedEffect(listaCalidadAbierta) {
        withFrameNanos { }
        if (listaCalidadAbierta) {
            if (opciones.isNotEmpty()) {
                focoOpcionActual.requestFocus()
            }
        } else {
            focoBotonCalidad.requestFocus()
        }
    }

    val dimensiones = LocalDimensionesPantalla.current

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(dimensiones.altoScrimSuperior)
                .background(ScrimSuperior),
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(dimensiones.altoScrimInferior)
                .background(ScrimInferior),
        )

        Text(
            text = canal,
            style = MaterialTheme.typography.headlineMedium.escalar(dimensiones.escalaTitulos),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(
                    horizontal = dimensiones.margenHorizontal,
                    vertical = dimensiones.margenVertical,
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(
                    horizontal = dimensiones.margenHorizontal,
                    vertical = dimensiones.margenVertical,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (listaCalidadAbierta) {
                ListaOpcionesCalidad(
                    opciones = opciones,
                    calidadSeleccionada = calidadSeleccionada,
                    indiceSeleccionado = indiceSeleccionado,
                    focoOpcionActual = focoOpcionActual,
                    onSeleccionarCalidad = onSeleccionarCalidad,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                var botonCalidadEnfocado by remember { mutableStateOf(false) }
                var botonChatEnfocado by remember { mutableStateOf(false) }
                val colorFoco = MaterialTheme.colorScheme.primary
                Button(
                    onClick = onAbrirListaCalidad,
                    colors = ButtonDefaults.colors(
                        containerColor = if (botonCalidadEnfocado) colorFoco else FondoBotonInactivo,
                        contentColor = Color.White,
                        focusedContainerColor = colorFoco,
                        focusedContentColor = Color.White,
                    ),
                    modifier = Modifier
                        .focusRequester(focoBotonCalidad)
                        .focusProperties {
                            canFocus = !listaCalidadAbierta
                            right = focoBotonChat
                            left = FocusRequester.Cancel
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                        }
                        .onFocusChanged { botonCalidadEnfocado = it.isFocused },
                ) {
                    Text(
                        text = stringResource(
                            R.string.calidad_boton,
                            etiquetaOpcion(calidadSeleccionada),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Button(
                    onClick = onCiclarModoChat,
                    colors = ButtonDefaults.colors(
                        containerColor = if (botonChatEnfocado) colorFoco else FondoBotonInactivo,
                        contentColor = Color.White,
                        focusedContainerColor = colorFoco,
                        focusedContentColor = Color.White,
                    ),
                    modifier = Modifier
                        .focusRequester(focoBotonChat)
                        .focusProperties {
                            canFocus = !listaCalidadAbierta
                            left = focoBotonCalidad
                            right = FocusRequester.Cancel
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                        }
                        .onFocusChanged { botonChatEnfocado = it.isFocused },
                ) {
                    Text(
                        text = stringResource(
                            R.string.chat_boton,
                            etiquetaModoChat(modoChat),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ListaOpcionesCalidad(
    opciones: List<OpcionCalidad>,
    calidadSeleccionada: OpcionCalidad,
    indiceSeleccionado: Int,
    focoOpcionActual: FocusRequester,
    onSeleccionarCalidad: (OpcionCalidad) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Surface(
        modifier = modifier
            .widthIn(
                min = dimensiones.anchoMinSelectorCalidad,
                max = dimensiones.anchoMaxSelectorCalidad,
            )
            .heightIn(max = dimensiones.altoMaxSelectorCalidad),
        shape = RoundedCornerShape(12.dp),
        colors = SurfaceDefaults.colors(containerColor = FondoPanelCalidad),
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = 12.dp, horizontal = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.calidad_titulo_lista),
                style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )

            opciones.forEachIndexed { indice, opcion ->
                val esActual = opcion == calidadSeleccionada
                val esObjetivoFoco = indice == indiceSeleccionado
                DenseListItem(
                    selected = esActual,
                    onClick = { onSeleccionarCalidad(opcion) },
                    modifier = Modifier
                        .then(
                            if (esObjetivoFoco) {
                                Modifier.focusRequester(focoOpcionActual)
                            } else {
                                Modifier
                            },
                        )
                        .focusProperties {
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                            if (indice == 0) up = FocusRequester.Cancel
                            if (indice == opciones.lastIndex) down = FocusRequester.Cancel
                        },
                    headlineContent = {
                        Text(
                            text = etiquetaOpcion(opcion),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        RadioButton(
                            selected = esActual,
                            onClick = null,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun etiquetaOpcion(opcion: OpcionCalidad): String = when (opcion) {
    OpcionCalidad.Auto -> stringResource(R.string.calidad_auto)
    is OpcionCalidad.Fija -> opcion.etiqueta
    OpcionCalidad.SoloAudio -> stringResource(R.string.calidad_solo_audio)
}

@Composable
private fun etiquetaModoChat(modo: ModoChat): String = when (modo) {
    ModoChat.LADO_A_LADO -> stringResource(R.string.chat_modo_lado_a_lado)
    ModoChat.SUPERPUESTO -> stringResource(R.string.chat_modo_superpuesto)
    ModoChat.OCULTO -> stringResource(R.string.chat_modo_oculto)
}
