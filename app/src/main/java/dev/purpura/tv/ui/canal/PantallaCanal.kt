package dev.purpura.tv.ui.canal

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.helix.PerfilCanal
import dev.purpura.tv.datos.helix.Vod
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.formatearEspectadores
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario
import kotlin.math.floor

private val BannerFallbackTop = Color(0xFF24153E)
private val FondoAvatarFallback = Color(0xFF1F1A2E)
private val RojoEnVivo = Color(0xFFE91916)
private val FondoPestanaReposo = Color(0xFF16161F)
private val FondoPestanaSeleccionada = Color(0xFF281C40)

@Composable
fun PantallaCanal(
    viewModel: CanalViewModel,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: Boolean = false,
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
        focoEnMenu = focoEnMenu,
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
    focoEnMenu: Boolean = false,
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

    val claveEstadoPerfil = when (val p = estado.perfil) {
        EstadoPerfilCanal.Cargando -> "cargando"
        EstadoPerfilCanal.SinSesion -> "sin_sesion"
        EstadoPerfilCanal.SesionCaducada -> "sesion_caducada"
        is EstadoPerfilCanal.Error -> "error"
        is EstadoPerfilCanal.Cargado -> "cargado_${p.perfil.id}_${p.perfil.enVivo}"
    }

    LaunchedEffect(estado.idCanal) {
        if (!focoEnMenu) {
            withFrameNanos { }
            runCatching { focoInicial.requestFocus() }
        }
    }

    var claveAnterior by remember(estado.idCanal) { mutableStateOf<String?>(null) }
    LaunchedEffect(estado.idCanal, claveEstadoPerfil) {
        val previa = claveAnterior
        claveAnterior = claveEstadoPerfil
        if (previa != null && previa != claveEstadoPerfil && claveEstadoPerfil != "cargando" && !focoEnMenu) {
            withFrameNanos { }
            if (!focoEnPantalla && !focoEnMenu) {
                if (runCatching { focoInicial.requestFocus() }.isFailure) {
                    withFrameNanos { }
                    runCatching { focoInicial.requestFocus() }
                }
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
                PantallaEstadoAccionCanal(
                    mensaje = stringResource(R.string.canal_sin_sesion),
                    textoBoton = stringResource(R.string.canal_ir_a_ajustes),
                    focoBoton = focoInicial,
                    onClickBoton = onIrAAjustes,
                )
            }

            EstadoPerfilCanal.SesionCaducada -> {
                PantallaEstadoAccionCanal(
                    mensaje = stringResource(R.string.canal_sesion_caducada),
                    textoBoton = stringResource(R.string.canal_ir_a_ajustes),
                    focoBoton = focoInicial,
                    onClickBoton = onIrAAjustes,
                )
            }

            is EstadoPerfilCanal.Error -> {
                PantallaEstadoAccionCanal(
                    mensaje = perfilEstado.mensaje,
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
                    focoEnMenu = focoEnMenu,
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
    focoEnMenu: Boolean,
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
    var claveTarjetaRetorno by remember(perfil.id) { mutableStateOf<String?>(null) }
    var solicitudRetornoFoco by remember(perfil.id) { mutableIntStateOf(0) }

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
    val focoContenidoPestana = remember { FocusRequester() }

    val focoPestanaActiva = when (estado.pestanaActiva) {
        PestanaCanal.Videos -> focoPestanaVideos
        PestanaCanal.Clips -> focoPestanaClips
        PestanaCanal.AcercaDe -> focoPestanaAcerca
    }

    val tieneContenidoEnfocable = when (estado.pestanaActiva) {
        PestanaCanal.Videos -> estado.vods is EstadoListaCanal.Lista || estado.vods is EstadoListaCanal.Error
        PestanaCanal.Clips -> estado.clips is EstadoListaCanal.Lista || estado.clips is EstadoListaCanal.Error
        PestanaCanal.AcercaDe -> true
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
            horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
            verticalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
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
                    pestanaActiva = estado.pestanaActiva,
                    enVivo = perfil.enVivo,
                    focoVerDirecto = focoInicial,
                    focoVideos = focoPestanaVideos,
                    focoClips = focoPestanaClips,
                    focoAcerca = focoPestanaAcerca,
                    focoContenido = focoContenidoPestana,
                    tieneContenidoEnfocable = tieneContenidoEnfocable,
                    onSeleccionarPestana = onSeleccionarPestana,
                )
            }

            when (estado.pestanaActiva) {
                PestanaCanal.Videos -> {
                    when (val estadoVods = estado.vods) {
                        EstadoListaCanal.Cargando -> {
                            item(
                                key = "vods_cargando",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "estado_lista",
                            ) {
                                EstadoCargandoPestana(descripcion = stringResource(R.string.canal_cargando))
                            }
                        }

                        EstadoListaCanal.Vacio -> {
                            item(
                                key = "vods_vacio",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "estado_lista",
                            ) {
                                EstadoVacioPestana(mensaje = stringResource(R.string.canal_videos_vacio))
                            }
                        }

                        is EstadoListaCanal.Error -> {
                            item(
                                key = "vods_error",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "estado_lista",
                            ) {
                                EstadoErrorPestana(
                                    mensaje = estadoVods.mensaje,
                                    focoReintentar = focoContenidoPestana,
                                    focoPestanaActiva = focoPestanaActiva,
                                    onReintentar = {
                                        runCatching { focoPestanaActiva.requestFocus() }
                                        onReintentarVods()
                                    },
                                )
                            }
                        }

                        is EstadoListaCanal.Lista -> {
                            itemsIndexed(
                                items = estadoVods.elementos,
                                key = { _, vod -> "vod_${vod.id}" },
                                contentType = { _, _ -> "vod" },
                            ) { indice, vod ->
                                val claveItem = "vod_${vod.id}"
                                val focoTarjeta = remember(vod.id, indice == 0, focoContenidoPestana) {
                                    if (indice == 0) focoContenidoPestana else FocusRequester()
                                }
                                val debeRestaurarFoco =
                                    solicitudRetornoFoco > 0 && claveTarjetaRetorno == claveItem && !focoEnMenu
                                LaunchedEffect(solicitudRetornoFoco, debeRestaurarFoco) {
                                    if (debeRestaurarFoco) {
                                        withFrameNanos { }
                                        if (runCatching { focoTarjeta.requestFocus() }.isFailure) {
                                            withFrameNanos { }
                                            runCatching { focoTarjeta.requestFocus() }
                                        }
                                        claveTarjetaRetorno = null
                                    }
                                }
                                Box(
                                    modifier = Modifier.onFocusChanged { estadoFoco ->
                                        if (estadoFoco.hasFocus) {
                                            onEnfocarVod(indice)
                                        }
                                    },
                                ) {
                                    TarjetaVod(
                                        vod = vod,
                                        onClick = {
                                            claveTarjetaRetorno = claveItem
                                            onVerVod(vod)
                                        },
                                        modifier = Modifier
                                            .focusRequester(focoTarjeta)
                                            .then(
                                                if (indice < columnas) {
                                                    Modifier.focusProperties {
                                                        up = focoPestanaActiva
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    )
                                }
                            }

                            if (estadoVods.cargandoMas) {
                                item(
                                    key = "vods_cargando_mas",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "cargando_mas",
                                ) {
                                    IndicadorCargandoMasCanal()
                                }
                            }
                        }
                    }
                }

                PestanaCanal.Clips -> {
                    when (val estadoClips = estado.clips) {
                        EstadoListaCanal.Cargando -> {
                            item(
                                key = "clips_cargando",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "estado_lista",
                            ) {
                                EstadoCargandoPestana(descripcion = stringResource(R.string.canal_cargando))
                            }
                        }

                        EstadoListaCanal.Vacio -> {
                            item(
                                key = "clips_vacio",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "estado_lista",
                            ) {
                                EstadoVacioPestana(mensaje = stringResource(R.string.canal_clips_vacio))
                            }
                        }

                        is EstadoListaCanal.Error -> {
                            item(
                                key = "clips_error",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "estado_lista",
                            ) {
                                EstadoErrorPestana(
                                    mensaje = estadoClips.mensaje,
                                    focoReintentar = focoContenidoPestana,
                                    focoPestanaActiva = focoPestanaActiva,
                                    onReintentar = {
                                        runCatching { focoPestanaActiva.requestFocus() }
                                        onReintentarClips()
                                    },
                                )
                            }
                        }

                        is EstadoListaCanal.Lista -> {
                            itemsIndexed(
                                items = estadoClips.elementos,
                                key = { _, clip -> "clip_${clip.id}" },
                                contentType = { _, _ -> "clip" },
                            ) { indice, clip ->
                                val claveItem = "clip_${clip.id}"
                                val focoTarjeta = remember(clip.id, indice == 0, focoContenidoPestana) {
                                    if (indice == 0) focoContenidoPestana else FocusRequester()
                                }
                                val debeRestaurarFoco =
                                    solicitudRetornoFoco > 0 && claveTarjetaRetorno == claveItem && !focoEnMenu
                                LaunchedEffect(solicitudRetornoFoco, debeRestaurarFoco) {
                                    if (debeRestaurarFoco) {
                                        withFrameNanos { }
                                        if (runCatching { focoTarjeta.requestFocus() }.isFailure) {
                                            withFrameNanos { }
                                            runCatching { focoTarjeta.requestFocus() }
                                        }
                                        claveTarjetaRetorno = null
                                    }
                                }
                                Box(
                                    modifier = Modifier.onFocusChanged { estadoFoco ->
                                        if (estadoFoco.hasFocus) {
                                            onEnfocarClip(indice)
                                        }
                                    },
                                ) {
                                    TarjetaClip(
                                        clip = clip,
                                        onClick = {
                                            claveTarjetaRetorno = claveItem
                                            onVerClip(clip)
                                        },
                                        modifier = Modifier
                                            .focusRequester(focoTarjeta)
                                            .then(
                                                if (indice < columnas) {
                                                    Modifier.focusProperties {
                                                        up = focoPestanaActiva
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    )
                                }
                            }

                            if (estadoClips.cargandoMas) {
                                item(
                                    key = "clips_cargando_mas",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "cargando_mas",
                                ) {
                                    IndicadorCargandoMasCanal()
                                }
                            }
                        }
                    }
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
            }
        }
    }
}

@Composable
private fun CabeceraCanal(
    perfil: PerfilCanal,
    focoVerDirecto: FocusRequester,
    focoPestanaActiva: FocusRequester,
    onVerDirecto: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val altoBanner = (dimensiones.altoPantalla * 0.27f).coerceIn(136.dp, 210.dp)
    val tamanoAvatar = (dimensiones.altoPantalla * 0.125f).coerceIn(56.dp, 84.dp)
    val formaBanner = RoundedCornerShape(14.dp)
    val urlBanner = perfil.bannerUrl?.takeIf { it.isNotBlank() }
    val urlAvatar = perfil.avatarUrl?.takeIf { it.isNotBlank() }
    val iniciales = remember(perfil.nombreVisible) { obtenerInicialesCanalPerfil(perfil.nombreVisible) }

    val textoSeguidores = perfil.seguidores?.let { cantidad ->
        stringResource(R.string.canal_seguidores, formatearEspectadores(cantidad))
    }
    val subtituloInfo = listOfNotNull(
        textoSeguidores,
        perfil.categoria.takeIf { it.isNotBlank() },
    ).joinToString(separator = " · ")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(altoBanner)
            .clip(formaBanner)
            .background(
                Brush.verticalGradient(
                    colors = listOf(BannerFallbackTop, SuperficieOscura),
                ),
            ),
    ) {
        if (urlBanner != null) {
            AsyncImage(
                model = urlBanner,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.30f),
                                FondoOled.copy(alpha = 0.92f),
                            ),
                        ),
                    ),
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(tamanoAvatar)
                    .clip(CircleShape)
                    .background(FondoAvatarFallback)
                    .border(
                        width = 2.dp,
                        color = if (perfil.enVivo) RojoEnVivo else AcentoPurpuraClaro.copy(alpha = 0.7f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = iniciales,
                    style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
                    color = AcentoPurpuraClaro,
                    fontWeight = FontWeight.Bold,
                )
                if (urlAvatar != null) {
                    AsyncImage(
                        model = urlAvatar,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = perfil.nombreVisible,
                        style = MaterialTheme.typography.headlineMedium.escalar(dimensiones.escalaTitulos),
                        color = TextoClaro,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (perfil.enVivo) {
                        Text(
                            text = stringResource(R.string.insignia_en_vivo),
                            modifier = Modifier
                                .background(RojoEnVivo, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            color = Color.White,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        if (perfil.espectadores > 0) {
                            Text(
                                text = stringResource(
                                    R.string.canal_espectadores,
                                    formatearEspectadores(perfil.espectadores),
                                ),
                                color = TextoSecundario,
                                fontSize = (14f * dimensiones.escalaTitulos).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (subtituloInfo.isNotBlank()) {
                    Text(
                        text = subtituloInfo,
                        color = TextoSecundario,
                        fontSize = (15f * dimensiones.escalaTitulos).sp,
                        lineHeight = (20f * dimensiones.escalaTitulos).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (perfil.enVivo && perfil.titulo.isNotBlank()) {
                    Text(
                        text = perfil.titulo,
                        color = TextoClaro,
                        fontSize = (15f * dimensiones.escalaTitulos).sp,
                        lineHeight = (20f * dimensiones.escalaTitulos).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (perfil.enVivo) {
                Button(
                    onClick = onVerDirecto,
                    modifier = Modifier
                        .focusRequester(focoVerDirecto)
                        .focusProperties {
                            down = focoPestanaActiva
                        },
                    colors = ButtonDefaults.colors(
                        containerColor = AcentoPurpura,
                        contentColor = Color.White,
                        focusedContainerColor = Color.White,
                        focusedContentColor = FondoOled,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.canal_ver_directo),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun BarraPestanasCanal(
    pestanaActiva: PestanaCanal,
    enVivo: Boolean,
    focoVerDirecto: FocusRequester,
    focoVideos: FocusRequester,
    focoClips: FocusRequester,
    focoAcerca: FocusRequester,
    focoContenido: FocusRequester,
    tieneContenidoEnfocable: Boolean,
    onSeleccionarPestana: (PestanaCanal) -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val formaPestana = RoundedCornerShape(20.dp)
    val pestanas = listOf(
        Triple(PestanaCanal.Videos, R.string.canal_pestana_videos, focoVideos),
        Triple(PestanaCanal.Clips, R.string.canal_pestana_clips, focoClips),
        Triple(PestanaCanal.AcercaDe, R.string.canal_pestana_acerca, focoAcerca),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        pestanas.forEachIndexed { indice, (pestana, tituloRes, focoPestana) ->
            val seleccionada = pestana == pestanaActiva
            Box(
                modifier = Modifier.onFocusChanged { estadoFoco ->
                    if (estadoFoco.hasFocus) {
                        onSeleccionarPestana(pestana)
                    }
                },
            ) {
                Surface(
                    selected = seleccionada,
                    onClick = { onSeleccionarPestana(pestana) },
                    modifier = Modifier
                        .focusRequester(focoPestana)
                        .focusProperties {
                            if (enVivo) {
                                up = focoVerDirecto
                            }
                            down = if (tieneContenidoEnfocable) {
                                focoContenido
                            } else {
                                FocusRequester.Cancel
                            }
                            if (indice > 0) {
                                left = pestanas[indice - 1].third
                            }
                            if (indice < pestanas.lastIndex) {
                                right = pestanas[indice + 1].third
                            }
                        },
                    shape = SelectableSurfaceDefaults.shape(shape = formaPestana),
                    colors = SelectableSurfaceDefaults.colors(
                        containerColor = FondoPestanaReposo,
                        contentColor = TextoSecundario,
                        selectedContainerColor = FondoPestanaSeleccionada,
                        selectedContentColor = TextoClaro,
                        focusedContainerColor = AcentoPurpura,
                        focusedContentColor = Color.White,
                        focusedSelectedContainerColor = AcentoPurpura,
                        focusedSelectedContentColor = Color.White,
                    ),
                    scale = SelectableSurfaceDefaults.scale(focusedScale = 1.05f),
                    border = SelectableSurfaceDefaults.border(
                        selectedBorder = Border(
                            border = BorderStroke(1.5.dp, AcentoPurpuraClaro),
                            shape = formaPestana,
                        ),
                        focusedBorder = Border(
                            border = BorderStroke(2.dp, Color.White),
                            shape = formaPestana,
                        ),
                        focusedSelectedBorder = Border(
                            border = BorderStroke(2.dp, Color.White),
                            shape = formaPestana,
                        ),
                    ),
                ) {
                    Text(
                        text = stringResource(tituloRes),
                        fontSize = (15f * dimensiones.escalaTitulos).sp,
                        lineHeight = (20f * dimensiones.escalaTitulos).sp,
                        fontWeight = if (seleccionada) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PanelAcercaDeCanal(
    perfil: PerfilCanal,
    focoPanel: FocusRequester,
    focoPestanaActiva: FocusRequester,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val formaPanel = RoundedCornerShape(14.dp)
    val descripcion = perfil.descripcion.ifBlank { stringResource(R.string.canal_sin_descripcion) }
    val fechaCreacion = remember(perfil.creadoEn) { formatearFechaLargaCanal(perfil.creadoEn) }

    Surface(
        onClick = {},
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focoPanel)
            .focusProperties {
                up = focoPestanaActiva
            },
        shape = ClickableSurfaceDefaults.shape(shape = formaPanel),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = SuperficieOscura,
            contentColor = TextoClaro,
            focusedContainerColor = SuperficieOscura,
            focusedContentColor = TextoClaro,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, AcentoPurpura),
                shape = formaPanel,
            ),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(dimensiones.paddingPanel),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.canal_acerca_titulo, perfil.nombreVisible),
                style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
                color = TextoClaro,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = descripcion,
                color = TextoClaro,
                fontSize = (16f * dimensiones.escalaTitulos).sp,
                lineHeight = (24f * dimensiones.escalaTitulos).sp,
            )
            if (fechaCreacion.isNotBlank()) {
                Text(
                    text = stringResource(R.string.canal_creado_el, fechaCreacion),
                    color = TextoSecundario,
                    fontSize = (15f * dimensiones.escalaTitulos).sp,
                    lineHeight = (20f * dimensiones.escalaTitulos).sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun EstadoCargandoPestana(descripcion: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        IndicadorCargaCanal(descripcion = descripcion)
    }
}

@Composable
private fun EstadoVacioPestana(mensaje: String) {
    val dimensiones = LocalDimensionesPantalla.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = mensaje,
            style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
            color = TextoSecundario,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EstadoErrorPestana(
    mensaje: String,
    focoReintentar: FocusRequester,
    focoPestanaActiva: FocusRequester,
    onReintentar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = mensaje,
            style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
            color = TextoClaro,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onReintentar,
            modifier = Modifier
                .focusRequester(focoReintentar)
                .focusProperties {
                    up = focoPestanaActiva
                },
            colors = ButtonDefaults.colors(
                containerColor = SuperficieOscura,
                contentColor = TextoClaro,
                focusedContainerColor = AcentoPurpura,
                focusedContentColor = Color.White,
            ),
        ) {
            Text(text = stringResource(R.string.canal_reintentar))
        }
    }
}

@Composable
private fun IndicadorCargandoMasCanal() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        IndicadorCargaCanal(
            descripcion = stringResource(R.string.canal_cargando_mas),
            tamano = 32.dp,
        )
    }
}

@Composable
private fun PantallaEstadoAccionCanal(
    mensaje: String,
    textoBoton: String,
    focoBoton: FocusRequester,
    onClickBoton: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FondoOled)
            .padding(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(
            dimensiones.espaciadoSecciones,
            Alignment.CenterVertically,
        ),
    ) {
        Text(
            text = mensaje,
            style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
            color = TextoClaro,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onClickBoton,
            modifier = Modifier.focusRequester(focoBoton),
            colors = ButtonDefaults.colors(
                containerColor = SuperficieOscura,
                contentColor = TextoClaro,
                focusedContainerColor = AcentoPurpura,
                focusedContentColor = Color.White,
            ),
        ) {
            Text(text = textoBoton)
        }
    }
}

@Composable
private fun IndicadorCargaCanal(
    descripcion: String,
    modifier: Modifier = Modifier,
    tamano: Dp = 44.dp,
) {
    val transicion = rememberInfiniteTransition(label = "carga_canal")
    val angulo by transicion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_000, easing = LinearEasing),
        ),
        label = "angulo_carga_canal",
    )
    Canvas(
        modifier = modifier
            .size(tamano)
            .semantics { contentDescription = descripcion },
    ) {
        val grosor = 4.dp.toPx()
        drawArc(
            color = SuperficieOscura,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
        drawArc(
            color = AcentoPurpura,
            startAngle = angulo,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
    }
}

internal fun calcularColumnasVideos(
    anchoDisponibleDp: Float,
    anchoTarjetaDp: Float,
    separacionDp: Float,
): Int {
    if (anchoDisponibleDp <= 0f || anchoTarjetaDp <= 0f) return 1
    val paso = anchoTarjetaDp + separacionDp
    val calculadas = floor((anchoDisponibleDp + separacionDp) / paso).toInt()
    return calculadas.coerceIn(1, 5)
}

internal fun obtenerInicialesCanalPerfil(nombre: String): String {
    val palabras = nombre.trim().split(Regex("[\\s_-]+")).filter { it.isNotEmpty() }
    if (palabras.size >= 2) {
        return "${palabras[0].first()}${palabras[1].first()}".uppercase()
    }
    return palabras.firstOrNull().orEmpty().take(2).uppercase().ifEmpty { "?" }
}
