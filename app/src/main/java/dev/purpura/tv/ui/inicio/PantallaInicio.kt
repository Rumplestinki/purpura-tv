package dev.purpura.tv.ui.inicio

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.progreso.AlmacenProgreso
import dev.purpura.tv.datos.progreso.ProgresoVod
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.ignorarOkHastaNuevaPulsacion
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val FondoScrimDialogo = Color(0xB8000000)

@Composable
fun PantallaInicio(
    almacenProgreso: AlmacenProgreso,
    onAbrirVod: (ProgresoVod) -> Unit,
    onExplorarDirectos: () -> Unit,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: Boolean = false,
    solicitarFocoAlIniciar: Boolean = true,
) {
    val progresos by almacenProgreso.progresos.collectAsState()
    PantallaInicio(
        progresos = progresos,
        onAbrirVod = onAbrirVod,
        onQuitarVod = { progreso -> almacenProgreso.quitar(progreso.idVod) },
        onExplorarDirectos = onExplorarDirectos,
        modifier = modifier,
        focoInicial = focoInicial,
        focoEnMenu = focoEnMenu,
        solicitarFocoAlIniciar = solicitarFocoAlIniciar,
    )
}

@Composable
fun PantallaInicio(
    progresos: List<ProgresoVod>,
    onAbrirVod: (ProgresoVod) -> Unit,
    onQuitarVod: (ProgresoVod) -> Unit,
    onExplorarDirectos: () -> Unit,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: Boolean = false,
    solicitarFocoAlIniciar: Boolean = true,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val listState = rememberLazyListState()
    val focosActivos = remember { mutableMapOf<String, FocusRequester>() }

    var ultimoIdEnfocado by remember { mutableStateOf<String?>(null) }
    var idVodAbierto by remember { mutableStateOf<String?>(null) }
    var vodParaQuitar by remember { mutableStateOf<ProgresoVod?>(null) }
    var destinoFocoPendiente by remember { mutableStateOf<DestinoFocoTrasQuitar?>(null) }
    var contenidoTieneFoco by remember { mutableStateOf(false) }
    var enPrimerPlano by remember { mutableStateOf(true) }
    var contadorResume by remember { mutableIntStateOf(0) }
    val ventanaEnfocada = LocalWindowInfo.current.isWindowFocused

    val lifecycleOwner = LocalContext.current.buscarLifecycleOwner()
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose {}
        val observador = LifecycleEventObserver { _, evento ->
            when (evento) {
                Lifecycle.Event.ON_RESUME -> {
                    enPrimerPlano = true
                    contadorResume++
                }

                Lifecycle.Event.ON_PAUSE -> {
                    enPrimerPlano = false
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observador)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observador)
        }
    }

    if (solicitarFocoAlIniciar) {
        LaunchedEffect(focoInicial) {
            withFrameNanos { }
            runCatching { focoInicial.requestFocus() }
        }
    }

    LaunchedEffect(destinoFocoPendiente, progresos, vodParaQuitar, enPrimerPlano, ventanaEnfocada) {
        val destino = destinoFocoPendiente ?: return@LaunchedEffect
        if (vodParaQuitar != null || !enPrimerPlano || !ventanaEnfocada) return@LaunchedEffect
        when (destino) {
            DestinoFocoTrasQuitar.EstadoVacio -> {
                if (progresos.isEmpty()) {
                    withFrameNanos { }
                    runCatching { focoInicial.requestFocus() }
                    destinoFocoPendiente = null
                }
            }

            is DestinoFocoTrasQuitar.Tarjeta -> {
                if (progresos.isEmpty()) {
                    withFrameNanos { }
                    runCatching { focoInicial.requestFocus() }
                    destinoFocoPendiente = null
                } else {
                    val indice = progresos.indexOfFirst { it.idVod == destino.idVod }.coerceAtLeast(0)
                    val idObjetivo = progresos[indice].idVod
                    listState.scrollToItem(indice)
                    withFrameNanos { }
                    if (focosActivos[idObjetivo] == null) {
                        withFrameNanos { }
                    }
                    runCatching {
                        (focosActivos[idObjetivo] ?: focoInicial).requestFocus()
                    }
                    destinoFocoPendiente = null
                }
            }
        }
    }

    LaunchedEffect(contadorResume, enPrimerPlano, ventanaEnfocada, progresos) {
        val idAbierto = idVodAbierto ?: return@LaunchedEffect
        if (!enPrimerPlano || !ventanaEnfocada || focoEnMenu || vodParaQuitar != null) return@LaunchedEffect
        val idObjetivo = calcularIdFocoAlVolver(
            idsActuales = progresos.map { it.idVod },
            idVodAbierto = idAbierto,
            ultimoIdEnfocado = ultimoIdEnfocado,
        )
        if (idObjetivo == null) {
            withFrameNanos { }
            runCatching { focoInicial.requestFocus() }
        } else {
            val indice = progresos.indexOfFirst { it.idVod == idObjetivo }.coerceAtLeast(0)
            listState.scrollToItem(indice)
            withFrameNanos { }
            if (focosActivos[idObjetivo] == null) {
                withFrameNanos { }
            }
            runCatching {
                (focosActivos[idObjetivo] ?: focoInicial).requestFocus()
            }
        }
        idVodAbierto = null
    }

    LaunchedEffect(progresos, contenidoTieneFoco, focoEnMenu, vodParaQuitar, enPrimerPlano, ventanaEnfocada) {
        if (
            !enPrimerPlano ||
            !ventanaEnfocada ||
            focoEnMenu ||
            vodParaQuitar != null ||
            contenidoTieneFoco ||
            destinoFocoPendiente != null
        ) {
            return@LaunchedEffect
        }
        withFrameNanos { }
        withFrameNanos { }
        if (
            enPrimerPlano &&
            ventanaEnfocada &&
            !focoEnMenu &&
            vodParaQuitar == null &&
            !contenidoTieneFoco &&
            destinoFocoPendiente == null
        ) {
            if (progresos.isEmpty()) {
                runCatching { focoInicial.requestFocus() }
            } else {
                val idObjetivo = calcularIdFocoAlVolver(
                    idsActuales = progresos.map { it.idVod },
                    idVodAbierto = idVodAbierto,
                    ultimoIdEnfocado = ultimoIdEnfocado,
                )
                val indice = if (idObjetivo != null) {
                    progresos.indexOfFirst { it.idVod == idObjetivo }.coerceAtLeast(0)
                } else {
                    0
                }
                listState.scrollToItem(indice)
                withFrameNanos { }
                if (idObjetivo != null && focosActivos[idObjetivo] == null) {
                    withFrameNanos { }
                }
                runCatching {
                    (idObjetivo?.let { focosActivos[it] } ?: focoInicial).requestFocus()
                }
            }
        }
    }

    BackHandler(enabled = vodParaQuitar != null) {
        val idDeVolver = vodParaQuitar?.idVod
        vodParaQuitar = null
        if (idDeVolver != null) {
            destinoFocoPendiente = DestinoFocoTrasQuitar.Tarjeta(idDeVolver)
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        colors = SurfaceDefaults.colors(
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onFocusChanged { estadoFoco ->
                    contenidoTieneFoco = estadoFoco.hasFocus
                },
        ) {
            if (progresos.isEmpty()) {
                EstadoVacioInicio(
                    focoBoton = focoInicial,
                    onExplorarDirectos = onExplorarDirectos,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = dimensiones.margenVertical),
                    verticalArrangement = Arrangement.Top,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = dimensiones.margenHorizontal),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.inicio_titulo_continuar_viendo),
                            color = TextoClaro,
                            fontSize = (24f * dimensiones.escalaTitulos).sp,
                            lineHeight = (30f * dimensiones.escalaTitulos).sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.inicio_ayuda_continuar_viendo),
                            color = TextoSecundario,
                            fontSize = (14f * dimensiones.escalaTitulos).sp,
                            lineHeight = (18f * dimensiones.escalaTitulos).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))

                    LazyRow(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusProperties {
                                onEnter = {
                                    val destino = ultimoIdEnfocado?.let { focosActivos[it] }
                                        ?: focosActivos[progresos.first().idVod]
                                        ?: focosActivos.values.firstOrNull()
                                    destino?.requestFocus()
                                }
                            }
                            .focusGroup(),
                        contentPadding = PaddingValues(
                            horizontal = dimensiones.margenHorizontal,
                            vertical = 12.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
                    ) {
                        itemsIndexed(
                            items = progresos,
                            key = { _, progreso -> progreso.idVod },
                        ) { indice, progreso ->
                            val focoTarjeta = remember(progreso.idVod, indice == 0, focoInicial) {
                                if (indice == 0) focoInicial else FocusRequester()
                            }
                            DisposableEffect(progreso.idVod, focoTarjeta) {
                                focosActivos[progreso.idVod] = focoTarjeta
                                onDispose {
                                    if (focosActivos[progreso.idVod] === focoTarjeta) {
                                        focosActivos.remove(progreso.idVod)
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier.onFocusChanged { estado ->
                                    if (estado.hasFocus) {
                                        ultimoIdEnfocado = progreso.idVod
                                    }
                                },
                            ) {
                                TarjetaContinuarViendo(
                                    progreso = progreso,
                                    onClick = {
                                        idVodAbierto = progreso.idVod
                                        onAbrirVod(progreso)
                                    },
                                    onAbrirOpciones = {
                                        vodParaQuitar = progreso
                                    },
                                    habilitado = vodParaQuitar == null,
                                    modifier = Modifier.focusRequester(focoTarjeta),
                                )
                            }
                        }
                    }
                }
            }

            val vodSeleccionado = vodParaQuitar
            if (vodSeleccionado != null) {
                DialogoQuitarDeLista(
                    progreso = vodSeleccionado,
                    onConfirmarQuitar = {
                        val idsActuales = progresos.map { it.idVod }
                        destinoFocoPendiente = calcularFocoTrasQuitar(
                            idsActuales = idsActuales,
                            idEliminado = vodSeleccionado.idVod,
                        )
                        vodParaQuitar = null
                        onQuitarVod(vodSeleccionado)
                    },
                    onCancelar = {
                        destinoFocoPendiente = DestinoFocoTrasQuitar.Tarjeta(vodSeleccionado.idVod)
                        vodParaQuitar = null
                    },
                )
            }
        }
    }
}

@Composable
private fun EstadoVacioInicio(
    focoBoton: FocusRequester,
    onExplorarDirectos: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.displaySmall.escalar(dimensiones.escalaTitulos),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.inicio_vacio_mensaje),
            style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
            color = TextoSecundario,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))
        Button(
            onClick = onExplorarDirectos,
            modifier = Modifier.focusRequester(focoBoton),
            colors = ButtonDefaults.colors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                focusedContainerColor = MaterialTheme.colorScheme.secondary,
                focusedContentColor = MaterialTheme.colorScheme.onSecondary,
            ),
            scale = ButtonDefaults.scale(focusedScale = 1.08f),
            border = ButtonDefaults.border(
                focusedBorder = Border(
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
                ),
            ),
        ) {
            Text(
                text = stringResource(R.string.inicio_boton_explorar_directos),
                style = MaterialTheme.typography.labelLarge.escalar(dimensiones.escalaTitulos),
            )
        }
    }
}

@Composable
private fun DialogoQuitarDeLista(
    progreso: ProgresoVod,
    onConfirmarQuitar: () -> Unit,
    onCancelar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focoQuitar = remember { FocusRequester() }
    val formaPanel = RoundedCornerShape(16.dp)
    val anchoMaximo = (dimensiones.anchoPantalla * 0.52f).coerceIn(300.dp, 500.dp)

    LaunchedEffect(progreso.idVod) {
        withFrameNanos { }
        runCatching { focoQuitar.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FondoScrimDialogo)
            .padding(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 260.dp, max = anchoMaximo)
                .background(SuperficieOscura, formaPanel)
                .border(BorderStroke(1.5.dp, AcentoPurpura.copy(alpha = 0.7f)), formaPanel)
                .ignorarOkHastaNuevaPulsacion(progreso.idVod)
                .padding(dimensiones.paddingPanel),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = stringResource(R.string.inicio_dialogo_quitar_titulo),
                color = TextoSecundario,
                fontSize = (13f * dimensiones.escalaTitulos).sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = progreso.titulo,
                color = TextoClaro,
                fontSize = (18f * dimensiones.escalaTitulos).sp,
                lineHeight = (23f * dimensiones.escalaTitulos).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (progreso.canal.isNotBlank()) {
                Text(
                    text = progreso.canal,
                    color = TextoSecundario,
                    fontSize = (14f * dimensiones.escalaTitulos).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onConfirmarQuitar,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focoQuitar)
                    .focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                        up = FocusRequester.Cancel
                    },
                colors = ButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    focusedContainerColor = MaterialTheme.colorScheme.secondary,
                    focusedContentColor = MaterialTheme.colorScheme.onSecondary,
                ),
                border = ButtonDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
                    ),
                ),
            ) {
                Text(
                    text = stringResource(R.string.inicio_opcion_quitar),
                    style = MaterialTheme.typography.labelLarge.escalar(dimensiones.escalaTitulos),
                )
            }
            OutlinedButton(
                onClick = onCancelar,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                    },
                border = OutlinedButtonDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
                    ),
                ),
            ) {
                Text(
                    text = stringResource(R.string.inicio_opcion_cancelar),
                    style = MaterialTheme.typography.labelLarge.escalar(dimensiones.escalaTitulos),
                )
            }
        }
    }
}

private tailrec fun Context.buscarLifecycleOwner(): LifecycleOwner? = when (this) {
    is LifecycleOwner -> this
    is ContextWrapper -> baseContext.buscarLifecycleOwner()
    else -> null
}
