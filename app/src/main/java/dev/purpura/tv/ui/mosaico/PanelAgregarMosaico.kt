package dev.purpura.tv.ui.mosaico

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.DenseListItem
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.player.mosaico.CanalMosaico
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.formatearEspectadores
import dev.purpura.tv.ui.comun.ignorarOkHastaNuevaPulsacion
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario
import kotlinx.coroutines.launch

private val FondoPanelAgregar = Color(0xF0121212)
private val BordePanelAgregar = Color(0x28FFFFFF)
private val BordeCampoReposo = Color(0xFF2D2D38)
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
                    val primero = focosPorLogin[clavesLista.first()]
                    if (primero != null) {
                        runCatching { primero.requestFocus() }
                    } else {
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
            tecladoEstuvoVisible = false
            withFrameNanos { }
            runCatching { focoCampo.requestFocus() }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
            if (volverFocoACampoAlSalirEdicion) {
                withFrameNanos { }
                runCatching { focoCampo.requestFocus() }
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
            editandoCampo = false
        }
    }

    BackHandler {
        when {
            tecladoVisible || editandoCampo -> {
                keyboardController?.hide()
                volverFocoACampoAlSalirEdicion = true
                editandoCampo = false
                solicitudFocoCampo++
            }

            consulta.isNotEmpty() -> {
                loginEnfocado = null
                onLimpiarConsulta()
                solicitudFocoCampo++
            }

            else -> onCerrar()
        }
    }

    val anchoPanel = dimensiones.anchoPanelChat.coerceAtMost(dimensiones.anchoPantalla * 0.48f)
    val formaPanel = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)
    val rellenoHorizontal = (dimensiones.paddingPanel * 0.65f).coerceIn(12.dp, 20.dp)
    val rellenoVertical = (dimensiones.paddingPanel * 0.65f).coerceIn(12.dp, 20.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .ignorarOkHastaNuevaPulsacion()
            .onFocusChanged { panelTieneFoco = it.hasFocus },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Surface(
            modifier = Modifier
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
                        } else if (editandoCampo) {
                            volverFocoACampoAlSalirEdicion = false
                            editandoCampo = false
                        }
                    },
                    onActivarEdicion = {
                        focoInicialResuelto = true
                        editandoCampo = true
                    },
                    onCambioConsulta = { texto ->
                        focoInicialResuelto = true
                        onCambioConsulta(texto)
                    },
                    onConfirmarTeclado = {
                        volverFocoACampoAlSalirEdicion = true
                        editandoCampo = false
                        keyboardController?.hide()
                        onBuscarAhora()
                    },
                    onBajar = {
                        if (editandoCampo) {
                            volverFocoACampoAlSalirEdicion = false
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

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    when (estado) {
                        EstadoAgregarMosaico.Cargando -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                IndicadorCargaPanel(
                                    descripcion = stringResource(R.string.mosaico_agregar_cargando),
                                )
                                Text(
                                    text = stringResource(R.string.mosaico_agregar_cargando),
                                    style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                                    color = TextoSecundario,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        is EstadoAgregarMosaico.Lista -> ListaCanalesAgregar(
                            canales = estado.canales,
                            estadoLista = estadoLista,
                            focoCampo = focoCampo,
                            focosPorLogin = focosPorLogin,
                            onFilaEnfocada = { claveLogin, indice ->
                                loginEnfocado = claveLogin
                                indiceEnfocado = indice
                            },
                            onSeleccionarCanal = onSeleccionarCanal,
                        )

                        EstadoAgregarMosaico.NadieEnVivo -> EstadoMensajePanel(
                            mensaje = stringResource(R.string.mosaico_agregar_nadie_en_vivo),
                        )

                        EstadoAgregarMosaico.SinResultados -> EstadoMensajePanel(
                            mensaje = stringResource(R.string.mosaico_agregar_sin_resultados),
                        )

                        EstadoAgregarMosaico.SinSesion -> EstadoMensajePanel(
                            mensaje = stringResource(R.string.mosaico_agregar_sin_sesion),
                        )

                        EstadoAgregarMosaico.SesionCaducada -> EstadoMensajePanel(
                            mensaje = stringResource(R.string.mosaico_agregar_sesion_caducada),
                        )

                        is EstadoAgregarMosaico.Error -> EstadoErrorPanel(
                            mensaje = estado.mensaje,
                            focoReintentar = focoReintentar,
                            focoCampo = focoCampo,
                            onReintentar = onReintentar,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CampoBusquedaPanel(
    consulta: String,
    editando: Boolean,
    focoCampo: FocusRequester,
    puedeBajar: Boolean,
    onFocoCambiado: (Boolean) -> Unit,
    onActivarEdicion: () -> Unit,
    onCambioConsulta: (String) -> Unit,
    onConfirmarTeclado: () -> Unit,
    onBajar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val formaCampo = RoundedCornerShape(10.dp)
    var enfocado by remember { mutableStateOf(false) }
    var valorTexto by remember {
        mutableStateOf(TextFieldValue(text = consulta, selection = TextRange(consulta.length)))
    }

    if (valorTexto.text != consulta) {
        valorTexto = TextFieldValue(text = consulta, selection = TextRange(consulta.length))
    }

    val tamanoLetra = (15f * dimensiones.escalaTitulos).sp
    val altoLinea = (20f * dimensiones.escalaTitulos).sp

    if (!editando) {
        Box(
            modifier = modifier.onFocusChanged { estadoFoco ->
                enfocado = estadoFoco.hasFocus
                onFocoCambiado(estadoFoco.hasFocus)
            },
        ) {
            Surface(
                onClick = onActivarEdicion,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focoCampo)
                    .focusProperties {
                        up = FocusRequester.Cancel
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                        if (!puedeBajar) {
                            down = FocusRequester.Cancel
                        }
                    }
                    .onPreviewKeyEvent { evento ->
                        if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (evento.key) {
                            Key.DirectionDown -> {
                                if (puedeBajar) {
                                    onBajar()
                                }
                                true
                            }
                            Key.DirectionLeft,
                            Key.DirectionRight,
                            Key.DirectionUp,
                            -> true
                            else -> false
                        }
                    },
                shape = ClickableSurfaceDefaults.shape(shape = formaCampo),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = SuperficieOscura,
                    contentColor = TextoClaro,
                    focusedContainerColor = SuperficieOscura,
                    focusedContentColor = TextoClaro,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                border = ClickableSurfaceDefaults.border(
                    border = Border(
                        border = BorderStroke(1.dp, BordeCampoReposo),
                        shape = formaCampo,
                    ),
                    focusedBorder = Border(
                        border = BorderStroke(2.5.dp, AcentoPurpura),
                        shape = formaCampo,
                    ),
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_nav_buscar),
                        contentDescription = null,
                        tint = if (enfocado) AcentoPurpura else TextoSecundario,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = consulta.ifEmpty {
                            stringResource(R.string.mosaico_agregar_buscar_placeholder)
                        },
                        color = if (consulta.isEmpty()) TextoSecundario else TextoClaro,
                        fontSize = tamanoLetra,
                        lineHeight = altoLinea,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    } else {
        BasicTextField(
            value = valorTexto,
            onValueChange = { nuevo ->
                val acotado = nuevo.text.take(AgregarMosaicoViewModel.LONGITUD_MAX_CONSULTA)
                valorTexto = if (acotado.length == nuevo.text.length) {
                    nuevo
                } else {
                    nuevo.copy(
                        text = acotado,
                        selection = TextRange(acotado.length),
                    )
                }
                if (acotado != consulta) {
                    onCambioConsulta(acotado)
                }
            },
            modifier = modifier
                .focusRequester(focoCampo)
                .focusProperties {
                    up = FocusRequester.Cancel
                    left = FocusRequester.Cancel
                    right = FocusRequester.Cancel
                    if (!puedeBajar) {
                        down = FocusRequester.Cancel
                    }
                }
                .onFocusChanged { estadoFoco ->
                    enfocado = estadoFoco.isFocused
                    onFocoCambiado(estadoFoco.isFocused)
                }
                .onPreviewKeyEvent { evento ->
                    if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (evento.key) {
                        Key.DirectionUp -> true
                        Key.DirectionDown -> {
                            if (puedeBajar) {
                                onBajar()
                            }
                            true
                        }
                        Key.DirectionLeft -> {
                            valorTexto.selection.start == 0 && valorTexto.selection.end == 0
                        }
                        Key.DirectionRight -> {
                            val fin = valorTexto.text.length
                            valorTexto.selection.start == fin && valorTexto.selection.end == fin
                        }
                        else -> false
                    }
                },
            singleLine = true,
            textStyle = TextStyle(
                color = TextoClaro,
                fontSize = tamanoLetra,
                lineHeight = altoLinea,
                fontWeight = FontWeight.Normal,
            ),
            cursorBrush = SolidColor(AcentoPurpura),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onConfirmarTeclado() }),
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SuperficieOscura, formaCampo)
                        .border(
                            width = 2.5.dp,
                            color = AcentoPurpura,
                            shape = formaCampo,
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_nav_buscar),
                        contentDescription = null,
                        tint = AcentoPurpura,
                        modifier = Modifier.size(18.dp),
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (valorTexto.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.mosaico_agregar_buscar_placeholder),
                                color = TextoSecundario,
                                fontSize = tamanoLetra,
                                lineHeight = altoLinea,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                }
            },
        )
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
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ListaCanalesAgregar(
    canales: List<CanalCandidatoMosaico>,
    estadoLista: LazyListState,
    focoCampo: FocusRequester,
    focosPorLogin: MutableMap<String, FocusRequester>,
    onFilaEnfocada: (claveLogin: String, indice: Int) -> Unit,
    onSeleccionarCanal: (CanalCandidatoMosaico) -> Unit,
) {
    LazyColumn(
        state = estadoLista,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(
            items = canales,
            key = { _, canal -> canal.login.trim().lowercase() },
        ) { indice, canal ->
            val claveLogin = canal.login.trim().lowercase()
            val focoFila = remember(claveLogin) { FocusRequester() }

            DisposableEffect(claveLogin, focoFila) {
                focosPorLogin[claveLogin] = focoFila
                onDispose {
                    if (focosPorLogin[claveLogin] === focoFila) {
                        focosPorLogin.remove(claveLogin)
                    }
                }
            }

            Box(
                modifier = Modifier.onFocusChanged { estadoFoco ->
                    if (estadoFoco.hasFocus) {
                        onFilaEnfocada(claveLogin, indice)
                    }
                },
            ) {
                FilaCanalAgregar(
                    canal = canal,
                    esPrimera = indice == 0,
                    esUltima = indice == canales.lastIndex,
                    focoCampo = focoCampo,
                    onClick = { onSeleccionarCanal(canal) },
                    modifier = Modifier.focusRequester(focoFila),
                )
            }
        }
    }
}

@Composable
private fun FilaCanalAgregar(
    canal: CanalCandidatoMosaico,
    esPrimera: Boolean,
    esUltima: Boolean,
    focoCampo: FocusRequester,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subtitulo = construirSubtituloCanal(
        categoria = canal.categoria,
        espectadores = canal.espectadores,
        formatoEspectadores = { cantidad ->
            stringResource(R.string.mosaico_agregar_espectadores, cantidad)
        },
    )

    DenseListItem(
        selected = false,
        onClick = onClick,
        modifier = modifier.focusProperties {
            left = FocusRequester.Cancel
            right = FocusRequester.Cancel
            if (esPrimera) up = focoCampo
            if (esUltima) down = FocusRequester.Cancel
        },
        leadingContent = {
            ImagenCanalAgregar(
                imagenUrl = canal.imagenUrl,
                esAvatar = canal.esAvatar,
            )
        },
        headlineContent = {
            Text(
                text = canal.nombreVisible,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = subtitulo?.let { texto ->
            {
                Text(
                    text = texto,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    )
}

@Composable
private fun ImagenCanalAgregar(
    imagenUrl: String?,
    esAvatar: Boolean,
) {
    Box(
        modifier = Modifier.size(width = 52.dp, height = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (esAvatar) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(SuperficieOscura),
            ) {
                if (!imagenUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = imagenUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(4.dp))
                    .background(SuperficieOscura),
            ) {
                if (!imagenUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = imagenUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun construirSubtituloCanal(
    categoria: String,
    espectadores: Int?,
    formatoEspectadores: @Composable (String) -> String,
): String? {
    val categoriaLimpia = categoria.trim()
    val espectadoresTexto = espectadores?.let { formatearEspectadores(it) }
    return when {
        categoriaLimpia.isNotEmpty() && espectadoresTexto != null ->
            "$categoriaLimpia · $espectadoresTexto"
        categoriaLimpia.isNotEmpty() -> categoriaLimpia
        espectadoresTexto != null -> formatoEspectadores(espectadoresTexto)
        else -> null
    }
}

@Composable
private fun EstadoMensajePanel(
    mensaje: String,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = mensaje,
            style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
            color = TextoSecundario,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EstadoErrorPanel(
    mensaje: String,
    focoReintentar: FocusRequester,
    focoCampo: FocusRequester,
    onReintentar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_estado_aviso),
            contentDescription = null,
            tint = TextoSecundario,
            modifier = Modifier.size(28.dp),
        )
        Text(
            text = mensaje,
            style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
            color = TextoSecundario,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onReintentar,
            modifier = Modifier
                .focusRequester(focoReintentar)
                .focusProperties {
                    up = focoCampo
                    down = FocusRequester.Cancel
                    left = FocusRequester.Cancel
                    right = FocusRequester.Cancel
                },
            colors = ButtonDefaults.colors(
                containerColor = SuperficieOscura,
                contentColor = TextoClaro,
                focusedContainerColor = AcentoPurpura,
                focusedContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text(text = stringResource(R.string.mosaico_agregar_reintentar))
        }
    }
}

@Composable
private fun IndicadorCargaPanel(
    descripcion: String,
    modifier: Modifier = Modifier,
    tamano: Dp = 36.dp,
) {
    val transicion = rememberInfiniteTransition(label = "carga_agregar_mosaico")
    val angulo by transicion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_000, easing = LinearEasing),
        ),
        label = "angulo_carga_agregar_mosaico",
    )
    val colorPista = SuperficieOscura
    val colorAcento = AcentoPurpura
    Canvas(
        modifier = modifier
            .size(tamano)
            .semantics { contentDescription = descripcion },
    ) {
        val grosor = 3.5.dp.toPx()
        drawArc(
            color = colorPista,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
        drawArc(
            color = colorAcento,
            startAngle = angulo,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
    }
}
