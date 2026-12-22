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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.TamanoInterfaz
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoApp
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.EstadoApariencia
import dev.purpura.tv.ui.theme.elegirTextoSobreAcento

@Composable
internal fun SeccionApariencia(
    apariencia: EstadoApariencia,
    focoCuenta: FocusRequester,
    focosColores: Map<AcentoApp, FocusRequester>,
    focoInterruptorOled: FocusRequester,
    focosTamanos: Map<TamanoInterfaz, FocusRequester>,
    onSeleccionarAcento: (AcentoApp) -> Unit,
    onSeleccionarTamano: (TamanoInterfaz) -> Unit,
    onCambiarFondoOled: (Boolean) -> Unit,
    focoAbajoOled: FocusRequester = FocusRequester.Cancel,
    onFocoColor: () -> Unit = {},
    onFocoTamano: () -> Unit = {},
    onFocoOled: () -> Unit = {},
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
                            key(acento) {
                                val seleccionado = acento == apariencia.acento
                                val focoColor = focosColores.getValue(acento)
                                OpcionColorAcento(
                                    acento = acento,
                                    seleccionado = seleccionado,
                                    onClick = { onSeleccionarAcento(acento) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(focoColor)
                                        .onFocusChanged { estadoFoco ->
                                            if (estadoFoco.hasFocus) {
                                                onFocoColor()
                                            }
                                        }
                                        .focusProperties {
                                            up = focoCuenta
                                            down = focosTamanos.getValue(apariencia.tamanoInterfaz)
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
                }

                FilaTamanoInterfaz(
                    seleccionado = apariencia.tamanoInterfaz,
                    focos = focosTamanos,
                    focoArriba = focosColores.getValue(apariencia.acento),
                    focoAbajo = focoInterruptorOled,
                    onSeleccionar = onSeleccionarTamano,
                    onEnfocado = onFocoTamano,
                )

                FilaInterruptor(
                    titulo = stringResource(R.string.apariencia_fondo_oled),
                    descripcion = stringResource(R.string.apariencia_fondo_oled_descripcion),
                    activado = apariencia.fondoNegroOled,
                    focoInterruptor = focoInterruptorOled,
                    focoArriba = focosTamanos.getValue(apariencia.tamanoInterfaz),
                    focoAbajo = focoAbajoOled,
                    maxLineasDescripcion = 2,
                    onAlternar = { onCambiarFondoOled(!apariencia.fondoNegroOled) },
                    onEnfocado = onFocoOled,
                )
            }
        }
    }
}

@Composable
private fun FilaTamanoInterfaz(
    seleccionado: TamanoInterfaz,
    focos: Map<TamanoInterfaz, FocusRequester>,
    focoArriba: FocusRequester,
    focoAbajo: FocusRequester,
    onSeleccionar: (TamanoInterfaz) -> Unit,
    onEnfocado: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val opciones = TamanoInterfaz.entries
    val requesterFila = remember { BringIntoViewRequester() }
    var tamanoAnterior by remember { mutableStateOf(seleccionado) }
    // Al cambiar la densidad el contenido crece o se encoge y la opción enfocada puede quedar
    // fuera de la pantalla: una vez recalculados los tamaños se vuelve a traer a la vista.
    LaunchedEffect(seleccionado) {
        if (seleccionado == tamanoAnterior) return@LaunchedEffect
        tamanoAnterior = seleccionado
        withFrameNanos { }
        withFrameNanos { }
        requesterFila.bringIntoView()
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.apariencia_tamano_menus),
            style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(requesterFila)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            opciones.forEachIndexed { indice, tamano ->
                key(tamano) {
                    OpcionTamano(
                        tamano = tamano,
                        seleccionado = tamano == seleccionado,
                        onClick = { onSeleccionar(tamano) },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focos.getValue(tamano))
                            .onFocusChanged { if (it.hasFocus) onEnfocado() }
                            .focusProperties {
                                up = focoArriba
                                down = focoAbajo
                                if (indice > 0) left = focos.getValue(opciones[indice - 1])
                                right = if (indice < opciones.lastIndex) {
                                    focos.getValue(opciones[indice + 1])
                                } else {
                                    FocusRequester.Cancel
                                }
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun OpcionTamano(
    tamano: TamanoInterfaz,
    seleccionado: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val forma = RoundedCornerShape(12.dp)
    val nombre = stringResource(nombreTamanoRes(tamano))
    val estadoTexto = stringResource(
        if (seleccionado) {
            R.string.apariencia_acento_seleccionado
        } else {
            R.string.apariencia_acento_no_seleccionado
        },
    )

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
        Text(
            text = nombre,
            style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
            fontWeight = if (seleccionado) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 14.dp),
        )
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

@StringRes
internal fun nombreAcentoRes(acento: AcentoApp): Int = when (acento) {
    AcentoApp.VIOLETA -> R.string.apariencia_acento_violeta
    AcentoApp.AZUL -> R.string.apariencia_acento_azul
    AcentoApp.TURQUESA -> R.string.apariencia_acento_turquesa
    AcentoApp.VERDE -> R.string.apariencia_acento_verde
    AcentoApp.NARANJA -> R.string.apariencia_acento_naranja
    AcentoApp.ROSA -> R.string.apariencia_acento_rosa
}

@StringRes
internal fun nombreTamanoRes(tamano: TamanoInterfaz): Int = when (tamano) {
    TamanoInterfaz.COMPACTO -> R.string.apariencia_tamano_compacto
    TamanoInterfaz.NORMAL -> R.string.apariencia_tamano_normal
    TamanoInterfaz.GRANDE -> R.string.apariencia_tamano_grande
}
