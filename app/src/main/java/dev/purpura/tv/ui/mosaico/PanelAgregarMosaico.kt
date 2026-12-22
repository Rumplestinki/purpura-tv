package dev.purpura.tv.ui.mosaico

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Border
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.player.mosaico.CanalMosaico
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.ignorarOkHastaNuevaPulsacion
import kotlinx.coroutines.launch

private val FondoPanelAgregar = Color(0xFF121212)
private val BordePanelAgregar = Color(0x28FFFFFF)

private val MargenTarjetaAgregar = 12.dp
private val RadioTarjetaAgregar = 16.dp
private val AnchoTecladoFlotante = 420.dp
private val SeparacionTeclado = 16.dp
private val AnchoMinimoPanelAgregar = 220.dp

/**
 * Ancho de la tarjeta: el de hoy, sin pasar de que quede al menos [SeparacionTeclado] entre el
 * teclado flotante centrado y la tarjeta (que además tiene su margen derecho), y nunca menos de 220 dp.
 */
internal fun anchoPanelAgregar(anchoPanelChat: Dp, anchoPantalla: Dp): Dp {
    val deHoy = anchoPanelChat.coerceAtMost(anchoPantalla * 0.48f)
    val tope = anchoPantalla / 2f - AnchoTecladoFlotante / 2f - SeparacionTeclado - MargenTarjetaAgregar
    return deHoy.coerceAtMost(tope).coerceAtLeast(AnchoMinimoPanelAgregar)
}
private val FondoAvisoLimite = Color(0x29FFB74D)
private val BordeAvisoLimite = Color(0x66FFB74D)
private val ColorIconoAviso = Color(0xFFFFCA6B)

@Composable
internal fun PanelAgregarMosaico(
    loginsEnMosaico: Set<String>,
    maxRecomendado: Int,
    onAgregar: (CanalMosaico) -> Unit,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val app = context.applicationContext as PurpuraApp
    val viewModel: AgregarMosaicoViewModel = viewModel(
        factory = remember(app) { AgregarMosaicoViewModel.factory(app) },
    )
    val estado by viewModel.estado.collectAsState()
    val consulta by viewModel.consulta.collectAsState()
    val loginsActuales by rememberUpdatedState(loginsEnMosaico)
    val onAgregarActual by rememberUpdatedState(onAgregar)

    LaunchedEffect(Unit) {
        viewModel.alAbrir(loginsActuales)
    }

    LaunchedEffect(loginsEnMosaico) {
        viewModel.actualizarLoginsEnMosaico(loginsEnMosaico)
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.alCerrar()
        }
    }

    ContenidoPanelAgregarMosaico(
        estado = estado,
        consulta = consulta,
        mostrarAvisoLimite = loginsEnMosaico.size >= maxRecomendado,
        maxRecomendado = maxRecomendado,
        onCambioConsulta = viewModel::actualizarConsulta,
        onBuscarAhora = viewModel::buscarAhora,
        onLimpiarConsulta = viewModel::limpiarConsulta,
        onReintentar = viewModel::reintentar,
        onSeleccionarCanal = { canal ->
            viewModel.seleccionarCanal(canal, onAgregarActual)
        },
        onCerrar = onCerrar,
        modifier = modifier,
    )
}

@Composable
private fun ContenidoPanelAgregarMosaico(
    estado: EstadoAgregarMosaico,
    consulta: String,
    mostrarAvisoLimite: Boolean,
    maxRecomendado: Int,
    onCambioConsulta: (String) -> Unit,
    onBuscarAhora: () -> Unit,
    onLimpiarConsulta: () -> Unit,
    onReintentar: () -> Unit,
    onSeleccionarCanal: (CanalCandidatoMosaico) -> Unit,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val estadoLista = rememberLazyListState()

    val focoCampo = remember { FocusRequester() }
    val focoReintentar = remember { FocusRequester() }
    val focosPorLogin = remember { mutableMapOf<String, FocusRequester>() }

    var editandoCampo by remember { mutableStateOf(false) }
    var habiaEditado by remember { mutableStateOf(false) }
    var campoEnfocadoEnEdicionActual by remember { mutableStateOf(false) }
    var volverFocoACampoAlSalirEdicion by remember { mutableStateOf(true) }
    var tecladoEstuvoVisible by remember { mutableStateOf(false) }
    var campoTieneFoco by remember { mutableStateOf(false) }
    var panelTieneFoco by remember { mutableStateOf(false) }
    var focoInicialResuelto by remember { mutableStateOf(false) }
    var loginEnfocado by remember { mutableStateOf<String?>(null) }
    var indiceEnfocado by remember { mutableIntStateOf(0) }
    var solicitudFocoCampo by remember { mutableIntStateOf(0) }

    val tecladoVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val clavesLista = remember(estado) {
        (estado as? EstadoAgregarMosaico.Lista)
            ?.canales
            ?.map { it.login.trim().lowercase() }
            .orEmpty()
    }

    fun enfocarPrimeraFilaOAccion() {
        when (estado) {
            is EstadoAgregarMosaico.Lista -> {
                val primeraClave = clavesLista.firstOrNull() ?: return
                val focoDirecto = focosPorLogin[primeraClave]
                if (focoDirecto != null && runCatching { focoDirecto.requestFocus(); true }.getOrDefault(false)) {
                    return
                }
                scope.launch {
                    estadoLista.scrollToItem(0)
                    withFrameNanos { }
                    val destino = focosPorLogin[primeraClave] ?: focosPorLogin.values.firstOrNull()
                    if (destino != null) {
                        runCatching { destino.requestFocus() }
                    } else {
                        runCatching { focoCampo.requestFocus() }
                    }
                }
            }

            is EstadoAgregarMosaico.Error -> {
                runCatching { focoReintentar.requestFocus() }
            }

            else -> Unit
        }
    }

    // Al abrir, atrapa el foco en el panel inmediatamente (en el campo, sin abrir teclado).
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focoCampo.requestFocus() }
    }

    // Al llegar los primeros seguidos, lleva el foco a la primera fila si el usuario no está escribiendo.
    LaunchedEffect(estado, clavesLista) {
        if (!focoInicialResuelto) {
            if (editandoCampo || consulta.isNotEmpty()) {
                focoInicialResuelto = true
            } else if (estado !is EstadoAgregarMosaico.Cargando) {
                focoInicialResuelto = true
                withFrameNanos { }
                if (clavesLista.isNotEmpty() && !editandoCampo) {
                    val primeraClave = clavesLista.first()
                    var primero = focosPorLogin[primeraClave]
                    var enfocado = primero != null &&
                        runCatching { primero.requestFocus(); true }.getOrDefault(false)
                    if (!enfocado) {
                        withFrameNanos { }
                        if (!editandoCampo) {
                            primero = focosPorLogin[primeraClave] ?: focosPorLogin.values.firstOrNull()
                            enfocado = primero != null &&
                                runCatching { primero.requestFocus(); true }.getOrDefault(false)
                        }
                    }
                    if (!enfocado && !editandoCampo) {
                        runCatching { focoCampo.requestFocus() }
                    }
                } else {
                    runCatching { focoCampo.requestFocus() }
                }
            }
            return@LaunchedEffect
        }

        // Mientras escribe o el campo tiene foco, el foco se queda en el campo.
        if (editandoCampo || campoTieneFoco) return@LaunchedEffect

        val loginPrevio = loginEnfocado
        if (loginPrevio != null && loginPrevio !in clavesLista) {
            withFrameNanos { }
            if (editandoCampo || campoTieneFoco) return@LaunchedEffect
            if (clavesLista.isNotEmpty()) {
                val indiceCercano = indiceEnfocado.coerceIn(0, clavesLista.lastIndex)
                val claveCercana = clavesLista[indiceCercano]
                var destino = focosPorLogin[claveCercana]
                if (destino == null) {
                    estadoLista.scrollToItem(indiceCercano)
                    withFrameNanos { }
                    destino = focosPorLogin[claveCercana] ?: focosPorLogin.values.firstOrNull()
                }
                if (destino == null || !runCatching { destino.requestFocus(); true }.getOrDefault(false)) {
                    runCatching { focoCampo.requestFocus() }
                }
            } else {
                loginEnfocado = null
                val focoRespaldo = if (estado is EstadoAgregarMosaico.Error) focoReintentar else focoCampo
                if (!runCatching { focoRespaldo.requestFocus(); true }.getOrDefault(false)) {
                    runCatching { focoCampo.requestFocus() }
                }
            }
            return@LaunchedEffect
        }

        if (!panelTieneFoco) {
            withFrameNanos { }
            if (!panelTieneFoco && !editandoCampo) {
                runCatching { focoCampo.requestFocus() }
            }
        }
    }

    LaunchedEffect(solicitudFocoCampo) {
        if (solicitudFocoCampo == 0) return@LaunchedEffect
        withFrameNanos { }
        runCatching { focoCampo.requestFocus() }
    }

    LaunchedEffect(editandoCampo) {
        if (editandoCampo) {
            habiaEditado = true
            tecladoEstuvoVisible = false
            withFrameNanos { }
            runCatching { focoCampo.requestFocus() }
            if (!campoEnfocadoEnEdicionActual) {
                withFrameNanos { }
                runCatching { focoCampo.requestFocus() }
            }
            keyboardController?.show()
        } else if (habiaEditado) {
            habiaEditado = false
            campoEnfocadoEnEdicionActual = false
            keyboardController?.hide()
            if (volverFocoACampoAlSalirEdicion) {
                withFrameNanos { }
                runCatching { focoCampo.requestFocus() }
                if (!campoTieneFoco) {
                    withFrameNanos { }
                    runCatching { focoCampo.requestFocus() }
                }
            }
            volverFocoACampoAlSalirEdicion = true
        }
    }

    // Si el sistema cierra el teclado (p. ej. Atrás en el IME), sale de edición y devuelve foco al campo.
    LaunchedEffect(tecladoVisible, editandoCampo) {
        if (!editandoCampo) {
            tecladoEstuvoVisible = false
            return@LaunchedEffect
        }
        if (tecladoVisible) {
            tecladoEstuvoVisible = true
        } else if (tecladoEstuvoVisible) {
            tecladoEstuvoVisible = false
            volverFocoACampoAlSalirEdicion = true
            campoEnfocadoEnEdicionActual = false
            editandoCampo = false
        }
    }

    BackHandler {
        when (accionAtrasPanelAgregar(tecladoVisible = tecladoVisible, consulta = consulta)) {
            AccionAtrasPanelAgregar.CerrarTeclado -> {
                keyboardController?.hide()
                volverFocoACampoAlSalirEdicion = true
                campoEnfocadoEnEdicionActual = false
                editandoCampo = false
                solicitudFocoCampo++
            }

            AccionAtrasPanelAgregar.LimpiarConsulta -> {
                if (editandoCampo) {
                    keyboardController?.hide()
                    volverFocoACampoAlSalirEdicion = true
                    campoEnfocadoEnEdicionActual = false
                    editandoCampo = false
                }
                loginEnfocado = null
                onLimpiarConsulta()
                solicitudFocoCampo++
            }

            AccionAtrasPanelAgregar.CerrarPanel -> onCerrar()
        }
    }

    val anchoPanel = anchoPanelAgregar(
        anchoPanelChat = dimensiones.anchoPanelChat,
        anchoPantalla = dimensiones.anchoPantalla,
    )
    val formaPanel = RoundedCornerShape(RadioTarjetaAgregar)
    val rellenoHorizontal = (dimensiones.paddingPanel * 0.65f).coerceIn(12.dp, 20.dp)
    val rellenoVertical = (dimensiones.paddingPanel * 0.65f).coerceIn(12.dp, 20.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .ignorarOkHastaNuevaPulsacion()
            .onFocusChanged { panelTieneFoco = it.hasFocus },
        contentAlignment = Alignment.CenterEnd,
    ) {
        // Franja oscura detrás de la tarjeta: en el margen no deben verse a medias las letras del chat.
        Box(
            modifier = Modifier
                .width(anchoPanel + MargenTarjetaAgregar)
                .fillMaxHeight()
                .background(Color.Black.copy(alpha = 0.85f)),
        )
        Surface(
            modifier = Modifier
                .padding(top = MargenTarjetaAgregar, bottom = MargenTarjetaAgregar, end = MargenTarjetaAgregar)
                .width(anchoPanel)
                .fillMaxHeight(),
            shape = formaPanel,
            colors = SurfaceDefaults.colors(containerColor = FondoPanelAgregar),
            border = Border(
                border = BorderStroke(1.dp, BordePanelAgregar),
                shape = formaPanel,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = rellenoHorizontal, vertical = rellenoVertical),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.mosaico_agregar_titulo),
                    style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                CampoBusquedaPanel(
                    consulta = consulta,
                    editando = editandoCampo,
                    focoCampo = focoCampo,
                    puedeBajar = clavesLista.isNotEmpty() || estado is EstadoAgregarMosaico.Error,
                    onFocoCambiado = { enfocado ->
                        campoTieneFoco = enfocado
                        if (enfocado) {
                            loginEnfocado = null
                            if (editandoCampo) {
                                campoEnfocadoEnEdicionActual = true
                            }
                        } else if (
                            debeSalirDeEdicionAlPerderFoco(
                                editando = editandoCampo,
                                tuvoFocoEnEdicion = campoEnfocadoEnEdicionActual,
                            )
                        ) {
                            volverFocoACampoAlSalirEdicion = false
                            campoEnfocadoEnEdicionActual = false
                            editandoCampo = false
                        }
                    },
                    onActivarEdicion = {
                        focoInicialResuelto = true
                        campoEnfocadoEnEdicionActual = false
                        editandoCampo = true
                    },
                    onCambioConsulta = { texto ->
                        focoInicialResuelto = true
                        onCambioConsulta(texto)
                    },
                    onConfirmarTeclado = {
                        volverFocoACampoAlSalirEdicion = true
                        campoEnfocadoEnEdicionActual = false
                        editandoCampo = false
                        keyboardController?.hide()
                        onBuscarAhora()
                    },
                    onBajar = {
                        if (editandoCampo) {
                            volverFocoACampoAlSalirEdicion = false
                            campoEnfocadoEnEdicionActual = false
                            editandoCampo = false
                            keyboardController?.hide()
                        }
                        enfocarPrimeraFilaOAccion()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (mostrarAvisoLimite) {
                    AvisoMaximoMosaico(
                        maxRecomendado = maxRecomendado,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                ContenidoListaAgregarMosaico(
                    estado = estado,
                    estadoLista = estadoLista,
                    focoCampo = focoCampo,
                    focoReintentar = focoReintentar,
                    focosPorLogin = focosPorLogin,
                    onFilaEnfocada = { claveLogin, indice ->
                        loginEnfocado = claveLogin
                        indiceEnfocado = indice
                    },
                    onSeleccionarCanal = onSeleccionarCanal,
                    onReintentar = onReintentar,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun AvisoMaximoMosaico(
    maxRecomendado: Int,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val forma = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .background(FondoAvisoLimite, forma)
            .border(1.dp, BordeAvisoLimite, forma)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_estado_aviso),
            contentDescription = null,
            tint = ColorIconoAviso,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.mosaico_agregar_aviso_max, maxRecomendado),
            style = MaterialTheme.typography.bodySmall.escalar(dimensiones.escalaTitulos),
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun debeSalirDeEdicionAlPerderFoco(
    editando: Boolean,
    tuvoFocoEnEdicion: Boolean,
): Boolean = editando && tuvoFocoEnEdicion

internal enum class AccionAtrasPanelAgregar {
    CerrarTeclado,
    LimpiarConsulta,
    CerrarPanel,
}

internal fun accionAtrasPanelAgregar(
    tecladoVisible: Boolean,
    consulta: String,
): AccionAtrasPanelAgregar = when {
    tecladoVisible -> AccionAtrasPanelAgregar.CerrarTeclado
    consulta.isNotEmpty() -> AccionAtrasPanelAgregar.LimpiarConsulta
    else -> AccionAtrasPanelAgregar.CerrarPanel
}
