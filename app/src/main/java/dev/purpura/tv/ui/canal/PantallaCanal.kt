package dev.purpura.tv.ui.canal

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.helix.PerfilCanal
import dev.purpura.tv.datos.helix.Vod
import dev.purpura.tv.ui.comun.EstadoConAccion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.separacionRejilla
import dev.purpura.tv.ui.explorar.PeticionFoco
import dev.purpura.tv.ui.explorar.aplicarPeticionFoco
import dev.purpura.tv.ui.theme.FondoOled

@Composable
fun PantallaCanal(
    viewModel: CanalViewModel,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    onVerDirecto: (String) -> Unit = {},
    onVerVod: (Vod) -> Unit = {},
    onVerClip: (Clip) -> Unit = {},
    onIrAAjustes: () -> Unit = {},
) {
    val estado by viewModel.estado.collectAsState()

    PantallaCanal(
        estado = estado,
        modifier = modifier,
        focoInicial = focoInicial,
        onSeleccionarPestana = viewModel::seleccionarPestana,
        onEnfocarVod = viewModel::alEnfocarVod,
        onEnfocarClip = viewModel::alEnfocarClip,
        onReintentar = viewModel::reintentar,
        onReintentarVods = viewModel::reintentarVods,
        onReintentarClips = viewModel::reintentarClips,
        onVerDirecto = onVerDirecto,
        onVerVod = onVerVod,
        onVerClip = onVerClip,
        onIrAAjustes = onIrAAjustes,
    )
}

@Composable
fun PantallaCanal(
    estado: EstadoCanal,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    onSeleccionarPestana: (PestanaCanal) -> Unit = {},
    onEnfocarVod: (Int) -> Unit = {},
    onEnfocarClip: (Int) -> Unit = {},
    onReintentar: () -> Unit = {},
    onReintentarVods: () -> Unit = {},
    onReintentarClips: () -> Unit = {},
    onVerDirecto: (String) -> Unit = {},
    onVerVod: (Vod) -> Unit = {},
    onVerClip: (Clip) -> Unit = {},
    onIrAAjustes: () -> Unit = {},
) {
    var focoEnPantalla by remember { mutableStateOf(false) }
    val ventanaEnfocada = LocalWindowInfo.current.isWindowFocused
    var focoInicialAplicado by remember(estado.idCanal) { mutableStateOf(false) }

    val claveEstadoPerfil = when (val p = estado.perfil) {
        EstadoPerfilCanal.Cargando -> "cargando"
        EstadoPerfilCanal.SinSesion -> "sin_sesion"
        EstadoPerfilCanal.SesionCaducada -> "sesion_caducada"
        is EstadoPerfilCanal.Error -> "error"
        is EstadoPerfilCanal.Cargado -> "cargado_${p.perfil.id}_${p.perfil.enVivo}"
    }

    LaunchedEffect(estado.idCanal, ventanaEnfocada) {
        if (!ventanaEnfocada || focoInicialAplicado) return@LaunchedEffect
        aplicarPeticionFoco(PeticionFoco.TRAS_UN_FOTOGRAMA, focoInicial)
        focoInicialAplicado = true
    }

    var claveAnterior by remember(estado.idCanal) { mutableStateOf<String?>(null) }
    LaunchedEffect(estado.idCanal, claveEstadoPerfil) {
        val previa = claveAnterior
        claveAnterior = claveEstadoPerfil
        if (previa != null && previa != claveEstadoPerfil && claveEstadoPerfil != "cargando") {
            withFrameNanos { }
            if (!focoEnPantalla) {
                if (!runCatching { focoInicial.requestFocus() }.getOrDefault(false)) {
                    withFrameNanos { }
                    runCatching { focoInicial.requestFocus() }
                }
            }
        }
    }

    // Se corrige también en el ViewModel para no saltar de vuelta a «Próximos» si el calendario reaparece.
    val pestana = pestanaVisible(estado.pestanaActiva, estado.mostrarProximos)
    LaunchedEffect(pestana, estado.pestanaActiva) {
        if (pestana == estado.pestanaActiva) return@LaunchedEffect
        onSeleccionarPestana(pestana)
    }

    // El foco se pierde si estaba en «Próximos» cuando la pestaña desaparece con el canal ya cargado.
    var proximosVisibles by remember(estado.idCanal) { mutableStateOf(false) }
    LaunchedEffect(estado.idCanal, estado.mostrarProximos) {
        val desaparecen = proximosVisibles && !estado.mostrarProximos
        proximosVisibles = estado.mostrarProximos
        if (desaparecen && estado.perfil is EstadoPerfilCanal.Cargado) {
            withFrameNanos { }
            if (!focoEnPantalla) {
                runCatching { focoInicial.requestFocus() }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FondoOled)
            .onFocusChanged { focoEnPantalla = it.hasFocus },
    ) {
        when (val perfilEstado = estado.perfil) {
            EstadoPerfilCanal.Cargando -> {
                val descripcion = stringResource(R.string.canal_cargando)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRequester(focoInicial)
                        .focusable(),
                    contentAlignment = Alignment.Center,
                ) {
                    IndicadorCargaCanal(descripcion = descripcion)
                }
            }

            EstadoPerfilCanal.SinSesion -> {
                EstadoConAccion(
                    iconoRes = R.drawable.ic_nav_siguiendo,
                    titulo = stringResource(R.string.canal_sin_sesion_titulo),
                    descripcion = stringResource(R.string.canal_sin_sesion_descripcion),
                    textoBoton = stringResource(R.string.estado_iniciar_sesion),
                    focoBoton = focoInicial,
                    onClickBoton = onIrAAjustes,
                )
            }

            EstadoPerfilCanal.SesionCaducada -> {
                EstadoConAccion(
                    iconoRes = R.drawable.ic_estado_aviso,
                    titulo = stringResource(R.string.estado_sesion_caducada_titulo),
                    descripcion = stringResource(R.string.estado_sesion_caducada_descripcion),
                    textoBoton = stringResource(R.string.estado_iniciar_sesion),
                    focoBoton = focoInicial,
                    onClickBoton = onIrAAjustes,
                )
            }

            is EstadoPerfilCanal.Error -> {
                EstadoConAccion(
                    iconoRes = R.drawable.ic_estado_aviso,
                    titulo = perfilEstado.mensaje,
                    textoBoton = stringResource(R.string.canal_reintentar),
                    focoBoton = focoInicial,
                    onClickBoton = onReintentar,
                )
            }

            is EstadoPerfilCanal.Cargado -> {
                ContenidoCanalCargado(
                    perfil = perfilEstado.perfil,
                    estado = estado,
                    focoInicial = focoInicial,
                    onSeleccionarPestana = onSeleccionarPestana,
                    onEnfocarVod = onEnfocarVod,
                    onEnfocarClip = onEnfocarClip,
                    onReintentarVods = onReintentarVods,
                    onReintentarClips = onReintentarClips,
                    onVerDirecto = { onVerDirecto(perfilEstado.perfil.login) },
                    onVerVod = onVerVod,
                    onVerClip = onVerClip,
                )
            }
        }
    }
}

@Composable
private fun ContenidoCanalCargado(
    perfil: PerfilCanal,
    estado: EstadoCanal,
    focoInicial: FocusRequester,
    onSeleccionarPestana: (PestanaCanal) -> Unit,
    onEnfocarVod: (Int) -> Unit,
    onEnfocarClip: (Int) -> Unit,
    onReintentarVods: () -> Unit,
    onReintentarClips: () -> Unit,
    onVerDirecto: () -> Unit,
    onVerVod: (Vod) -> Unit,
    onVerClip: (Clip) -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val estadoClaveTarjetaRetorno = remember(perfil.id) { mutableStateOf<String?>(null) }
    val estadoSolicitudRetornoFoco = remember(perfil.id) { mutableIntStateOf(0) }
    val claveTarjetaRetorno by estadoClaveTarjetaRetorno
    var solicitudRetornoFoco by estadoSolicitudRetornoFoco

    DisposableEffect(lifecycleOwner) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_RESUME && claveTarjetaRetorno != null) {
                solicitudRetornoFoco++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observador)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observador)
        }
    }
    val focoPestanaVideos = remember(perfil.enVivo, focoInicial) {
        if (perfil.enVivo) FocusRequester() else focoInicial
    }
    val focoPestanaClips = remember { FocusRequester() }
    val focoPestanaAcerca = remember { FocusRequester() }
    val focoPestanaProximos = remember { FocusRequester() }
    val focoContenidoPestana = remember { FocusRequester() }

    val pestanaActiva = pestanaVisible(estado.pestanaActiva, estado.mostrarProximos)
    val focoPestanaActiva = when (pestanaActiva) {
        PestanaCanal.Videos -> focoPestanaVideos
        PestanaCanal.Clips -> focoPestanaClips
        PestanaCanal.AcercaDe -> focoPestanaAcerca
        PestanaCanal.Proximos -> focoPestanaProximos
    }

    val tieneContenidoEnfocable = when (pestanaActiva) {
        PestanaCanal.Videos -> estado.vods is EstadoListaCanal.Lista || estado.vods is EstadoListaCanal.Error
        PestanaCanal.Clips -> estado.clips is EstadoListaCanal.Lista || estado.clips is EstadoListaCanal.Error
        PestanaCanal.AcercaDe -> true
        PestanaCanal.Proximos -> true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val anchoInteriorDp = (maxWidth.value - dimensiones.margenHorizontal.value * 2f)
            .coerceAtLeast(0f)
        val columnas = remember(anchoInteriorDp, dimensiones.anchoTarjeta, dimensiones.separacionTarjetas) {
            calcularColumnasVideos(
                anchoDisponibleDp = anchoInteriorDp,
                anchoTarjetaDp = dimensiones.anchoTarjeta.value,
                separacionDp = dimensiones.separacionTarjetas.value,
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columnas),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = dimensiones.margenHorizontal,
                end = dimensiones.margenHorizontal,
                top = (dimensiones.margenVertical * 0.5f).coerceAtLeast(12.dp),
                bottom = dimensiones.margenVertical,
            ),
            horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionRejilla),
            verticalArrangement = Arrangement.spacedBy(dimensiones.separacionRejilla),
        ) {
            item(
                key = "cabecera_canal_${perfil.id}",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "cabecera",
            ) {
                CabeceraCanal(
                    perfil = perfil,
                    focoVerDirecto = focoInicial,
                    focoPestanaActiva = focoPestanaActiva,
                    onVerDirecto = onVerDirecto,
                )
            }

            item(
                key = "pestanas_canal",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "pestanas",
            ) {
                BarraPestanasCanal(
                    pestanaActiva = pestanaActiva,
                    enVivo = perfil.enVivo,
                    mostrarProximos = estado.mostrarProximos,
                    focoVerDirecto = focoInicial,
                    focoVideos = focoPestanaVideos,
                    focoClips = focoPestanaClips,
                    focoAcerca = focoPestanaAcerca,
                    focoProximos = focoPestanaProximos,
                    focoContenido = focoContenidoPestana,
                    tieneContenidoEnfocable = tieneContenidoEnfocable,
                    onSeleccionarPestana = onSeleccionarPestana,
                )
            }

            when (pestanaActiva) {
                PestanaCanal.Videos -> {
                    elementosVideosCanal(
                        estadoVods = estado.vods,
                        columnas = columnas,
                        focoContenidoPestana = focoContenidoPestana,
                        focoPestanaActiva = focoPestanaActiva,
                        estadoClaveTarjetaRetorno = estadoClaveTarjetaRetorno,
                        estadoSolicitudRetornoFoco = estadoSolicitudRetornoFoco,
                        onEnfocarVod = onEnfocarVod,
                        onReintentarVods = onReintentarVods,
                        onVerVod = onVerVod,
                    )
                }

                PestanaCanal.Clips -> {
                    elementosClipsCanal(
                        estadoClips = estado.clips,
                        columnas = columnas,
                        focoContenidoPestana = focoContenidoPestana,
                        focoPestanaActiva = focoPestanaActiva,
                        estadoClaveTarjetaRetorno = estadoClaveTarjetaRetorno,
                        estadoSolicitudRetornoFoco = estadoSolicitudRetornoFoco,
                        onEnfocarClip = onEnfocarClip,
                        onReintentarClips = onReintentarClips,
                        onVerClip = onVerClip,
                    )
                }

                PestanaCanal.AcercaDe -> {
                    item(
                        key = "acerca_de_canal",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "acerca_de",
                    ) {
                        PanelAcercaDeCanal(
                            perfil = perfil,
                            focoPanel = focoContenidoPestana,
                            focoPestanaActiva = focoPestanaActiva,
                        )
                    }
                }

                PestanaCanal.Proximos -> {
                    val proximos = estado.proximos
                    if (proximos is EstadoListaCanal.Lista) {
                        elementosProximosCanal(
                            proximos = proximos.elementos,
                            focoContenidoPestana = focoContenidoPestana,
                            focoPestanaActiva = focoPestanaActiva,
                        )
                    }
                }
            }
        }
    }
}
