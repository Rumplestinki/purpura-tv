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
import androidx.compose.runtime.remember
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
import dev.purpura.tv.player.mosaico.RecuadroMosaico
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.ignorarOkHastaNuevaPulsacion

private val FondoPanelMenu = Color(0xF0121212)
private val BordePanelMenu = Color(0x28FFFFFF)

@Composable
internal fun MenuMosaicoPrincipal(
    posicionActual: PosicionSecundarios,
    onSiguientePosicion: () -> Unit,
    onCerrar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focoOpcion = remember { FocusRequester() }
    val etiqueta = etiquetaPosicionSecundarios(posicionActual)

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focoOpcion.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.38f))
            .ignorarOkHastaNuevaPulsacion(),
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
                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.mosaico_menu_titulo),
                    style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )

                DenseListItem(
                    selected = false,
                    onClick = onSiguientePosicion,
                    modifier = Modifier
                        .focusRequester(focoOpcion)
                        .focusProperties {
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                        }
                        .onPreviewKeyEvent { evento ->
                            if (evento.key == Key.Menu) {
                                if (evento.type == KeyEventType.KeyUp) {
                                    onCerrar()
                                }
                                true
                            } else {
                                false
                            }
                        },
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.mosaico_opcion_posicion, etiqueta),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = {
                        Text(
                            text = stringResource(R.string.mosaico_opcion_posicion_ayuda),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
    }
}

@Composable
internal fun SelectorCalidadSecundario(
    recuadro: RecuadroMosaico,
    onSeleccionar: (CalidadSecundario) -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val opciones = recuadro.calidadesDisponibles
    val actual = recuadro.calidadEfectiva
    val focoOpcionActual = remember { FocusRequester() }
    val indiceActual = remember(opciones, actual) {
        opciones.indexOf(actual).takeIf { it >= 0 } ?: 0
    }

    LaunchedEffect(recuadro.login, opciones) {
        withFrameNanos { }
        runCatching { focoOpcionActual.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .ignorarOkHastaNuevaPulsacion(recuadro.login),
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
                    text = stringResource(R.string.mosaico_selector_calidad_titulo, recuadro.nombreVisible),
                    style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )

                opciones.forEachIndexed { indice, opcion ->
                    val seleccionada = opcion == actual
                    val esFocoInicial = indice == indiceActual
                    DenseListItem(
                        selected = seleccionada,
                        onClick = { onSeleccionar(opcion) },
                        modifier = Modifier
                            .then(
                                if (esFocoInicial) {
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
                                text = etiquetaCalidadSecundario(opcion),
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
