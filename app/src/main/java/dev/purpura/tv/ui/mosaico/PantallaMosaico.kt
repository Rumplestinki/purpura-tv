package dev.purpura.tv.ui.mosaico

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.DenseListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.RadioButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.player.mosaico.CalidadSecundario
import dev.purpura.tv.player.mosaico.EstadoMosaico
import dev.purpura.tv.player.mosaico.EstadoRecuadro
import dev.purpura.tv.player.mosaico.MAX_DIRECTOS_MOSAICO
import dev.purpura.tv.player.mosaico.RecuadroMosaico
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private const val RELACION_VIDEO_16_9 = 16f / 9f
private const val PESO_PRINCIPAL = 0.70f
private const val PESO_SECUNDARIOS = 0.30f

private val FondoEtiqueta = Color(0xBD000000)
private val FondoPanelCalidad = Color(0xF0121212)
private val FondoAvisoDegradacion = Color(0xEB1A1426)
private val BordeInactivo = Color(0x28FFFFFF)

@Composable
fun PantallaMosaico(
    estado: EstadoMosaico,
    playersPorLogin: Map<String, Player>,
    onIntercambiarConPrincipal: (String) -> Unit,
    onAbrirSelectorCalidad: (String) -> Unit,
    onCerrarSelectorCalidad: () -> Unit,
    onSeleccionarCalidadSecundario: (String, CalidadSecundario) -> Unit,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectorAbierto = estado.selectorCalidadLogin != null
    val focoPrincipal = remember { FocusRequester() }
    val focosSecundarios = remember { List(MAX_DIRECTOS_MOSAICO - 1) { FocusRequester() } }
    var loginSecundarioEnfocado by remember { mutableStateOf<String?>(null) }
    var loginSelectorAnterior by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = selectorAbierto) {
        onCerrarSelectorCalidad()
    }

    BackHandler(enabled = !selectorAbierto) {
        onCerrar()
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focoPrincipal.requestFocus() }
    }

    LaunchedEffect(estado.selectorCalidadLogin) {
        val previo = loginSelectorAnterior
        loginSelectorAnterior = estado.selectorCalidadLogin
        if (previo != null && estado.selectorCalidadLogin == null) {
            withFrameNanos { }
            val indice = estado.secundarios.indexOfFirst { it.login == previo }
            val destino = if (indice in focosSecundarios.indices) {
                focosSecundarios[indice]
            } else {
                focoPrincipal
            }
            runCatching { destino.requestFocus() }
        }
    }

    LaunchedEffect(estado.secundarios.size) {
        val enfocado = loginSecundarioEnfocado
        if (!selectorAbierto && enfocado != null && estado.secundarios.none { it.login == enfocado }) {
            loginSecundarioEnfocado = null
            withFrameNanos { }
            val destino = if (estado.secundarios.isNotEmpty()) {
                focosSecundarios.first()
            } else {
                focoPrincipal
            }
            runCatching { destino.requestFocus() }
        }
    }

    ProveedorDimensionesPantalla(modifier = modifier) {
        val dimensiones = LocalDimensionesPantalla.current
        val espaciado = (dimensiones.separacionTarjetas * 0.5f).coerceIn(6.dp, 12.dp)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FondoOled)
                .padding(espaciado),
        ) {
            val principal = estado.principal
            if (principal != null) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(espaciado),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val pesoPrincipal = if (estado.secundarios.isEmpty()) 1f else PESO_PRINCIPAL
                    Box(
                        modifier = Modifier
                            .weight(pesoPrincipal)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        RecuadroVideoMosaico(
                            recuadro = principal,
                            player = playersPorLogin[principal.login],
                            habilitadoFoco = !selectorAbierto,
                            focusRequester = focoPrincipal,
                            focoIzquierda = FocusRequester.Cancel,
                            focoDerecha = if (estado.secundarios.isNotEmpty()) {
                                focosSecundarios.first()
                            } else {
                                FocusRequester.Cancel
                            },
                            focoArriba = FocusRequester.Cancel,
                            focoAbajo = FocusRequester.Cancel,
                            onFocoCambiado = { enfocado ->
                                if (enfocado) loginSecundarioEnfocado = null
                            },
                            onClick = {},
                            onAbrirCalidad = null,
                        )
                    }

                    if (estado.secundarios.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .weight(PESO_SECUNDARIOS)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(
                                espaciado,
                                Alignment.CenterVertically,
                            ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            estado.secundarios.forEachIndexed { indice, secundario ->
                                val focoSlot = focosSecundarios[indice]
                                val focoArriba = if (indice > 0) {
                                    focosSecundarios[indice - 1]
                                } else {
                                    FocusRequester.Cancel
                                }
                                val focoAbajo = if (indice < estado.secundarios.lastIndex) {
                                    focosSecundarios[indice + 1]
                                } else {
                                    FocusRequester.Cancel
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f, fill = estado.secundarios.size >= 3),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    RecuadroVideoMosaico(
                                        recuadro = secundario,
                                        player = playersPorLogin[secundario.login],
                                        habilitadoFoco = !selectorAbierto,
                                        focusRequester = focoSlot,
                                        focoIzquierda = focoPrincipal,
                                        focoDerecha = FocusRequester.Cancel,
                                        focoArriba = focoArriba,
                                        focoAbajo = focoAbajo,
                                        onFocoCambiado = { enfocado ->
                                            if (enfocado) {
                                                loginSecundarioEnfocado = secundario.login
                                            } else if (loginSecundarioEnfocado == secundario.login) {
                                                loginSecundarioEnfocado = null
                                            }
                                        },
                                        onClick = { onIntercambiarConPrincipal(secundario.login) },
                                        onAbrirCalidad = { onAbrirSelectorCalidad(secundario.login) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!selectorAbierto && loginSecundarioEnfocado != null) {
                Text(
                    text = stringResource(R.string.mosaico_ayuda_secundario),
                    style = MaterialTheme.typography.bodySmall.escalar(dimensiones.escalaTitulos),
                    color = TextoClaro,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .background(FondoEtiqueta, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            val aviso = estado.avisoDegradacion
            if (aviso != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = SurfaceDefaults.colors(containerColor = FondoAvisoDegradacion),
                    border = Border(
                        border = BorderStroke(1.5.dp, AcentoPurpura),
                        shape = RoundedCornerShape(10.dp),
                    ),
                ) {
                    Text(
                        text = aviso,
                        style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }

            val loginSelector = estado.selectorCalidadLogin
            val recuadroSelector = loginSelector?.let { estado.buscarPorLogin(it) }
            if (recuadroSelector != null && !recuadroSelector.esPrincipal) {
                SelectorCalidadSecundario(
                    recuadro = recuadroSelector,
                    onSeleccionar = { calidad ->
                        onSeleccionarCalidadSecundario(recuadroSelector.login, calidad)
                    },
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun RecuadroVideoMosaico(
    recuadro: RecuadroMosaico,
    player: Player?,
    habilitadoFoco: Boolean,
    focusRequester: FocusRequester,
    focoIzquierda: FocusRequester,
    focoDerecha: FocusRequester,
    focoArriba: FocusRequester,
    focoAbajo: FocusRequester,
    onFocoCambiado: (Boolean) -> Unit,
    onClick: () -> Unit,
    onAbrirCalidad: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val forma = RoundedCornerShape(8.dp)
    val etiquetaCalidad = etiquetaCalidadSecundario(recuadro.calidadEfectiva)
    val descripcion = if (recuadro.esPrincipal) {
        stringResource(R.string.mosaico_descripcion_recuadro_principal, recuadro.nombreVisible)
    } else {
        stringResource(
            R.string.mosaico_descripcion_recuadro_secundario,
            recuadro.nombreVisible,
            etiquetaCalidad,
        )
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val relacionDisponible = if (maxHeight > 0.dp) {
            maxWidth / maxHeight
        } else {
            RELACION_VIDEO_16_9
        }
        val ajustarPorAlto = relacionDisponible > RELACION_VIDEO_16_9
        val modificadorMarco = if (ajustarPorAlto) {
            Modifier
                .fillMaxHeight()
                .aspectRatio(ratio = RELACION_VIDEO_16_9, matchHeightConstraintsFirst = true)
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(ratio = RELACION_VIDEO_16_9, matchHeightConstraintsFirst = false)
        }

        Surface(
            onClick = onClick,
            onLongClick = onAbrirCalidad,
            modifier = modificadorMarco
                .focusRequester(focusRequester)
                .focusProperties {
                    canFocus = habilitadoFoco
                    left = focoIzquierda
                    right = focoDerecha
                    up = focoArriba
                    down = focoAbajo
                }
                .onFocusChanged { estadoFoco ->
                    onFocoCambiado(estadoFoco.isFocused)
                }
                .onPreviewKeyEvent { evento ->
                    if (onAbrirCalidad != null && evento.key == Key.Menu) {
                        if (evento.type == KeyEventType.KeyUp) {
                            onAbrirCalidad()
                        }
                        true
                    } else {
                        false
                    }
                }
                .semantics(mergeDescendants = true) { contentDescription = descripcion },
            shape = ClickableSurfaceDefaults.shape(shape = forma),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = SuperficieOscura,
                focusedContainerColor = SuperficieOscura,
            ),
            scale = ClickableSurfaceDefaults.scale(
                scale = 1f,
                focusedScale = 1f,
                pressedScale = 1f,
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(
                    border = BorderStroke(1.dp, BordeInactivo),
                    shape = forma,
                ),
                focusedBorder = Border(
                    border = BorderStroke(3.dp, AcentoPurpura),
                    shape = forma,
                ),
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (player != null && recuadro.estado != EstadoRecuadro.Desconectado) {
                    key(recuadro.login) {
                        PlayerSurface(
                            player = player,
                            surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                when (recuadro.estado) {
                    EstadoRecuadro.Cargando,
                    EstadoRecuadro.Buffering,
                    -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.mosaico_cargando),
                                style = MaterialTheme.typography.bodyMedium.escalar(
                                    if (recuadro.esPrincipal) dimensiones.escalaTitulos else 0.9f,
                                ),
                                color = Color.White,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    EstadoRecuadro.Desconectado -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(SuperficieOscura),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.mosaico_desconectado),
                                style = MaterialTheme.typography.titleMedium.escalar(
                                    if (recuadro.esPrincipal) dimensiones.escalaTitulos else 0.9f,
                                ),
                                color = TextoSecundario,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                    }

                    EstadoRecuadro.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(SuperficieOscura),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.mosaico_error_reproduccion),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextoSecundario,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                    }

                    EstadoRecuadro.Reproduciendo -> Unit
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .background(FondoEtiqueta, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = recuadro.nombreVisible,
                        color = Color.White,
                        fontSize = if (recuadro.esPrincipal) 14.sp else 12.sp,
                        lineHeight = if (recuadro.esPrincipal) 18.sp else 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (recuadro.esPrincipal) {
                        Text(
                            text = stringResource(R.string.mosaico_insignia_principal),
                            color = Color.White,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(AcentoPurpura, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    } else {
                        Text(
                            text = etiquetaCalidad,
                            color = TextoSecundario,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectorCalidadSecundario(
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
            .background(Color.Black.copy(alpha = 0.62f)),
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
            colors = SurfaceDefaults.colors(containerColor = FondoPanelCalidad),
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
private fun etiquetaCalidadSecundario(calidad: CalidadSecundario): String = when (calidad) {
    CalidadSecundario.AUTO -> stringResource(R.string.mosaico_calidad_auto)
    CalidadSecundario.P360 -> stringResource(R.string.mosaico_calidad_360p)
    CalidadSecundario.P480 -> stringResource(R.string.mosaico_calidad_480p)
    CalidadSecundario.P720 -> stringResource(R.string.mosaico_calidad_720p)
}
