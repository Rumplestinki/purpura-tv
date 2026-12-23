package dev.purpura.tv.ui.mosaico

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import dev.purpura.tv.player.mosaico.CalidadPrincipal
import dev.purpura.tv.player.mosaico.CalidadSecundario
import dev.purpura.tv.player.mosaico.CanalMosaico
import dev.purpura.tv.player.mosaico.EstadoMosaico
import dev.purpura.tv.player.mosaico.EstadoRecuadro
import dev.purpura.tv.player.mosaico.MAX_DIRECTOS_MOSAICO
import dev.purpura.tv.player.mosaico.PosicionSecundarios
import dev.purpura.tv.player.mosaico.RecuadroMosaico
import dev.purpura.tv.player.mosaico.formatearEtiquetaResolucion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.pulsacionOk
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoSecundario

private val FondoAvisoDegradacion = Color(0xEB1A1426)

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
    etiquetasVisibles: () -> Boolean,
    maxRecomendado: Int,
    onOkCorto: (String) -> Unit,
    onIntercambiarConPrincipal: (String) -> Unit,
    onQuitar: (String) -> Unit,
    onReintentar: (String) -> Unit,
    onAbrirMenuOpciones: (String) -> Unit,
    onCerrarMenuOpciones: () -> Unit,
    onAbrirPanelAgregar: () -> Unit,
    onCerrarPanelAgregar: () -> Unit,
    onAgregarDirecto: (CanalMosaico) -> Unit,
    onAlternarSonido: (String) -> Unit,
    onSiguientePosicion: () -> Unit,
    onAlternarChat: () -> Unit,
    onAbrirSelectorCalidad: (String) -> Unit,
    onCerrarSelectorCalidad: () -> Unit,
    onSeleccionarCalidadPrincipal: (CalidadPrincipal) -> Unit,
    onSeleccionarCalidadSecundario: (String, CalidadSecundario) -> Unit,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val loginMenu = estado.menuOpcionesLogin
    val loginSelector = estado.selectorCalidadLogin
    val recuadroMenu = loginMenu?.let { estado.buscarPorLogin(it) }
    val recuadroSelector = loginSelector?.let { estado.buscarPorLogin(it) }
    val menuAbierto = recuadroMenu != null
    val selectorAbierto = recuadroSelector != null
    val panelAgregarAbierto = estado.panelAgregarAbierto
    val algunOverlayAbierto = menuAbierto || selectorAbierto || panelAgregarAbierto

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
    // No se borra al perder el foco: al desmontarse un recuadro, ese aviso llega antes del rescate.
    var ultimoLoginEnfocado by remember { mutableStateOf<String?>(null) }
    var overlayAnterior by remember { mutableStateOf(false) }
    var loginOrigenOverlay by remember { mutableStateOf<String?>(null) }
    var loginRecienAgregado by remember { mutableStateOf<String?>(null) }

    // Atrás: lista de calidad -> menú -> recuadro de origen -> salir (el panel tiene su BackHandler).
    BackHandler(enabled = selectorAbierto) {
        onCerrarSelectorCalidad()
    }

    BackHandler(enabled = menuAbierto && !selectorAbierto) {
        onCerrarMenuOpciones()
    }

    BackHandler(enabled = !algunOverlayAbierto) {
        onCerrar()
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        estado.principal?.let { runCatching { focoPara(it.login).requestFocus() } }
    }

    // Al cerrarse los overlays, el foco va al recuadro recién agregado o al de origen.
    LaunchedEffect(algunOverlayAbierto, loginMenu, loginSelector) {
        if (algunOverlayAbierto) {
            val origenActual = loginMenu ?: loginSelector
            if (origenActual != null) {
                loginOrigenOverlay = origenActual
            } else if (loginOrigenOverlay == null) {
                loginOrigenOverlay = loginEnfocado
            }
        } else if (overlayAnterior) {
            withFrameNanos { }
            val agregado = loginRecienAgregado
            loginRecienAgregado = null
            val origen = loginOrigenOverlay
            loginOrigenOverlay = null
            val loginAgregado = agregado?.let { buscado ->
                estado.todosLosRecuadros.firstOrNull {
                    it.login.equals(buscado, ignoreCase = true)
                }?.login
            }
            val destinoLogin = when {
                loginAgregado != null -> loginAgregado
                origen != null && estado.buscarPorLogin(origen) != null -> origen
                else -> estado.principal?.login
            }
            if (destinoLogin != null) {
                val enfocadoOk = runCatching {
                    focoPara(destinoLogin).requestFocus()
                    true
                }.getOrDefault(false)
                if (!enfocadoOk) {
                    withFrameNanos { }
                    runCatching { focoPara(destinoLogin).requestFocus() }
                }
            }
        }
        overlayAnterior = algunOverlayAbierto
    }

    // Si se quita solo el recuadro enfocado, el foco pasa a otro (al cerrar un overlay ya lo hace
    // el efecto anterior) salvo que Android ya lo haya llevado a alguno.
    LaunchedEffect(estado.secundarios.size) {
        val ultimo = ultimoLoginEnfocado
        val hayOverlay = algunOverlayAbierto || overlayAnterior
        if (!hayOverlay && ultimo != null && estado.buscarPorLogin(ultimo) == null) {
            if (loginEnfocado == ultimo) loginEnfocado = null
            withFrameNanos { }
            if (loginEnfocado == null) {
                val destinoLogin = estado.secundarios.firstOrNull()?.login ?: estado.principal?.login
                destinoLogin?.let { runCatching { focoPara(it).requestFocus() } }
            }
        }
    }

    ProveedorDimensionesPantalla(modifier = modifier) {
        val dimensiones = LocalDimensionesPantalla.current
        val espaciado = (dimensiones.separacionTarjetas * 0.5f).coerceIn(6.dp, 12.dp)
        val esSecundarioEnfocado = loginEnfocado != null &&
            estado.secundarios.any { it.login == loginEnfocado }

        // El chat va en su propia columna; el panel de agregar se pinta encima de ambos.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FondoOled),
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(espaciado),
                ) {
                    val principal = estado.principal
                    if (principal != null) {
                        ContenedorMosaico(
                            principal = principal,
                            secundarios = estado.secundarios,
                            loginsOrdenados = loginsOrdenados,
                            recuadrosPorLogin = recuadrosPorLogin,
                            posicion = estado.posicionEnUso,
                            calidadPrincipal = estado.calidadPrincipalEfectiva,
                            mosaicoSilenciado = estado.silenciado,
                            espaciado = espaciado,
                            playersPorLogin = playersPorLogin,
                            habilitadoFoco = !algunOverlayAbierto,
                            etiquetasVisibles = etiquetasVisibles,
                            focoPara = ::focoPara,
                            onFocoCambiado = { login, enfocado ->
                                if (enfocado) {
                                    loginEnfocado = login
                                    ultimoLoginEnfocado = login
                                } else if (loginEnfocado == login) {
                                    loginEnfocado = null
                                }
                            },
                            onOkCorto = onOkCorto,
                            onAbrirMenuOpciones = onAbrirMenuOpciones,
                        )
                    }

                    if (!algunOverlayAbierto && esSecundarioEnfocado) {
                        AyudaSecundario(
                            etiquetasVisibles = etiquetasVisibles,
                            posicion = estado.posicionEnUso,
                            modifier = Modifier.align(
                                when (estado.posicionEnUso) {
                                    PosicionSecundarios.Abajo -> Alignment.TopStart
                                    PosicionSecundarios.Izquierda -> Alignment.BottomEnd
                                    PosicionSecundarios.Derecha,
                                    PosicionSecundarios.Arriba,
                                    -> Alignment.BottomStart
                                },
                            ),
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

                    if (recuadroMenu != null) {
                        val etiquetaCalidadMenu = if (recuadroMenu.esPrincipal) {
                            etiquetaCalidadPrincipal(estado.calidadPrincipalEfectiva)
                        } else {
                            etiquetaCalidadSecundario(recuadroMenu.calidadEfectiva)
                        }
                        MenuOpcionesMosaico(
                            nombreCanal = recuadroMenu.nombreVisible,
                            etiquetaCalidad = etiquetaCalidadMenu,
                            tieneSonido = recuadroMenu.tieneSonido,
                            posicionActual = estado.posicionEnUso,
                            chatVisible = estado.chatVisible,
                            selectorCalidadAbierto = selectorAbierto,
                            esPrincipal = recuadroMenu.esPrincipal,
                            puedeReintentar = recuadroMenu.estaCaido,
                            mosaicoLleno = estado.todosLosRecuadros.size >= MAX_DIRECTOS_MOSAICO,
                            onReintentar = { onReintentar(recuadroMenu.login) },
                            onHacerPrincipal = { onIntercambiarConPrincipal(recuadroMenu.login) },
                            onAbrirAgregar = onAbrirPanelAgregar,
                            onQuitar = { onQuitar(recuadroMenu.login) },
                            onAbrirCalidad = { onAbrirSelectorCalidad(recuadroMenu.login) },
                            onAlternarSonido = { onAlternarSonido(recuadroMenu.login) },
                            onSiguientePosicion = onSiguientePosicion,
                            onAlternarChat = onAlternarChat,
                            onCerrar = onCerrarMenuOpciones,
                        )
                    }

                    if (recuadroSelector != null) {
                        if (recuadroSelector.esPrincipal) {
                            val opciones = recuadroSelector.calidadesPrincipalDisponibles
                            SelectorCalidadMosaico(
                                login = recuadroSelector.login,
                                nombreCanal = recuadroSelector.nombreVisible,
                                etiquetas = opciones.map { etiquetaCalidadPrincipal(it) },
                                indiceSeleccionado = opciones.indexOf(estado.calidadPrincipalEfectiva),
                                onSeleccionar = { indice ->
                                    opciones.getOrNull(indice)?.let(onSeleccionarCalidadPrincipal)
                                },
                            )
                        } else {
                            val opciones = recuadroSelector.calidadesDisponibles
                            SelectorCalidadMosaico(
                                login = recuadroSelector.login,
                                nombreCanal = recuadroSelector.nombreVisible,
                                etiquetas = opciones.map { etiquetaCalidadSecundario(it) },
                                indiceSeleccionado = opciones.indexOf(recuadroSelector.calidadEfectiva),
                                onSeleccionar = { indice ->
                                    opciones.getOrNull(indice)?.let {
                                        onSeleccionarCalidadSecundario(recuadroSelector.login, it)
                                    }
                                },
                            )
                        }
                    }
                }

                val canalChat = estado.canalChat
                if (estado.chatVisible && canalChat != null) {
                    ChatMosaico(
                        login = canalChat.login,
                        nombreCanal = canalChat.nombreVisible,
                        cubierto = panelAgregarAbierto,
                    )
                }
            }

            if (panelAgregarAbierto) {
                val loginsEnMosaico = remember(estado.todosLosRecuadros) {
                    estado.todosLosRecuadros.mapTo(mutableSetOf()) { it.login }
                }
                PanelAgregarMosaico(
                    loginsEnMosaico = loginsEnMosaico,
                    maxRecomendado = maxRecomendado,
                    onAgregar = { canal ->
                        loginRecienAgregado = canal.login.trim()
                        onAgregarDirecto(canal)
                    },
                    onCerrar = onCerrarPanelAgregar,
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
    calidadPrincipal: CalidadPrincipal,
    mosaicoSilenciado: Boolean,
    espaciado: Dp,
    playersPorLogin: Map<String, Player>,
    habilitadoFoco: Boolean,
    etiquetasVisibles: () -> Boolean,
    focoPara: (String) -> FocusRequester,
    onFocoCambiado: (String, Boolean) -> Unit,
    onOkCorto: (String) -> Unit,
    onAbrirMenuOpciones: (String) -> Unit,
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
                        calidadPrincipal = calidadPrincipal,
                        mosaicoSilenciado = mosaicoSilenciado,
                        player = playersPorLogin[login],
                        habilitadoFoco = habilitadoFoco,
                        etiquetasVisibles = etiquetasVisibles,
                        focusRequester = focoPara(login),
                        vecinosFoco = vecinos,
                        onFocoCambiado = { enfocado -> onFocoCambiado(login, enfocado) },
                        onClick = { onOkCorto(login) },
                        onAbrirMenu = { onAbrirMenuOpciones(login) },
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
    calidadPrincipal: CalidadPrincipal,
    mosaicoSilenciado: Boolean,
    player: Player?,
    habilitadoFoco: Boolean,
    etiquetasVisibles: () -> Boolean,
    focusRequester: FocusRequester,
    vecinosFoco: VecinosFoco,
    onFocoCambiado: (Boolean) -> Unit,
    onClick: () -> Unit,
    onAbrirMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val onAbrirMenuActual by rememberUpdatedState(onAbrirMenu)
    val enfocado = remember { mutableStateOf(false) }

    val forma = RoundedCornerShape(8.dp)
    val esAuto = if (recuadro.esPrincipal) {
        calidadPrincipal == CalidadPrincipal.AUTO
    } else {
        recuadro.calidadEfectiva == CalidadSecundario.AUTO
    }
    val etiquetaObjetivo = if (recuadro.esPrincipal) {
        etiquetaCalidadPrincipal(calidadPrincipal)
    } else {
        etiquetaCalidadSecundario(recuadro.calidadEfectiva)
    }
    val autoConReal = recuadro.alturaRealVideo?.takeIf { it > 0 }?.let { alto ->
        stringResource(R.string.mosaico_calidad_auto_real, "${alto}p")
    }.orEmpty()
    val textoResolucion = formatearEtiquetaResolucion(
        esAuto = esAuto,
        alturaRealVideo = recuadro.alturaRealVideo,
        etiquetaObjetivo = etiquetaObjetivo,
        etiquetaAuto = stringResource(R.string.mosaico_calidad_auto),
        formatoAutoConReal = { autoConReal },
    )
    val etiquetaAccionLarga = stringResource(R.string.mosaico_accion_opciones)
    val estadoSonido = stringResource(
        if (recuadro.tieneSonido) {
            R.string.mosaico_estado_sonido_activo
        } else {
            R.string.mosaico_estado_sonido_silencio
        },
    )
    val descripcion = stringResource(
        if (recuadro.esPrincipal) {
            R.string.mosaico_descripcion_recuadro_principal
        } else {
            R.string.mosaico_descripcion_recuadro_secundario
        },
        recuadro.nombreVisible,
        estadoSonido,
        textoResolucion,
    )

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
                enfocado.value = estadoFoco.isFocused
                onFocoCambiado(estadoFoco.isFocused)
            }
            .pulsacionOk(
                onCorta = onClick,
                onLarga = onAbrirMenu,
                habilitado = habilitadoFoco,
                etiquetaLarga = etiquetaAccionLarga,
            )
            .onPreviewKeyEvent { evento ->
                if (evento.key == Key.Menu) {
                    if (evento.type == KeyEventType.KeyUp) {
                        onAbrirMenuActual()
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
        // El borde de foco lo dibuja la capa de etiquetas para poder desvanecerlo.
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border.None,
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

            CapaEtiquetasRecuadro(
                recuadro = recuadro,
                textoResolucion = textoResolucion,
                mosaicoSilenciado = mosaicoSilenciado,
                enfocado = enfocado,
                etiquetasVisibles = etiquetasVisibles,
                forma = forma,
            )
        }
    }
}
