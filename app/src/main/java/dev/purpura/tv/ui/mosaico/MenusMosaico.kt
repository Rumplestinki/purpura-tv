package dev.purpura.tv.ui.mosaico

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.DenseListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.RadioButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.player.mosaico.CalidadSecundario
import dev.purpura.tv.player.mosaico.PosicionSecundarios
import dev.purpura.tv.player.mosaico.CalidadPrincipal
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.ignorarOkHastaNuevaPulsacion

private val FondoPanelMenu = Color(0xF0121212)
private val BordePanelMenu = Color(0x28FFFFFF)

@Composable
internal fun MenuOpcionesMosaico(
    nombreCanal: String,
    etiquetaCalidad: String,
    tieneSonido: Boolean,
    posicionActual: PosicionSecundarios,
    chatVisible: Boolean,
    selectorCalidadAbierto: Boolean,
    esPrincipal: Boolean,
    onHacerPrincipal: () -> Unit,
    onQuitar: () -> Unit,
    onAbrirCalidad: () -> Unit,
    onAlternarSonido: () -> Unit,
    onSiguientePosicion: () -> Unit,
    onAlternarChat: () -> Unit,
    onCerrar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focoCalidad = remember { FocusRequester() }
    val etiquetaPosicion = etiquetaPosicionSecundarios(posicionActual)
    var selectorAnterior by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focoCalidad.requestFocus() }
    }

    // Al volver de la lista de calidad el foco regresa a la fila «Calidad».
    LaunchedEffect(selectorCalidadAbierto) {
        val previo = selectorAnterior
        selectorAnterior = selectorCalidadAbierto
        if (previo && !selectorCalidadAbierto) {
            withFrameNanos { }
            runCatching { focoCalidad.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.38f))
            .ignorarOkHastaNuevaPulsacion()
            .onPreviewKeyEvent { evento ->
                if (evento.key == Key.Menu && !selectorCalidadAbierto) {
                    if (evento.type == KeyEventType.KeyUp) {
                        onCerrar()
                    }
                    true
                } else {
                    false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(
                    min = dimensiones.anchoMinSelectorCalidad,
                    max = dimensiones.anchoMaxSelectorCalidad,
                )
                .heightIn(max = dimensiones.altoMaxSelectorCalidad),
            shape = RoundedCornerShape(12.dp),
            colors = SurfaceDefaults.colors(containerColor = FondoPanelMenu),
            border = Border(
                border = BorderStroke(1.dp, BordePanelMenu),
                shape = RoundedCornerShape(12.dp),
            ),
        ) {
            Column(
                modifier = Modifier
                    .padding(vertical = 12.dp, horizontal = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.mosaico_menu_opciones_titulo, nombreCanal),
                    style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )

                FilaOpcionMosaico(
                    titulo = stringResource(R.string.mosaico_opcion_calidad, etiquetaCalidad),
                    ayuda = stringResource(R.string.mosaico_opcion_calidad_ayuda),
                    habilitadoFoco = !selectorCalidadAbierto,
                    esPrimera = true,
                    esUltima = false,
                    onClick = onAbrirCalidad,
                    modifier = Modifier.focusRequester(focoCalidad),
                )
                FilaOpcionMosaico(
                    titulo = stringResource(
                        if (tieneSonido) {
                            R.string.mosaico_opcion_sonido_activado
                        } else {
                            R.string.mosaico_opcion_sonido_silenciado
                        },
                    ),
                    ayuda = stringResource(
                        if (tieneSonido) {
                            R.string.mosaico_opcion_sonido_silenciar_ayuda
                        } else {
                            R.string.mosaico_opcion_sonido_activar_ayuda
                        },
                    ),
                    habilitadoFoco = !selectorCalidadAbierto,
                    esPrimera = false,
                    esUltima = false,
                    onClick = onAlternarSonido,
                )
                FilaOpcionMosaico(
                    titulo = stringResource(R.string.mosaico_opcion_posicion, etiquetaPosicion),
                    ayuda = stringResource(R.string.mosaico_opcion_posicion_ayuda),
                    habilitadoFoco = !selectorCalidadAbierto,
                    esPrimera = false,
                    esUltima = false,
                    onClick = onSiguientePosicion,
                )
                FilaOpcionMosaico(
                    titulo = stringResource(
                        if (chatVisible) {
                            R.string.mosaico_opcion_chat_visible
                        } else {
                            R.string.mosaico_opcion_chat_oculto
                        },
                    ),
                    ayuda = stringResource(
                        if (chatVisible) {
                            R.string.mosaico_opcion_chat_ocultar_ayuda
                        } else {
                            R.string.mosaico_opcion_chat_mostrar_ayuda
                        },
                    ),
                    habilitadoFoco = !selectorCalidadAbierto,
                    esPrimera = false,
                    esUltima = false,
                    onClick = onAlternarChat,
                )
                if (!esPrincipal) {
                    FilaOpcionMosaico(
                        titulo = stringResource(R.string.mosaico_opcion_hacer_principal),
                        ayuda = stringResource(R.string.mosaico_opcion_hacer_principal_ayuda),
                        habilitadoFoco = !selectorCalidadAbierto,
                        esPrimera = false,
                        esUltima = false,
                        onClick = onHacerPrincipal,
                    )
                }
                FilaOpcionMosaico(
                    titulo = stringResource(R.string.mosaico_opcion_quitar),
                    ayuda = stringResource(R.string.mosaico_opcion_quitar_ayuda),
                    habilitadoFoco = !selectorCalidadAbierto,
                    esPrimera = false,
                    esUltima = true,
                    onClick = onQuitar,
                )
            }
        }
    }
}

@Composable
private fun FilaOpcionMosaico(
    titulo: String,
    ayuda: String,
    habilitadoFoco: Boolean,
    esPrimera: Boolean,
    esUltima: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DenseListItem(
        selected = false,
        onClick = onClick,
        modifier = modifier.focusProperties {
            canFocus = habilitadoFoco
            left = FocusRequester.Cancel
            right = FocusRequester.Cancel
            if (esPrimera) up = FocusRequester.Cancel
            if (esUltima) down = FocusRequester.Cancel
        },
        headlineContent = {
            Text(
                text = titulo,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                text = ayuda,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

/** Lista de calidad válida para cualquier recuadro (principal o secundario). */
@Composable
internal fun SelectorCalidadMosaico(
    login: String,
    nombreCanal: String,
    etiquetas: List<String>,
    indiceSeleccionado: Int,
    onSeleccionar: (Int) -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focoOpcionActual = remember { FocusRequester() }
    val indiceFoco = indiceSeleccionado.takeIf { it in etiquetas.indices } ?: 0

    LaunchedEffect(login, etiquetas) {
        withFrameNanos { }
        runCatching { focoOpcionActual.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .ignorarOkHastaNuevaPulsacion(login),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(
                    min = dimensiones.anchoMinSelectorCalidad,
                    max = dimensiones.anchoMaxSelectorCalidad,
                )
                .heightIn(max = dimensiones.altoMaxSelectorCalidad),
            shape = RoundedCornerShape(12.dp),
            colors = SurfaceDefaults.colors(containerColor = FondoPanelMenu),
        ) {
            Column(
                modifier = Modifier
                    .padding(vertical = 12.dp, horizontal = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.mosaico_selector_calidad_titulo, nombreCanal),
                    style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )

                etiquetas.forEachIndexed { indice, etiqueta ->
                    val seleccionada = indice == indiceSeleccionado
                    DenseListItem(
                        selected = seleccionada,
                        onClick = { onSeleccionar(indice) },
                        modifier = Modifier
                            .then(
                                if (indice == indiceFoco) {
                                    Modifier.focusRequester(focoOpcionActual)
                                } else {
                                    Modifier
                                },
                            )
                            .focusProperties {
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                if (indice == 0) up = FocusRequester.Cancel
                                if (indice == etiquetas.lastIndex) down = FocusRequester.Cancel
                            },
                        headlineContent = {
                            Text(
                                text = etiqueta,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            RadioButton(
                                selected = seleccionada,
                                onClick = null,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun etiquetaPosicionSecundarios(posicion: PosicionSecundarios): String = when (posicion) {
    PosicionSecundarios.Derecha -> stringResource(R.string.mosaico_posicion_derecha)
    PosicionSecundarios.Abajo -> stringResource(R.string.mosaico_posicion_abajo)
    PosicionSecundarios.Izquierda -> stringResource(R.string.mosaico_posicion_izquierda)
    PosicionSecundarios.Arriba -> stringResource(R.string.mosaico_posicion_arriba)
}

@Composable
internal fun etiquetaCalidadSecundario(calidad: CalidadSecundario): String = when (calidad) {
    CalidadSecundario.AUTO -> stringResource(R.string.mosaico_calidad_auto)
    CalidadSecundario.P360 -> stringResource(R.string.mosaico_calidad_360p)
    CalidadSecundario.P480 -> stringResource(R.string.mosaico_calidad_480p)
    CalidadSecundario.P720 -> stringResource(R.string.mosaico_calidad_720p)
}

@Composable
internal fun etiquetaCalidadPrincipal(calidad: CalidadPrincipal): String = when (calidad) {
    CalidadPrincipal.AUTO -> stringResource(R.string.mosaico_calidad_auto)
    CalidadPrincipal.P1080 -> stringResource(R.string.mosaico_calidad_1080p)
    CalidadPrincipal.P720 -> stringResource(R.string.mosaico_calidad_720p)
    CalidadPrincipal.P480 -> stringResource(R.string.mosaico_calidad_480p)
    CalidadPrincipal.P360 -> stringResource(R.string.mosaico_calidad_360p)
}
