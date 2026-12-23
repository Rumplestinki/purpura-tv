package dev.purpura.tv.ui.mosaico

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.DenseListItem
import androidx.tv.material3.LocalContentColor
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
    puedeReintentar: Boolean,
    mosaicoLleno: Boolean,
    onReintentar: () -> Unit,
    onHacerPrincipal: () -> Unit,
    onAbrirAgregar: () -> Unit,
    onQuitar: () -> Unit,
    onAbrirCalidad: () -> Unit,
    onAlternarSonido: () -> Unit,
    onSiguientePosicion: () -> Unit,
    onAlternarChat: () -> Unit,
    onCerrar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focoCalidad = remember { FocusRequester() }
    val focoReintentar = remember { FocusRequester() }
    val etiquetaPosicion = etiquetaPosicionSecundarios(posicionActual)
    var selectorAnterior by remember { mutableStateOf(false) }
    val altoMaxMenu = (dimensiones.altoPantalla * 0.90f)
        .coerceAtLeast(dimensiones.altoMaxSelectorCalidad)
    val compacto = dimensiones.altoPantalla < 460.dp
    val paddingVerticalMenu = if (compacto) 6.dp else 10.dp
    val separacionFilas = if (compacto) 2.dp else 3.dp

    LaunchedEffect(Unit) {
        withFrameNanos { }
        val focoInicial = if (puedeReintentar) focoReintentar else focoCalidad
        runCatching { focoInicial.requestFocus() }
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
                .heightIn(max = altoMaxMenu),
            shape = RoundedCornerShape(12.dp),
            colors = SurfaceDefaults.colors(containerColor = FondoPanelMenu),
            border = Border(
                border = BorderStroke(1.dp, BordePanelMenu),
                shape = RoundedCornerShape(12.dp),
            ),
        ) {
            Column(
                modifier = Modifier
                    .padding(vertical = paddingVerticalMenu, horizontal = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(separacionFilas),
            ) {
                Text(
                    text = stringResource(R.string.mosaico_menu_opciones_titulo, nombreCanal),
                    style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(
                        horizontal = 14.dp,
                        vertical = if (compacto) 3.dp else 5.dp,
                    ),
                )

                if (puedeReintentar) {
                    FilaOpcionMosaico(
                        titulo = stringResource(R.string.mosaico_opcion_reintentar),
                        ayuda = stringResource(R.string.mosaico_opcion_reintentar_ayuda),
                        habilitadoFoco = !selectorCalidadAbierto,
                        esPrimera = true,
                        esUltima = false,
                        compacto = compacto,
                        onClick = onReintentar,
                        modifier = Modifier.focusRequester(focoReintentar),
                    )
                }
                FilaOpcionMosaico(
                    titulo = stringResource(R.string.mosaico_opcion_calidad, etiquetaCalidad),
                    ayuda = stringResource(R.string.mosaico_opcion_calidad_ayuda),
                    habilitadoFoco = !selectorCalidadAbierto,
                    esPrimera = !puedeReintentar,
                    esUltima = false,
                    compacto = compacto,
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
                    compacto = compacto,
                    onClick = onAlternarSonido,
                )
                FilaOpcionMosaico(
                    titulo = stringResource(R.string.mosaico_opcion_posicion, etiquetaPosicion),
                    ayuda = stringResource(R.string.mosaico_opcion_posicion_ayuda),
                    habilitadoFoco = !selectorCalidadAbierto,
                    esPrimera = false,
                    esUltima = false,
                    compacto = compacto,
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
                    compacto = compacto,
                    onClick = onAlternarChat,
                )
                if (!esPrincipal) {
                    FilaOpcionMosaico(
                        titulo = stringResource(R.string.mosaico_opcion_hacer_principal),
                        ayuda = stringResource(R.string.mosaico_opcion_hacer_principal_ayuda),
                        habilitadoFoco = !selectorCalidadAbierto,
                        esPrimera = false,
                        esUltima = false,
                        compacto = compacto,
                        onClick = onHacerPrincipal,
                    )
                }
                FilaOpcionMosaico(
                    titulo = stringResource(R.string.mosaico_opcion_agregar),
                    ayuda = stringResource(
                        if (mosaicoLleno) {
                            R.string.mosaico_opcion_agregar_lleno_ayuda
                        } else {
                            R.string.mosaico_opcion_agregar_ayuda
                        },
                    ),
                    habilitadoFoco = !selectorCalidadAbierto,
                    esPrimera = false,
                    esUltima = false,
                    compacto = compacto,
                    inactiva = mosaicoLleno,
                    onClick = { if (!mosaicoLleno) onAbrirAgregar() },
                )
                FilaOpcionMosaico(
                    titulo = stringResource(R.string.mosaico_opcion_quitar),
                    ayuda = stringResource(R.string.mosaico_opcion_quitar_ayuda),
                    habilitadoFoco = !selectorCalidadAbierto,
                    esPrimera = false,
                    esUltima = true,
                    compacto = compacto,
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
    compacto: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    inactiva: Boolean = false,
) {
    val forma = RoundedCornerShape(8.dp)
    val paddingVertical = if (compacto) 3.dp else 5.dp
    val estiloTitulo = if (compacto) {
        MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, lineHeight = 16.sp)
    } else {
        MaterialTheme.typography.titleSmall.copy(lineHeight = 18.sp)
    }
    val estiloAyuda = if (compacto) {
        MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 13.sp)
    } else {
        MaterialTheme.typography.bodySmall.copy(lineHeight = 15.sp)
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .focusProperties {
                canFocus = habilitadoFoco
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
                if (esPrimera) up = FocusRequester.Cancel
                if (esUltima) down = FocusRequester.Cancel
            },
        shape = ClickableSurfaceDefaults.shape(shape = forma),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            focusedContainerColor = MaterialTheme.colorScheme.inverseSurface,
            focusedContentColor = MaterialTheme.colorScheme.inverseOnSurface,
            pressedContainerColor = MaterialTheme.colorScheme.inverseSurface,
            pressedContentColor = MaterialTheme.colorScheme.inverseOnSurface,
        ),
        scale = ClickableSurfaceDefaults.scale(
            scale = 1f,
            focusedScale = 1.02f,
            pressedScale = 1f,
        ),
    ) {
        val colorContenido = LocalContentColor.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = paddingVertical),
        ) {
            Text(
                text = titulo,
                style = estiloTitulo,
                color = colorContenido.copy(alpha = if (inactiva) 0.55f else 1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = ayuda,
                style = estiloAyuda,
                color = colorContenido.copy(alpha = if (inactiva) 0.55f else 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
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
