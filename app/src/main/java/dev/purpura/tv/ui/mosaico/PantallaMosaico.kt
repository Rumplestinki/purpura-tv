package dev.purpura.tv.ui.mosaico

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.player.mosaico.CalidadSecundario
import dev.purpura.tv.player.mosaico.EstadoMosaico
import dev.purpura.tv.player.mosaico.EstadoRecuadro
import dev.purpura.tv.player.mosaico.PosicionSecundarios
import dev.purpura.tv.player.mosaico.RecuadroMosaico
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val FondoEtiqueta = Color(0xBD000000)
private val FondoAvisoDegradacion = Color(0xEB1A1426)
private val BordeInactivo = Color(0x28FFFFFF)

private data class VecinosFoco(
    val izquierda: FocusRequester = FocusRequester.Cancel,
    val derecha: FocusRequester = FocusRequester.Cancel,
    val arriba: FocusRequester = FocusRequester.Cancel,
    val abajo: FocusRequester = FocusRequester.Cancel,
)

@Composable
fun PantallaMosaico(
    estado: EstadoMosaico,
    playersPorLogin: Map<String, Player>,
    onIntercambiarConPrincipal: (String) -> Unit,
    onAbrirMenuPrincipal: () -> Unit,
    onCerrarMenuPrincipal: () -> Unit,
    onSiguientePosicion: () -> Unit,
    onAbrirSelectorCalidad: (String) -> Unit,
    onCerrarSelectorCalidad: () -> Unit,
    onSeleccionarCalidadSecundario: (String, CalidadSecundario) -> Unit,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val menuPrincipalAbierto = estado.menuPrincipalAbierto && estado.principal != null
    val selectorCalidadAbierto = !menuPrincipalAbierto && estado.selectorCalidadLogin != null
    val algunOverlayAbierto = menuPrincipalAbierto || selectorCalidadAbierto

    val focosPorLogin = remember { mutableMapOf<String, FocusRequester>() }
    fun focoPara(login: String): FocusRequester = focosPorLogin.getOrPut(login) { FocusRequester() }

    val ordenEstableLogins = remember { mutableListOf<String>() }
    val recuadrosPorLogin = estado.todosLosRecuadros.associateBy { it.login }
    ordenEstableLogins.removeAll { it !in recuadrosPorLogin }
    estado.todosLosRecuadros.forEach { recuadro ->
        if (recuadro.login !in ordenEstableLogins) {
            ordenEstableLogins.add(recuadro.login)
        }
    }
    val loginsOrdenados = ordenEstableLogins.toList()

    var loginEnfocado by remember { mutableStateOf<String?>(null) }
    var menuPrincipalAnterior by remember { mutableStateOf(false) }
    var loginSelectorAnterior by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = menuPrincipalAbierto) {
        onCerrarMenuPrincipal()
    }

    BackHandler(enabled = selectorCalidadAbierto) {
        onCerrarSelectorCalidad()
    }

    BackHandler(enabled = !algunOverlayAbierto) {
        onCerrar()
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        estado.principal?.let { runCatching { focoPara(it.login).requestFocus() } }
    }

    LaunchedEffect(menuPrincipalAbierto) {
        val previo = menuPrincipalAnterior
        menuPrincipalAnterior = menuPrincipalAbierto
        if (previo && !menuPrincipalAbierto) {
            withFrameNanos { }
            estado.principal?.let { runCatching { focoPara(it.login).requestFocus() } }
        }
    }

    LaunchedEffect(estado.selectorCalidadLogin) {
        val previo = loginSelectorAnterior
        loginSelectorAnterior = estado.selectorCalidadLogin
        if (previo != null && estado.selectorCalidadLogin == null && !menuPrincipalAbierto) {
            withFrameNanos { }
            val destinoLogin = if (estado.secundarios.any { it.login == previo }) {
                previo
            } else {
                estado.principal?.login
            }
            destinoLogin?.let { runCatching { focoPara(it).requestFocus() } }
        }
    }

    LaunchedEffect(estado.secundarios.size) {
        val enfocado = loginEnfocado
        if (!algunOverlayAbierto && enfocado != null && estado.buscarPorLogin(enfocado) == null) {
            loginEnfocado = null
            withFrameNanos { }
            val destinoLogin = estado.secundarios.firstOrNull()?.login ?: estado.principal?.login
            destinoLogin?.let { runCatching { focoPara(it).requestFocus() } }
        }
    }

    ProveedorDimensionesPantalla(modifier = modifier) {
        val dimensiones = LocalDimensionesPantalla.current
        val espaciado = (dimensiones.separacionTarjetas * 0.5f).coerceIn(6.dp, 12.dp)
        val esSecundarioEnfocado = loginEnfocado != null &&
            estado.secundarios.any { it.login == loginEnfocado }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FondoOled)
                .padding(espaciado),
        ) {
            val principal = estado.principal
            if (principal != null) {
                ContenedorMosaico(
                    principal = principal,
                    secundarios = estado.secundarios,
                    loginsOrdenados = loginsOrdenados,
                    recuadrosPorLogin = recuadrosPorLogin,
                    posicion = estado.posicionSecundarios,
                    espaciado = espaciado,
                    playersPorLogin = playersPorLogin,
                    habilitadoFoco = !algunOverlayAbierto,
                    focoPara = ::focoPara,
                    onFocoCambiado = { login, enfocado ->
                        if (enfocado) {
                            loginEnfocado = login
                        } else if (loginEnfocado == login) {
                            loginEnfocado = null
                        }
                    },
                    onIntercambiarConPrincipal = onIntercambiarConPrincipal,
                    onAbrirMenuPrincipal = onAbrirMenuPrincipal,
                    onAbrirSelectorCalidad = onAbrirSelectorCalidad,
                )
            }

            if (!algunOverlayAbierto && esSecundarioEnfocado) {
                val alineacionAyuda = when (estado.posicionSecundarios) {
                    PosicionSecundarios.Abajo -> Alignment.TopStart
                    PosicionSecundarios.Izquierda -> Alignment.BottomEnd
                    PosicionSecundarios.Derecha,
                    PosicionSecundarios.Arriba,
                    -> Alignment.BottomStart
                }
                Text(
                    text = stringResource(R.string.mosaico_ayuda_secundario),
                    style = MaterialTheme.typography.bodySmall.escalar(dimensiones.escalaTitulos),
                    color = TextoClaro,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(alineacionAyuda)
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

            if (menuPrincipalAbierto) {
                MenuMosaicoPrincipal(
                    posicionActual = estado.posicionSecundarios,
                    onSiguientePosicion = onSiguientePosicion,
                    onCerrar = onCerrarMenuPrincipal,
                )
            }

            val loginSelector = estado.selectorCalidadLogin
            val recuadroSelector = loginSelector?.let { estado.buscarPorLogin(it) }
            if (selectorCalidadAbierto && recuadroSelector != null && !recuadroSelector.esPrincipal) {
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

@Composable
private fun ContenedorMosaico(
    principal: RecuadroMosaico,
    secundarios: List<RecuadroMosaico>,
    loginsOrdenados: List<String>,
    recuadrosPorLogin: Map<String, RecuadroMosaico>,
    posicion: PosicionSecundarios,
    espaciado: Dp,
    playersPorLogin: Map<String, Player>,
    habilitadoFoco: Boolean,
    focoPara: (String) -> FocusRequester,
    onFocoCambiado: (String, Boolean) -> Unit,
    onIntercambiarConPrincipal: (String) -> Unit,
    onAbrirMenuPrincipal: () -> Unit,
    onAbrirSelectorCalidad: (String) -> Unit,
) {
    val focoPrincipal = focoPara(principal.login)
    val focoPrimerSecundario = secundarios.firstOrNull()?.let { focoPara(it.login) }
        ?: FocusRequester.Cancel
    val indicesSecundarios = secundarios.mapIndexed { indice, rec -> rec.login to indice }.toMap()

    Layout(
        content = {
            loginsOrdenados.forEach { login ->
                val recuadro = recuadrosPorLogin[login] ?: return@forEach
                val vecinos = calcularVecinosFoco(
                    recuadro = recuadro,
                    posicion = posicion,
                    secundarios = secundarios,
                    indiceSecundario = indicesSecundarios[login],
                    focoPrincipal = focoPrincipal,
                    focoPrimerSecundario = focoPrimerSecundario,
                    focoPara = focoPara,
                )

                key(login) {
                    RecuadroVideoMosaico(
                        recuadro = recuadro,
                        player = playersPorLogin[login],
                        habilitadoFoco = habilitadoFoco,
                        focusRequester = focoPara(login),
                        vecinosFoco = vecinos,
                        onFocoCambiado = { enfocado -> onFocoCambiado(login, enfocado) },
                        onClick = {
                            if (!recuadro.esPrincipal) {
                                onIntercambiarConPrincipal(login)
                            }
                        },
                        onAbrirMenu = {
                            if (recuadro.esPrincipal) {
                                onAbrirMenuPrincipal()
                            } else {
                                onAbrirSelectorCalidad(login)
                            }
                        },
                        modifier = Modifier.layoutId(login),
                    )
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val anchoTotal = constraints.maxWidth
        val altoTotal = constraints.maxHeight
        val disposicion = calcularDisposicionMosaico(
            anchoTotal = anchoTotal,
            altoTotal = altoTotal,
            espaciado = espaciado.roundToPx(),
            cantidadSecundarios = secundarios.size,
            posicion = posicion,
        )

        val rectangulosPorLogin = buildMap<String, RectanguloMosaico>(1 + secundarios.size) {
            put(principal.login, disposicion.principal)
            secundarios.forEachIndexed { indice, secundario ->
                disposicion.secundarios.getOrNull(indice)?.let { rect ->
                    put(secundario.login, rect)
                }
            }
        }

        val colocables = measurables.mapNotNull { measurable ->
            val login = measurable.layoutId as? String ?: return@mapNotNull null
            val rect = rectangulosPorLogin[login] ?: return@mapNotNull null
            val placeable = measurable.measure(
                Constraints.fixed(
                    width = rect.ancho.coerceAtLeast(0),
                    height = rect.alto.coerceAtLeast(0),
                ),
            )
            placeable to rect
        }

        layout(anchoTotal, altoTotal) {
            colocables.forEach { (placeable, rect) ->
                placeable.place(rect.x, rect.y)
            }
        }
    }
}

private fun calcularVecinosFoco(
    recuadro: RecuadroMosaico,
    posicion: PosicionSecundarios,
    secundarios: List<RecuadroMosaico>,
    indiceSecundario: Int?,
    focoPrincipal: FocusRequester,
    focoPrimerSecundario: FocusRequester,
    focoPara: (String) -> FocusRequester,
): VecinosFoco {
    if (recuadro.esPrincipal) {
        if (secundarios.isEmpty()) return VecinosFoco()
        return when (posicion) {
            PosicionSecundarios.Derecha -> VecinosFoco(derecha = focoPrimerSecundario)
            PosicionSecundarios.Izquierda -> VecinosFoco(izquierda = focoPrimerSecundario)
            PosicionSecundarios.Abajo -> VecinosFoco(abajo = focoPrimerSecundario)
            PosicionSecundarios.Arriba -> VecinosFoco(arriba = focoPrimerSecundario)
        }
    }

    val indice = indiceSecundario ?: return VecinosFoco()
    val anterior = if (indice > 0) {
        focoPara(secundarios[indice - 1].login)
    } else {
        FocusRequester.Cancel
    }
    val siguiente = if (indice < secundarios.lastIndex) {
        focoPara(secundarios[indice + 1].login)
    } else {
        FocusRequester.Cancel
    }

    return when (posicion) {
        PosicionSecundarios.Derecha -> VecinosFoco(
            izquierda = focoPrincipal,
            arriba = anterior,
            abajo = siguiente,
        )

        PosicionSecundarios.Izquierda -> VecinosFoco(
            derecha = focoPrincipal,
            arriba = anterior,
            abajo = siguiente,
        )

        PosicionSecundarios.Abajo -> VecinosFoco(
            arriba = focoPrincipal,
            izquierda = anterior,
            derecha = siguiente,
        )

        PosicionSecundarios.Arriba -> VecinosFoco(
            abajo = focoPrincipal,
            izquierda = anterior,
            derecha = siguiente,
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun RecuadroVideoMosaico(
    recuadro: RecuadroMosaico,
    player: Player?,
    habilitadoFoco: Boolean,
    focusRequester: FocusRequester,
    vecinosFoco: VecinosFoco,
    onFocoCambiado: (Boolean) -> Unit,
    onClick: () -> Unit,
    onAbrirMenu: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val tiempoPulsacionLargaMs = LocalViewConfiguration.current.longPressTimeoutMillis
    val scope = rememberCoroutineScope()
    val onClickActual by rememberUpdatedState(onClick)
    val onAbrirMenuActual by rememberUpdatedState(onAbrirMenu)
    var pulsacionOkActiva by remember { mutableStateOf(false) }
    var trabajoPulsacionLarga by remember { mutableStateOf<Job?>(null) }

    fun cancelarPulsacionOk() {
        trabajoPulsacionLarga?.cancel()
        trabajoPulsacionLarga = null
        pulsacionOkActiva = false
    }

    LaunchedEffect(habilitadoFoco) {
        if (!habilitadoFoco) {
            cancelarPulsacionOk()
        }
    }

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

    Surface(
        onClick = onClick,
        onLongClick = null,
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusProperties {
                canFocus = habilitadoFoco
                left = vecinosFoco.izquierda
                right = vecinosFoco.derecha
                up = vecinosFoco.arriba
                down = vecinosFoco.abajo
            }
            .onFocusChanged { estadoFoco ->
                if (!estadoFoco.isFocused) {
                    cancelarPulsacionOk()
                }
                onFocoCambiado(estadoFoco.isFocused)
            }
            .onPreviewKeyEvent { evento ->
                when {
                    onAbrirMenuActual != null && evento.key == Key.Menu -> {
                        if (evento.type == KeyEventType.KeyUp) {
                            onAbrirMenuActual?.invoke()
                        }
                        true
                    }

                    esTeclaConfirmacionMosaico(evento.key) -> {
                        when (evento.type) {
                            KeyEventType.KeyDown -> {
                                if (evento.nativeKeyEvent.repeatCount == 0 && !pulsacionOkActiva) {
                                    pulsacionOkActiva = true
                                    if (onAbrirMenuActual != null) {
                                        trabajoPulsacionLarga?.cancel()
                                        trabajoPulsacionLarga = scope.launch {
                                            delay(tiempoPulsacionLargaMs)
                                            if (pulsacionOkActiva) {
                                                pulsacionOkActiva = false
                                                onAbrirMenuActual?.invoke()
                                            }
                                        }
                                    }
                                }
                                true
                            }

                            KeyEventType.KeyUp -> {
                                val eraPulsacionCorta = pulsacionOkActiva
                                cancelarPulsacionOk()
                                if (eraPulsacionCorta) {
                                    onClickActual()
                                }
                                true
                            }

                            else -> false
                        }
                    }

                    else -> false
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
                PlayerSurface(
                    player = player,
                    surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                    modifier = Modifier.fillMaxSize(),
                )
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

private fun esTeclaConfirmacionMosaico(key: Key): Boolean =
    key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter
