package dev.purpura.tv.ui.reproductor

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.datos.chat.EsquinaChat
import dev.purpura.tv.player.EstadoAvisoCanal
import dev.purpura.tv.player.EstadoReproductor
import dev.purpura.tv.player.OpcionCalidad
import dev.purpura.tv.player.VelocidadVideo
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.calcularAnchoPanelChat
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura

private const val RELACION_VIDEO_16_9 = 16f / 9f

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaReproductor(
    canal: String,
    estado: EstadoReproductor,
    player: Player?,
    onReintentar: () -> Unit,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
    titulo: String = canal,
    mostrarChat: Boolean = true,
    permiteControlTiempo: Boolean = false,
    almacenandoBuffer: Boolean = false,
    reconectando: Boolean = false,
    capaVisible: Boolean = false,
    listaCalidadAbierta: Boolean = false,
    listaChatAbierta: Boolean = false,
    opcionesCalidad: List<OpcionCalidad> = emptyList(),
    calidadSeleccionada: OpcionCalidad = OpcionCalidad.Auto,
    posicionMs: Long = 0L,
    duracionMs: Long = 0L,
    reproduciendo: Boolean = true,
    silenciado: Boolean = false,
    avisoContinuando: String? = null,
    avisoCanal: EstadoAvisoCanal? = null,
    onMostrarCapa: () -> Unit = {},
    onAbrirListaCalidad: () -> Unit = {},
    onAbrirListaChat: () -> Unit = {},
    onSeleccionarCalidad: (OpcionCalidad) -> Unit = {},
    onAlternarPausa: () -> Unit = {},
    onAlternarSilencio: () -> Unit = {},
    onEstablecerPausa: (Boolean) -> Unit = {},
    onAvanzar: () -> Unit = {},
    onRetroceder: () -> Unit = {},
    onSaltarA: (Long) -> Unit = {},
    leerPosicionActual: () -> Long = { posicionMs },
    onActividadTecla: () -> Unit = {},
    onAtrasCapa: () -> Boolean = { false },
    viewModelChat: ViewModelChat? = null,
    viewModelEscribir: ViewModelEscribirChat? = null,
    viewModelInfoDirecto: ViewModelInfoDirecto? = null,
    onPanelEscribirAbierto: (Boolean) -> Unit = {},
    onOcultarCapa: () -> Unit = {},
    velocidad: VelocidadVideo = VelocidadVideo.X1,
    onCiclarVelocidad: () -> Unit = {},
    pausaDirecto: Boolean = false,
    onReanudarDirecto: () -> Unit = {},
) {
    val contexto = LocalContext.current
    val app = contexto.applicationContext as? PurpuraApp
    val vmChat: ViewModelChat? = if (!mostrarChat) {
        null
    } else {
        viewModelChat ?: if (app != null) {
            viewModel(
                factory = ViewModelChat.factory(
                    clienteChat = app.clienteChatTwitch,
                    preferencias = PreferenciasModoChatSharedPrefs(contexto.applicationContext),
                ),
            )
        } else {
            null
        }
    }

    val vmEscribir: ViewModelEscribirChat? = if (!mostrarChat) {
        null
    } else {
        viewModelEscribir ?: if (app != null) {
            viewModel(
                factory = ViewModelEscribirChat.factory(
                    gestorSesion = app.gestorSesion,
                    enviador = app.enviadorChat,
                ),
            )
        } else {
            null
        }
    }
    val esDirecto = mostrarChat && !permiteControlTiempo && canal.isNotBlank()

    // Flecha mantenida en una grabación: la barra va por delante y el video salta al soltar.
    val salto = rememberSaltoMantenido(
        reproduciendo = estado is EstadoReproductor.Reproduciendo,
        capaVisible = capaVisible,
        onSaltarA = onSaltarA,
        leerPosicionActual = leerPosicionActual,
    )
    val duracionActual by rememberUpdatedState(duracionMs)
    val vmInfoDirecto: ViewModelInfoDirecto? = if (!esDirecto) {
        null
    } else {
        viewModelInfoDirecto ?: if (app != null) {
            viewModel(
                factory = ViewModelInfoDirecto.factory(
                    gestorSesion = app.gestorSesion,
                    clienteHelix = app.clienteHelix,
                ),
            )
        } else {
            null
        }
    }

    LaunchedEffect(vmInfoDirecto, canal, titulo, esDirecto) {
        if (vmInfoDirecto != null && esDirecto) {
            vmInfoDirecto.alCambiarCanal(loginCanal = canal, nombreFallback = titulo)
        }
    }
    val controlesInfoDirectoVisibles =
        esDirecto && estado is EstadoReproductor.Reproduciendo && capaVisible
    LifecycleStartEffect(vmInfoDirecto, controlesInfoDirectoVisibles) {
        vmInfoDirecto?.alCambiarVisibilidadControles(controlesInfoDirectoVisibles)
        onStopOrDispose {
            vmInfoDirecto?.alCambiarVisibilidadControles(false)
        }
    }

    val estadoEscribir = vmEscribir?.estado?.collectAsState()?.value
    val panelAbierto = estadoEscribir?.abierto == true && estado is EstadoReproductor.Reproduciendo
    val tecladoVisible = WindowInsets.isImeVisible
    val teclado = LocalSoftwareKeyboardController.current

    LaunchedEffect(vmEscribir, canal) { vmEscribir?.alCambiarCanal(canal) }
    LaunchedEffect(vmEscribir, estado) {
        if (estado !is EstadoReproductor.Reproduciendo) vmEscribir?.cerrar()
    }
    LaunchedEffect(panelAbierto) { onPanelEscribirAbierto(panelAbierto) }
    DisposableEffect(Unit) { onDispose { onPanelEscribirAbierto(false) } }

    val modoChat = if (mostrarChat) {
        vmChat?.modo?.collectAsState()?.value ?: ModoChat.OCULTO
    } else {
        ModoChat.OCULTO
    }
    // Sin ser clave del efecto: cambiar de modo no debe cortar la conexión.
    val chatNecesario = rememberUpdatedState(
        esChatNecesario(
            modoChat = modoChat,
            panelEscribirAbierto = panelAbierto,
            enviandoMensaje = estadoEscribir?.enviando == true,
        ),
    )
    val debeConectarChat = mostrarChat && canal.isNotBlank() &&
        (estado is EstadoReproductor.Cargando || estado is EstadoReproductor.Reproduciendo)
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(vmChat, canal, debeConectarChat, lifecycleOwner) {
        if (vmChat == null) return@LaunchedEffect
        mantenerChatMientrasIniciado(
            lifecycle = lifecycleOwner.lifecycle,
            viewModelChat = vmChat,
            canal = canal,
            debeConectar = debeConectarChat,
            chatNecesario = snapshotFlow { chatNecesario.value },
        )
    }

    val buscando = estado is EstadoReproductor.Cargando
    val soloAudioActual = calidadSeleccionada == OpcionCalidad.SoloAudio
    // Se reinicia al abrir otro canal o título y al volver a Cargando (otro video o reintento).
    var primerFotograma by remember(canal, titulo, buscando) { mutableStateOf(false) }
    var sonando by remember(canal, titulo, buscando) { mutableStateOf(false) }
    val marcarFotograma by rememberUpdatedState({ if (!buscando) primerFotograma = true })
    val marcarSonando by rememberUpdatedState({ isPlaying: Boolean ->
        if (!buscando) sonando = isPlaying
    })
    DisposableEffect(player) {
        val oyente = object : Player.Listener {
            override fun onRenderedFirstFrame() = marcarFotograma()
            override fun onIsPlayingChanged(isPlaying: Boolean) = marcarSonando(isPlaying)
        }
        player?.addListener(oyente)
        player?.let { marcarSonando(it.isPlaying) }
        onDispose { player?.removeListener(oyente) }
    }
    val sonandoEstable = rememberActivoTrasRetraso(sonando, RETRASO_SONANDO_ESTABLE_MS)
    // Los 500 ms del anillo de búfer cuentan desde que hay algo que ver, no desde la carga inicial.
    val almacenandoTrasRetraso = rememberActivoTrasRetraso(
        almacenandoBuffer && hayAlgoQueVer(primerFotograma, sonandoEstable, soloAudioActual, sonando),
        RETRASO_ANILLO_BUFFER_MS,
    )
    val cargaVisible = decidirCargaVisible(
        buscando = buscando,
        primerFotograma = primerFotograma,
        soloAudio = soloAudioActual,
        sonando = sonando,
        sonandoEstable = sonandoEstable,
        almacenandoTrasRetraso = almacenandoTrasRetraso,
    )
    val anchoChat = vmChat?.ancho?.collectAsState()?.value ?: AnchoChat.MEDIANO
    val preferenciaEsquina = app?.preferenciaEsquinaChat
    val esquinaChat = preferenciaEsquina?.esquina?.collectAsState()?.value
        ?: EsquinaChat.PREDETERMINADA
    val ladoALado = mostrarChat && vmChat != null && modoChat == ModoChat.LADO_A_LADO

    // Un solo BackHandler: el último registrado gana, así que el orden va dentro.
    BackHandler {
        if (salto.activo) {
            // Atrás con la flecha pulsada cancela el salto; no cierra ni oculta nada más.
            salto.cancelar()
            return@BackHandler
        }
        when (
            decidirAtras(
                panelAbierto = panelAbierto,
                tecladoVisible = tecladoVisible,
                reproduciendo = estado is EstadoReproductor.Reproduciendo,
            )
        ) {
            AccionAtras.OCULTAR_TECLADO -> teclado?.hide()
            AccionAtras.CERRAR_PANEL -> vmEscribir?.cerrar()
            AccionAtras.INTENTAR_CAPA -> if (!onAtrasCapa()) onCerrar()
            AccionAtras.CERRAR_REPRODUCTOR -> onCerrar()
        }
    }

    ProveedorDimensionesPantalla(modifier = modifier) {
        val dimensiones = LocalDimensionesPantalla.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            when (estado) {
                EstadoReproductor.Cargando -> {
                    // Reserva el ancho del chat para que el anillo no salte al empezar a reproducir.
                    val reservaChat = if (ladoALado) {
                        calcularAnchoPanelChat(dimensiones.anchoPantalla, anchoChat)
                    } else {
                        0.dp
                    }
                    CargaInicial(titulo = titulo, modifier = Modifier.padding(end = reservaChat))
                }
                is EstadoReproductor.Reproduciendo -> {
                    val focoReproductor = remember { FocusRequester() }
                    val soloAudio = calidadSeleccionada == OpcionCalidad.SoloAudio
                    val letraChat = vmChat?.letra?.collectAsState()?.value ?: LetraChat.MEDIANA
                    val anchoPanelChat = calcularAnchoPanelChat(dimensiones.anchoPantalla, anchoChat)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onPreviewKeyEvent { evento ->
                                // Con el panel abierto ninguna tecla muestra controles ni pausa.
                                if (panelAbierto) return@onPreviewKeyEvent false
                                if (permiteControlTiempo) {
                                    val sentidoSalto = sentidoDeFlecha(evento.key)
                                    // Con los controles ocultos (o ya mantenida) la flecha es nuestra; con la
                                    // capa a la vista y sin salto en curso la decide la barra, si tiene el foco.
                                    if (sentidoSalto != null && (salto.activo || !capaVisible)) {
                                        when (evento.type) {
                                            KeyEventType.KeyDown -> {
                                                if (!salto.activo) onMostrarCapa()
                                                salto.alBajar(sentidoSalto, duracionActual)
                                                onActividadTecla()
                                            }

                                            KeyEventType.KeyUp -> salto.alSoltar(sentidoSalto)
                                        }
                                        return@onPreviewKeyEvent true
                                    }
                                    when (evento.key) {
                                        Key.MediaPlayPause, Key.Spacebar -> {
                                            if (evento.type == KeyEventType.KeyDown) {
                                                onAlternarPausa()
                                            }
                                            return@onPreviewKeyEvent true
                                        }

                                        Key.MediaPlay -> {
                                            if (evento.type == KeyEventType.KeyDown) {
                                                onEstablecerPausa(true)
                                            }
                                            return@onPreviewKeyEvent true
                                        }

                                        Key.MediaPause -> {
                                            if (evento.type == KeyEventType.KeyDown) {
                                                onEstablecerPausa(false)
                                            }
                                            return@onPreviewKeyEvent true
                                        }

                                        Key.MediaFastForward -> {
                                            if (evento.type == KeyEventType.KeyDown) {
                                                onAvanzar()
                                            }
                                            return@onPreviewKeyEvent true
                                        }

                                        Key.MediaRewind -> {
                                            if (evento.type == KeyEventType.KeyDown) {
                                                onRetroceder()
                                            }
                                            return@onPreviewKeyEvent true
                                        }
                                    }
                                }

                                val esOk = evento.key == Key.DirectionCenter ||
                                    evento.key == Key.Enter ||
                                    evento.key == Key.NumPadEnter
                                if (pausaDirecto && esOk) {
                                    if (evento.type == KeyEventType.KeyUp) {
                                        onReanudarDirecto()
                                    }
                                    return@onPreviewKeyEvent true
                                }
                                if (!capaVisible) {
                                    if (esOk) {
                                        if (evento.type == KeyEventType.KeyUp) {
                                            onMostrarCapa()
                                        }
                                        true
                                    } else {
                                        false
                                    }
                                } else {
                                    if (evento.type == KeyEventType.KeyDown && evento.key != Key.Back) {
                                        onActividadTecla()
                                    }
                                    false
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val paddingFinVideo = if (mostrarChat && vmChat != null && modoChat == ModoChat.LADO_A_LADO) {
                            anchoPanelChat
                        } else {
                            0.dp
                        }

                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(end = paddingFinVideo),
                            contentAlignment = Alignment.Center,
                        ) {
                            val relacionDisponible = if (maxHeight > 0.dp) {
                                maxWidth / maxHeight
                            } else {
                                RELACION_VIDEO_16_9
                            }
                            val ajustarPorAlto = relacionDisponible > RELACION_VIDEO_16_9
                            val modificadorVideo = if (mostrarChat && vmChat != null && modoChat == ModoChat.LADO_A_LADO) {
                                if (ajustarPorAlto) {
                                    Modifier
                                        .fillMaxHeight()
                                        .aspectRatio(
                                            ratio = RELACION_VIDEO_16_9,
                                            matchHeightConstraintsFirst = true,
                                        )
                                } else {
                                    Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(
                                            ratio = RELACION_VIDEO_16_9,
                                            matchHeightConstraintsFirst = false,
                                        )
                                }
                            } else {
                                Modifier.fillMaxSize()
                            }

                            Box(
                                modifier = modificadorVideo,
                                contentAlignment = Alignment.Center,
                            ) {
                                if (player != null) {
                                    PlayerSurface(
                                        player = player,
                                        surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }

                                if (soloAudio && !pausaDirecto) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black)
                                            .padding(
                                                horizontal = dimensiones.margenHorizontal,
                                                vertical = dimensiones.margenVertical,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.calidad_solo_audio),
                                            style = MaterialTheme.typography.headlineMedium.escalar(
                                                dimensiones.escalaTitulos,
                                            ),
                                            color = Color.White,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }

                                if (reconectando) {
                                    // Solo el superpuesto invade el video: en lado a lado ya lo recorta.
                                    val reservaSuperpuesto = if (modoChat == ModoChat.SUPERPUESTO) {
                                        calcularReservaLateralChat(
                                            mostrarChat = mostrarChat,
                                            tieneChat = vmChat != null,
                                            modoChat = modoChat,
                                            esquina = esquinaChat,
                                            anchoPanelChat = anchoPanelChat,
                                        )
                                    } else {
                                        ReservaLateralChat.NINGUNA
                                    }
                                    CargaReconectando(
                                        paddingInicioChat = reservaSuperpuesto.inicio,
                                        paddingFinChat = reservaSuperpuesto.fin,
                                    )
                                } else if (pausaDirecto) {
                                    IndicadorPausaDirecto()
                                } else {
                                    when (cargaVisible) {
                                        CargaVisible.INICIAL -> CargaInicial(titulo = titulo)
                                        CargaVisible.BUFFER -> CargaBuffer()
                                        CargaVisible.NINGUNA -> Unit
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = !avisoContinuando.isNullOrBlank() && !capaVisible,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(
                                    horizontal = dimensiones.margenHorizontal,
                                    vertical = dimensiones.margenVertical,
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(
                                        color = Color(0xD9121218),
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .border(
                                        border = BorderStroke(1.5.dp, AcentoPurpura),
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = avisoContinuando.orEmpty(),
                                    style = MaterialTheme.typography.titleMedium.escalar(
                                        dimensiones.escalaTitulos,
                                    ),
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                )
                            }
                        }

                        if (!capaVisible) {
                            Box(
                                modifier = Modifier
                                    .size(1.dp)
                                    .focusRequester(focoReproductor)
                                    .focusable(),
                            )
                            LaunchedEffect(panelAbierto) {
                                if (!panelAbierto) focoReproductor.requestFocus()
                            }
                        } else {
                            val reservaControles = calcularReservaLateralChat(
                                mostrarChat = mostrarChat,
                                tieneChat = vmChat != null,
                                modoChat = modoChat,
                                esquina = esquinaChat,
                                anchoPanelChat = anchoPanelChat,
                                margenSuperpuesto = dimensiones.margenHorizontal,
                            )
                            // Solo se colecta con la capa visible para no recomponer sobre el video.
                            val infoDirectoVisible = if (esDirecto) {
                                resolverInfoDirectoVisible(
                                    estadoActual = vmInfoDirecto?.estado?.collectAsState()?.value,
                                    loginCanal = canal,
                                    nombreFallback = titulo,
                                )
                            } else {
                                null
                            }
                            CapaControles(
                                canal = titulo,
                                opciones = opcionesCalidad,
                                calidadSeleccionada = calidadSeleccionada,
                                listaCalidadAbierta = listaCalidadAbierta,
                                onAbrirListaCalidad = onAbrirListaCalidad,
                                onSeleccionarCalidad = onSeleccionarCalidad,
                                mostrarChat = mostrarChat,
                                permiteControlTiempo = permiteControlTiempo,
                                posicionMs = posicionMs,
                                duracionMs = duracionMs,
                                reproduciendo = reproduciendo,
                                onAlternarPausa = onAlternarPausa,
                                salto = salto,
                                silenciado = silenciado,
                                onAlternarSilencio = onAlternarSilencio,
                                listaChatAbierta = listaChatAbierta,
                                onAbrirListaChat = onAbrirListaChat,
                                velocidad = velocidad,
                                onCiclarVelocidad = {
                                    onCiclarVelocidad()
                                    onActividadTecla()
                                },
                                modoChat = modoChat,
                                onCiclarModoChat = {
                                    vmChat?.ciclarModo()
                                    onActividadTecla()
                                },
                                anchoChat = anchoChat,
                                onCiclarAnchoChat = {
                                    vmChat?.ciclarAncho()
                                    onActividadTecla()
                                },
                                letraChat = letraChat,
                                onCiclarLetraChat = {
                                    vmChat?.ciclarLetra()
                                    onActividadTecla()
                                },
                                mostrarEscribir = vmEscribir != null && modoChat != ModoChat.OCULTO &&
                                    estadoEscribir?.haySesion == true,
                                onEscribir = {
                                    onOcultarCapa()
                                    vmEscribir?.abrir()
                                },
                                esquinaChat = esquinaChat,
                                onCiclarEsquinaChat = {
                                    preferenciaEsquina?.ciclar()
                                    onActividadTecla()
                                },
                                anchoReservadoInicio = reservaControles.inicio,
                                anchoReservadoFin = reservaControles.fin,
                                scrimAnchoCompleto = mostrarChat && vmChat != null &&
                                    modoChat == ModoChat.SUPERPUESTO,
                                infoDirecto = infoDirectoVisible,
                            )
                        }

                        // Después de la capa de controles: en superpuesto sus degradados (a todo el
                        // ancho) quedan por debajo de las letras del chat. El panel de escribir va
                        // el último, por encima del chat.
                        if (mostrarChat && vmChat != null && modoChat != ModoChat.OCULTO) {
                            PanelChatConectado(
                                viewModelChat = vmChat,
                                modo = modoChat,
                                ancho = anchoChat,
                                letra = letraChat,
                                esquina = esquinaChat,
                                modifier = Modifier.align(Alignment.CenterEnd),
                            )
                        }

                        if (panelAbierto && vmEscribir != null && estadoEscribir != null) {
                            val reservaEscribir = calcularReservaPanelEscribir(
                                paddingFinVideo = paddingFinVideo,
                                mostrarChat = mostrarChat,
                                tieneChat = vmChat != null,
                                modoChat = modoChat,
                                esquina = esquinaChat,
                                anchoPanelChat = anchoPanelChat,
                                margenSuperpuesto = dimensiones.margenHorizontal,
                            )
                            PanelEscribirChat(
                                estado = estadoEscribir,
                                onCambioTexto = vmEscribir::cambiarTexto,
                                onEnviar = vmEscribir::enviar,
                                onCancelarPermiso = vmEscribir::cerrar,
                                onReintentarPermiso = vmEscribir::reintentarPermiso,
                                // Anclado arriba: el teclado flotante de Android TV ocupa la mitad inferior
                                // y no comunica su alto, así que el panel no puede depender de insets.
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(start = reservaEscribir.inicio, end = reservaEscribir.fin)
                                    .padding(
                                        horizontal = dimensiones.margenHorizontal,
                                        vertical = dimensiones.margenVertical,
                                    )
                                    .heightIn(max = dimensiones.altoPantalla / 2 - dimensiones.margenVertical),
                            )
                        }
                    }
                }

                EstadoReproductor.Desconectado -> {
                    Text(
                        text = stringResource(R.string.reproductor_desconectado, canal),
                        style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(
                            horizontal = dimensiones.margenHorizontal,
                            vertical = dimensiones.margenVertical,
                        ),
                    )
                }

                is EstadoReproductor.Error -> {
                    val focusRequester = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        focusRequester.requestFocus()
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(
                            horizontal = dimensiones.margenHorizontal,
                            vertical = dimensiones.margenVertical,
                        ),
                    ) {
                        Text(
                            text = estado.motivo,
                            style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))
                        Button(
                            onClick = onReintentar,
                            modifier = Modifier.focusRequester(focusRequester),
                        ) {
                            Text(text = stringResource(R.string.reproductor_error_reintentar))
                        }
                    }
                }
            }

            AvisoCanal(
                aviso = avisoCanal,
                modifier = Modifier.align(Alignment.TopStart),
            )
        }
    }
}

/** Lee aquí el estado del chat para que cada tanda de mensajes recomponga solo el panel. */
@Composable
private fun PanelChatConectado(
    viewModelChat: ViewModelChat,
    modo: ModoChat,
    ancho: AnchoChat,
    letra: LetraChat,
    esquina: EsquinaChat,
    modifier: Modifier = Modifier,
) {
    val estado by viewModelChat.estado.collectAsState()
    PanelChat(
        estado = estado,
        modo = modo,
        ancho = ancho,
        letra = letra,
        esquina = esquina,
        modifier = modifier,
    )
}

internal fun resolverInfoDirectoVisible(
    estadoActual: EstadoInfoDirecto?,
    loginCanal: String,
    nombreFallback: String,
): EstadoInfoDirecto {
    val loginNormalizado = ViewModelInfoDirecto.normalizarLoginCanal(loginCanal)
    if (estadoActual != null && estadoActual.loginCanal == loginNormalizado) {
        return estadoActual
    }
    return EstadoInfoDirecto(
        loginCanal = loginNormalizado,
        nombreVisible = nombreFallback.trim().ifEmpty { loginCanal.trim() },
    )
}

internal enum class AccionAtras { OCULTAR_TECLADO, CERRAR_PANEL, INTENTAR_CAPA, CERRAR_REPRODUCTOR }

@Composable
private fun CargaReconectando(
    paddingInicioChat: Dp,
    paddingFinChat: Dp,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val texto = stringResource(R.string.reproductor_reconectando)
    val descripcion = stringResource(R.string.reproductor_reconectando_accesibilidad)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(start = paddingInicioChat, end = paddingFinChat)
            .clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = descripcion
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dimensiones.margenVertical.coerceAtMost(20.dp)),
            modifier = Modifier.padding(horizontal = dimensiones.margenHorizontal * 2),
        ) {
            AnilloCarga()
            Text(
                text = texto,
                style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Reserva el ancho del chat mientras haya panel visible para que los controles no lo pisen.
 * El panel superpuesto deja además un margen a la derecha que también cuenta como ocupado.
 */
internal fun calcularAnchoReservadoControles(
    mostrarChat: Boolean,
    tieneChat: Boolean,
    modoChat: ModoChat,
    anchoPanelChat: Dp,
    margenDerechoSuperpuesto: Dp = 0.dp,
): Dp = when {
    !mostrarChat || !tieneChat -> 0.dp
    modoChat == ModoChat.LADO_A_LADO -> anchoPanelChat.coerceAtLeast(0.dp)
    modoChat == ModoChat.SUPERPUESTO ->
        anchoPanelChat.coerceAtLeast(0.dp) + margenDerechoSuperpuesto.coerceAtLeast(0.dp)
    else -> 0.dp
}

/** Ancho que el chat ocupa en cada lado de la pantalla (inicio = izquierda, fin = derecha). */
@Immutable
internal data class ReservaLateralChat(val inicio: Dp, val fin: Dp) {
    companion object {
        val NINGUNA = ReservaLateralChat(inicio = 0.dp, fin = 0.dp)
    }
}

/**
 * Reparte [calcularAnchoReservadoControles] según el lado donde queda el chat. Lado a lado va
 * siempre a la derecha; el superpuesto va al lado de su [esquina], sea de arriba o de abajo
 * (reservar de más es seguro: nada del chat queda sobre un botón o una lista).
 */
internal fun calcularReservaLateralChat(
    mostrarChat: Boolean,
    tieneChat: Boolean,
    modoChat: ModoChat,
    esquina: EsquinaChat,
    anchoPanelChat: Dp,
    margenSuperpuesto: Dp = 0.dp,
): ReservaLateralChat {
    val total = calcularAnchoReservadoControles(
        mostrarChat = mostrarChat,
        tieneChat = tieneChat,
        modoChat = modoChat,
        anchoPanelChat = anchoPanelChat,
        margenDerechoSuperpuesto = margenSuperpuesto,
    )
    return if (modoChat == ModoChat.SUPERPUESTO && esquina.esIzquierda) {
        ReservaLateralChat(inicio = total, fin = 0.dp)
    } else {
        ReservaLateralChat(inicio = 0.dp, fin = total)
    }
}

/**
 * Lados que deja libres el panel de escribir (anclado arriba). En lado a lado respeta el video
 * ([paddingFinVideo]); con el chat superpuesto solo hace sitio si el chat está arriba, porque
 * abajo el chat ocupa media pantalla y no llega al panel.
 */
internal fun calcularReservaPanelEscribir(
    paddingFinVideo: Dp,
    mostrarChat: Boolean,
    tieneChat: Boolean,
    modoChat: ModoChat,
    esquina: EsquinaChat,
    anchoPanelChat: Dp,
    margenSuperpuesto: Dp = 0.dp,
): ReservaLateralChat = when {
    modoChat == ModoChat.SUPERPUESTO && esquina.esArriba -> calcularReservaLateralChat(
        mostrarChat = mostrarChat,
        tieneChat = tieneChat,
        modoChat = modoChat,
        esquina = esquina,
        anchoPanelChat = anchoPanelChat,
        margenSuperpuesto = margenSuperpuesto,
    )

    else -> ReservaLateralChat(inicio = 0.dp, fin = paddingFinVideo.coerceAtLeast(0.dp))
}

/** Orden de Atrás: teclado → panel → capa de controles → cerrar el reproductor. */
internal fun decidirAtras(
    panelAbierto: Boolean,
    tecladoVisible: Boolean,
    reproduciendo: Boolean,
): AccionAtras = when {
    panelAbierto && tecladoVisible -> AccionAtras.OCULTAR_TECLADO
    panelAbierto -> AccionAtras.CERRAR_PANEL
    reproduciendo -> AccionAtras.INTENTAR_CAPA
    else -> AccionAtras.CERRAR_REPRODUCTOR
}
