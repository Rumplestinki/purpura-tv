package dev.purpura.tv.ui.ajustes

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Switch
import androidx.tv.material3.SwitchDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoApp
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.EstadoApariencia
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoSobreAcento
import dev.purpura.tv.ui.theme.elegirTextoSobreAcento

@Composable
internal fun SeccionApariencia(
    apariencia: EstadoApariencia,
    focoCuenta: FocusRequester,
    focosColores: Map<AcentoApp, FocusRequester>,
    focoInterruptorOled: FocusRequester,
    onSeleccionarAcento: (AcentoApp) -> Unit,
    onCambiarFondoOled: (Boolean) -> Unit,
    focoAbajoOled: FocusRequester = FocusRequester.Cancel,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val colores = AcentoApp.entries

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.apariencia_seccion_titulo),
            style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = SurfaceDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(dimensiones.paddingPanel),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.apariencia_color_acento),
                        style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        colores.forEachIndexed { indice, acento ->
                            val seleccionado = acento == apariencia.acento
                            OpcionColorAcento(
                                acento = acento,
                                seleccionado = seleccionado,
                                onClick = { onSeleccionarAcento(acento) },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(focosColores.getValue(acento))
                                    .focusProperties {
                                        up = focoCuenta
                                        down = focoInterruptorOled
                                        if (indice > 0) {
                                            left = focosColores.getValue(colores[indice - 1])
                                        }
                                        right = if (indice < colores.lastIndex) {
                                            focosColores.getValue(colores[indice + 1])
                                        } else {
                                            FocusRequester.Cancel
                                        }
                                    },
                            )
                        }
                    }
                }

                FilaFondoNegroOled(
                    activado = apariencia.fondoNegroOled,
                    focoInterruptor = focoInterruptorOled,
                    focoArriba = focosColores.getValue(apariencia.acento),
                    focoAbajo = focoAbajoOled,
                    onAlternar = { onCambiarFondoOled(!apariencia.fondoNegroOled) },
                )
            }
        }
    }
}

@Composable
private fun OpcionColorAcento(
    acento: AcentoApp,
    seleccionado: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val forma = RoundedCornerShape(12.dp)
    val nombre = stringResource(nombreAcentoRes(acento))
    val estadoTexto = stringResource(
        if (seleccionado) {
            R.string.apariencia_acento_seleccionado
        } else {
            R.string.apariencia_acento_no_seleccionado
        },
    )
    val colorMarca = elegirTextoSobreAcento(acento.color)
    val tamanoCirculo = (dimensiones.altoPantalla * 0.068f).coerceIn(36.dp, 48.dp)

    Surface(
        selected = seleccionado,
        onClick = onClick,
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = nombre
            stateDescription = estadoTexto
            selected = seleccionado
        },
        shape = SelectableSurfaceDefaults.shape(shape = forma),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = AcentoTenue,
            selectedContentColor = MaterialTheme.colorScheme.onBackground,
            focusedContainerColor = MaterialTheme.colorScheme.background,
            focusedContentColor = MaterialTheme.colorScheme.onBackground,
            focusedSelectedContainerColor = AcentoTenue,
            focusedSelectedContentColor = MaterialTheme.colorScheme.onBackground,
        ),
        scale = SelectableSurfaceDefaults.scale(focusedScale = 1.06f),
        border = SelectableSurfaceDefaults.border(
            selectedBorder = Border(
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary),
                shape = forma,
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
                shape = forma,
            ),
            focusedSelectedBorder = Border(
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
                shape = forma,
            ),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(tamanoCirculo)
                    .clip(CircleShape)
                    .background(acento.color)
                    .then(
                        if (seleccionado) {
                            Modifier.border(
                                width = 2.dp,
                                color = MaterialTheme.colorScheme.border,
                                shape = CircleShape,
                            )
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (seleccionado) {
                    MarcaSeleccion(
                        color = colorMarca,
                        modifier = Modifier.size(tamanoCirculo * 0.48f),
                    )
                }
            }

            Text(
                text = nombre,
                style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                fontWeight = if (seleccionado) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MarcaSeleccion(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val grosor = (size.minDimension * 0.16f).coerceAtLeast(2.dp.toPx())
        val inicio = Offset(x = size.width * 0.16f, y = size.height * 0.52f)
        val vertice = Offset(x = size.width * 0.42f, y = size.height * 0.78f)
        val fin = Offset(x = size.width * 0.86f, y = size.height * 0.24f)
        drawLine(
            color = color,
            start = inicio,
            end = vertice,
            strokeWidth = grosor,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = vertice,
            end = fin,
            strokeWidth = grosor,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun FilaFondoNegroOled(
    activado: Boolean,
    focoInterruptor: FocusRequester,
    focoArriba: FocusRequester,
    focoAbajo: FocusRequester,
    onAlternar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val forma = RoundedCornerShape(12.dp)
    val titulo = stringResource(R.string.apariencia_fondo_oled)
    val estadoTexto = stringResource(
        if (activado) R.string.apariencia_activado else R.string.apariencia_desactivado,
    )

    Surface(
        onClick = onAlternar,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focoInterruptor)
            .focusProperties {
                up = focoArriba
                down = focoAbajo
                right = FocusRequester.Cancel
            }
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                toggleableState = ToggleableState(activado)
                contentDescription = titulo
                stateDescription = estadoTexto
            },
        shape = ClickableSurfaceDefaults.shape(shape = forma),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            focusedContainerColor = MaterialTheme.colorScheme.background,
            focusedContentColor = MaterialTheme.colorScheme.onBackground,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
                shape = forma,
            ),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = titulo,
                    style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.apariencia_fondo_oled_descripcion),
                    style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Switch(
                checked = activado,
                onCheckedChange = null,
                modifier = Modifier.focusProperties { canFocus = false },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = TextoSobreAcento,
                    checkedTrackColor = AcentoPurpura,
                    checkedBorderColor = AcentoPurpura,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = SuperficieOscura,
                    uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@StringRes
internal fun nombreAcentoRes(acento: AcentoApp): Int = when (acento) {
    AcentoApp.VIOLETA -> R.string.apariencia_acento_violeta
    AcentoApp.AZUL -> R.string.apariencia_acento_azul
    AcentoApp.TURQUESA -> R.string.apariencia_acento_turquesa
    AcentoApp.VERDE -> R.string.apariencia_acento_verde
    AcentoApp.NARANJA -> R.string.apariencia_acento_naranja
    AcentoApp.ROSA -> R.string.apariencia_acento_rosa
}
