package dev.purpura.tv.ui.siguiendo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.progreso.AlmacenProgreso
import dev.purpura.tv.datos.progreso.ProgresoVod
import dev.purpura.tv.datos.seguidos.CanalSeguidoEnLista
import dev.purpura.tv.datos.seguidos.CategoriaSeguida
import dev.purpura.tv.datos.seguidos.EstadoSeguidos
import dev.purpura.tv.datos.seguidos.ProximoSeguido
import dev.purpura.tv.datos.seguidos.VideoSeguido
import dev.purpura.tv.ui.comun.BarraPestanas
import dev.purpura.tv.ui.comun.CambioPestana
import dev.purpura.tv.ui.comun.EstadoConAccion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.LocalRestauradorFoco
import dev.purpura.tv.ui.comun.Pestana
import dev.purpura.tv.ui.comun.RegistrarFilaFoco
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSobreAcento
import kotlinx.coroutines.launch

private const val FILA_BOTON_MOSAICO = "siguiendo_boton_mosaico"
private const val CLAVE_BOTON_MOSAICO = "boton_mosaico"
private val CLAVES_BOTON_MOSAICO = listOf(CLAVE_BOTON_MOSAICO)
private const val FOTOGRAMAS_ANTES_DE_ENFOCAR_PESTANA = 4

/** Todo lo que las pestañas enseñan, ya listo para pintar. */
@Immutable
class DatosSiguiendo(
    /** Los directos de tus canales, ya ordenados por espectadores. */
    val enVivo: List<Directo>,
    val progresos: List<ProgresoVod>,
    val canales: EstadoSeguidos<CanalSeguidoEnLista>,
    val videos: EstadoSeguidos<VideoSeguido>,
    val proximos: EstadoSeguidos<ProximoSeguido>,
    val categorias: EstadoSeguidos<CategoriaSeguida>,
)

/** Siguiendo: pestañas, el botón Mosaico y el contenido de la pestaña abierta. */
@Composable
fun PantallaSiguiendo(
    viewModel: SiguiendoViewModel,
    seguidos: SeguidosViewModel,
    almacenProgreso: AlmacenProgreso,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    acciones: AccionesSiguiendo = AccionesSiguiendo(),
    onAbrirMosaico: () -> Unit = {},
    enfocarBotonMosaico: Boolean = false,
    onFocoMosaicoConsumido: () -> Unit = {},
) {
    val directos by viewModel.estado.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewModel) {
        val observador = LifecycleEventObserver { _, evento ->
            when (evento) {
                // También al volver del reproductor o del reposo: la lista puede ser de hace horas.
                Lifecycle.Event.ON_START -> {
                    viewModel.establecerVisible(true)
                    viewModel.alAbrirPantalla()
                }

                Lifecycle.Event.ON_STOP -> viewModel.establecerVisible(false)
                else -> Unit
            }
        }
        val yaIniciado = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        viewModel.establecerVisible(yaIniciado)
        lifecycleOwner.lifecycle.addObserver(observador)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observador)
            viewModel.establecerVisible(false)
        }
    }

    val enVivoBruto = (directos as? EstadoSiguiendo.Listo)?.enVivo
    val ordenado by seguidos.enVivoOrdenado.collectAsState()
    val progresos by almacenProgreso.progresos.collectAsState()
    val canales by seguidos.canales.collectAsState()
    val videos by seguidos.videos.collectAsState()
    val proximos by seguidos.proximos.collectAsState()
    val categorias by seguidos.categorias.collectAsState()
    // Sobrevive a girar la pantalla; el ViewModel, a que la pantalla se monte de nuevo (volver del mosaico).
    var pestana by rememberSaveable { mutableStateOf(seguidos.pestanaGuardada) }

    // Primero los directos, luego la pestaña: la carga de videos los necesita para ordenar los canales.
    LaunchedEffect(enVivoBruto) {
        if (enVivoBruto != null) seguidos.alCambiarEnVivo(enVivoBruto)
    }
    LaunchedEffect(enVivoBruto != null, pestana) {
        if (enVivoBruto != null) seguidos.alAbrirPestana(pestana)
    }

    // Mientras se ordenan los directos nuevos se enseñan tal como llegan: nunca una lista vieja.
    val enVivo = ordenado?.takeIf { it.origen === enVivoBruto }?.ordenado ?: enVivoBruto.orEmpty()

    val accionesCompletas = remember(acciones, seguidos) {
        acciones.copy(
            onMostrarTodo = { pestana = it },
            onCargarMasVideos = seguidos::cargarMasVideos,
            onReintentar = seguidos::reintentar,
        )
    }

    PantallaSiguiendoContenido(
        directos = directos,
        datos = DatosSiguiendo(enVivo, progresos, canales, videos, proximos, categorias),
        pestana = pestana,
        onCambiarPestana = { pestana = it },
        acciones = accionesCompletas,
        modifier = modifier,
        focoInicial = focoInicial,
        focoEnMenu = focoEnMenu,
        onAbrirMosaico = onAbrirMosaico,
        enfocarBotonMosaico = enfocarBotonMosaico,
        onFocoMosaicoConsumido = onFocoMosaicoConsumido,
        onReintentarDirectos = viewModel::reintentar,
    )
}

/** Lo mismo sin ViewModels, para las vistas previas y para quien quiera probarla con datos a mano. */
@Composable
internal fun PantallaSiguiendoContenido(
    directos: EstadoSiguiendo,
    datos: DatosSiguiendo,
    pestana: PestanaSiguiendo,
    onCambiarPestana: (PestanaSiguiendo) -> Unit,
    acciones: AccionesSiguiendo,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    onAbrirMosaico: () -> Unit = {},
    enfocarBotonMosaico: Boolean = false,
    onFocoMosaicoConsumido: () -> Unit = {},
    onReintentarDirectos: () -> Unit = {},
) {
    val claveEstado = when (directos) {
        EstadoSiguiendo.Cargando -> "cargando"
        EstadoSiguiendo.SinSesion -> "sin_sesion"
        EstadoSiguiendo.SesionCaducada -> "sesion_caducada"
        is EstadoSiguiendo.Error -> "error"
        is EstadoSiguiendo.Listo -> "listo"
    }
    val focosPestanas = remember { PestanaSiguiendo.entries.associateWith { FocusRequester() } }
    val focoEnMenuAlCambiarEstado = remember(claveEstado) {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    var claveAnterior by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(claveEstado) {
        val previa = claveAnterior
        claveAnterior = claveEstado
        if (debePedirFocoAlCambiarEstado(previa, claveEstado, focoEnMenuAlCambiarEstado, enfocarBotonMosaico)) {
            // Sin ninguna tarjeta a la que ir (todo cargando o vacío), el foco se queda en la pestaña.
            pedirFocoTrasFotograma(focoInicial, alternativa = focosPestanas.getValue(pestana))
        }
    }

    when (directos) {
        EstadoSiguiendo.Cargando -> {
            val descripcion = stringResource(R.string.siguiendo_cargando)
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(FondoOled)
                    .focusRequester(focoInicial)
                    .focusable(),
                contentAlignment = Alignment.Center,
            ) {
                IndicadorCarga(descripcion = descripcion)
            }
        }

        EstadoSiguiendo.SinSesion -> EstadoConAccion(
            iconoRes = R.drawable.ic_nav_siguiendo,
            titulo = stringResource(R.string.siguiendo_sin_sesion_titulo),
            descripcion = stringResource(R.string.siguiendo_sin_sesion_descripcion),
            textoBoton = stringResource(R.string.estado_iniciar_sesion),
            focoBoton = focoInicial,
            onClickBoton = acciones.onIrAAjustes,
            modifier = modifier,
        )

        EstadoSiguiendo.SesionCaducada -> EstadoConAccion(
            iconoRes = R.drawable.ic_estado_aviso,
            titulo = stringResource(R.string.estado_sesion_caducada_titulo),
            descripcion = stringResource(R.string.estado_sesion_caducada_descripcion),
            textoBoton = stringResource(R.string.estado_iniciar_sesion),
            focoBoton = focoInicial,
            onClickBoton = acciones.onIrAAjustes,
            modifier = modifier,
        )

        is EstadoSiguiendo.Error -> EstadoConAccion(
            iconoRes = R.drawable.ic_estado_aviso,
            titulo = directos.mensaje,
            textoBoton = stringResource(R.string.siguiendo_reintentar),
            focoBoton = focoInicial,
            onClickBoton = onReintentarDirectos,
            modifier = modifier,
        )

        is EstadoSiguiendo.Listo -> ContenidoSiguiendo(
            datos = datos,
            pestana = pestana,
            onCambiarPestana = onCambiarPestana,
            acciones = acciones,
            focoInicial = focoInicial,
            focosPestanas = focosPestanas,
            focoEnMenu = focoEnMenu,
            onAbrirMosaico = onAbrirMosaico,
            enfocarBotonMosaico = enfocarBotonMosaico,
            onFocoMosaicoConsumido = onFocoMosaicoConsumido,
            modifier = modifier,
        )
    }
}

@Composable
private fun ContenidoSiguiendo(
    datos: DatosSiguiendo,
    pestana: PestanaSiguiendo,
    onCambiarPestana: (PestanaSiguiendo) -> Unit,
    acciones: AccionesSiguiendo,
    focoInicial: FocusRequester,
    focosPestanas: Map<PestanaSiguiendo, FocusRequester>,
    focoEnMenu: () -> Boolean,
    onAbrirMosaico: () -> Unit,
    enfocarBotonMosaico: Boolean,
    onFocoMosaicoConsumido: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val alcance = rememberCoroutineScope()
    // Cada pestaña guarda su posición y su última tarjeta: al volver a ella está como se dejó.
    val memorias = remember { PestanaSiguiendo.entries.associateWith { MemoriaFoco() } }
    val focoContenido = remember { FocusRequester() }
    val estadoResumen = rememberLazyListState()
    val estadosFilas = FilaResumen.entries.associateWith { rememberLazyListState() }
    val rejillaEnVivo = rememberLazyGridState()
    val rejillaVideos = rememberLazyGridState()
    val rejillaCategorias = rememberLazyGridState()
    val rejillaCanales = rememberLazyGridState()

    // Al entrar, si ni la app ni nadie ha dado el foco a algo de aquí (todo está cargando), va a la pestaña.
    val focoDentro = remember { booleanArrayOf(false) }
    LaunchedEffect(Unit) {
        repeat(FOTOGRAMAS_ANTES_DE_ENFOCAR_PESTANA) { withFrameNanos { } }
        if (!focoDentro[0] && !focoEnMenu() && !enfocarBotonMosaico) {
            runCatching { focosPestanas.getValue(pestana).requestFocus() }
        }
    }

    val textos = PestanaSiguiendo.entries.map { stringResource(it.textoRes()) }
    val pestanas = remember(textos) {
        PestanaSiguiendo.entries.mapIndexed { i, p -> Pestana(p, textos[i], focosPestanas.getValue(p)) }
    }

    if (!LocalInspectionMode.current) {
        BackHandler(enabled = !focoEnMenu() && pestanaAlPulsarAtras(pestana) != null) {
            onCambiarPestana(PestanaSiguiendo.RESUMEN)
            val destino = destinoFocoAlCambiarPestana(OrigenCambioPestana.ATRAS, focoEnMenu())
            if (destino == DestinoFocoPestana.PESTANA_ACTIVA) {
                alcance.launch {
                    withFrameNanos { }
                    runCatching { focosPestanas.getValue(PestanaSiguiendo.RESUMEN).requestFocus() }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FondoOled)
            .onFocusChanged { focoDentro[0] = it.hasFocus },
    ) {
        CabeceraSiguiendo(
            pestanas = pestanas,
            activa = pestana,
            onSeleccionar = onCambiarPestana,
            focoContenido = focoContenido,
            focoPestanaActiva = focosPestanas.getValue(pestana),
            hayEnVivo = datos.enVivo.isNotEmpty(),
            onAbrirMosaico = onAbrirMosaico,
            enfocarBotonMosaico = enfocarBotonMosaico,
            onFocoMosaicoConsumido = onFocoMosaicoConsumido,
            modifier = Modifier.padding(
                start = dimensiones.margenHorizontal,
                end = dimensiones.margenHorizontal,
                top = dimensiones.margenVertical,
                bottom = 4.dp,
            ),
        )
        val memoria = memorias.getValue(pestana)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .focusRequester(focoContenido)
                // «Abajo» desde las pestañas o el botón Mosaico lleva a la última tarjeta usada.
                .focusProperties {
                    onEnter = { memoria.enfocarAlBajar() }
                    // «Derecha» en la última tarjeta no salta al botón Mosaico: se queda donde está.
                    onExit = {
                        if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange()
                    }
                }
                .focusGroup(),
        ) {
            if (noSigueANadie(datos.canales, hayDirectos = datos.enVivo.isNotEmpty())) {
                EstadoNoSiguesANadie(foco = focoInicial, onIrAExplorar = acciones.onIrAExplorar)
            } else {
                when (pestana) {
                    PestanaSiguiendo.RESUMEN -> TabResumen(
                        enVivo = datos.enVivo,
                        progresos = datos.progresos,
                        videos = datos.videos,
                        proximos = datos.proximos,
                        categorias = datos.categorias,
                        canales = datos.canales,
                        memoria = memoria,
                        estadoLista = estadoResumen,
                        estadosFilas = estadosFilas,
                        focoInicial = focoInicial,
                        acciones = acciones,
                    )

                    PestanaSiguiendo.EN_VIVO -> TabEnVivo(datos.enVivo, memoria, rejillaEnVivo, focoInicial, acciones)
                    PestanaSiguiendo.VIDEOS -> TabVideos(datos.videos, memoria, rejillaVideos, focoInicial, acciones, datos.enVivo)
                    PestanaSiguiendo.CATEGORIAS ->
                        TabCategorias(datos.categorias, memoria, rejillaCategorias, focoInicial, acciones)

                    PestanaSiguiendo.CANALES -> TabCanales(datos.canales, memoria, rejillaCanales, focoInicial, acciones)
                }
            }
        }
    }
}

private fun PestanaSiguiendo.textoRes(): Int = when (this) {
    PestanaSiguiendo.RESUMEN -> R.string.siguiendo_pestana_resumen
    PestanaSiguiendo.EN_VIVO -> R.string.siguiendo_pestana_en_vivo
    PestanaSiguiendo.VIDEOS -> R.string.siguiendo_pestana_videos
    PestanaSiguiendo.CATEGORIAS -> R.string.siguiendo_pestana_categorias
    PestanaSiguiendo.CANALES -> R.string.siguiendo_pestana_canales
}

/** Las pestañas a la izquierda y, en la misma línea a la derecha, el botón Mosaico si hay alguien en vivo. */
@Composable
private fun CabeceraSiguiendo(
    pestanas: List<Pestana<PestanaSiguiendo>>,
    activa: PestanaSiguiendo,
    onSeleccionar: (PestanaSiguiendo) -> Unit,
    focoContenido: FocusRequester,
    focoPestanaActiva: FocusRequester,
    hayEnVivo: Boolean,
    onAbrirMosaico: () -> Unit,
    enfocarBotonMosaico: Boolean,
    onFocoMosaicoConsumido: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            // «Arriba» desde el contenido entra aquí: siempre a la pestaña abierta, nunca a Mosaico.
            // Solo con Arriba: pedir el foco del botón Mosaico por código o entrar desde el menú no se desvía.
            .focusProperties {
                onEnter = {
                    if (requestedFocusDirection == FocusDirection.Up) {
                        runCatching { focoPestanaActiva.requestFocus() }
                    }
                }
            }
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarraPestanas(
            pestanas = pestanas,
            activa = activa,
            onSeleccionar = onSeleccionar,
            modifier = Modifier.weight(1f),
            // Cada pestaña carga de la red: no se abre al pasar por encima.
            cambio = CambioPestana.AL_PULSAR,
            abajo = focoContenido,
        )
        if (hayEnVivo) {
            BotonMosaico(
                focoContenido = focoContenido,
                onAbrirMosaico = onAbrirMosaico,
                enfocarBotonMosaico = enfocarBotonMosaico,
                onFocoMosaicoConsumido = onFocoMosaicoConsumido,
            )
        }
    }
}

@Composable
private fun BotonMosaico(
    focoContenido: FocusRequester,
    onAbrirMosaico: () -> Unit,
    enfocarBotonMosaico: Boolean,
    onFocoMosaicoConsumido: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val restaurador = LocalRestauradorFoco.current
    val focoBotonMosaico = remember { FocusRequester() }
    var contadorReanudacion by remember { mutableIntStateOf(0) }
    RegistrarFilaFoco(
        fila = FILA_BOTON_MOSAICO,
        orden = 0,
        claves = CLAVES_BOTON_MOSAICO,
        foco = { focoBotonMosaico },
    )

    DisposableEffect(lifecycleOwner) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_RESUME) contadorReanudacion++
        }
        lifecycleOwner.lifecycle.addObserver(observador)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observador) }
    }

    LaunchedEffect(enfocarBotonMosaico, contadorReanudacion) {
        if (enfocarBotonMosaico) pedirFocoTrasFotograma(focoBotonMosaico)
    }

    Button(
        onClick = onAbrirMosaico,
        modifier = Modifier
            .focusRequester(focoBotonMosaico)
            .focusProperties { down = focoContenido }
            .onFocusChanged { estadoFoco ->
                val enResumen = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                if (estadoFoco.isFocused) {
                    restaurador?.recordar(FILA_BOTON_MOSAICO, CLAVE_BOTON_MOSAICO, 0)
                }
                if (estadoFoco.isFocused && enfocarBotonMosaico && enResumen) {
                    onFocoMosaicoConsumido()
                }
            },
        colors = ButtonDefaults.colors(
            containerColor = SuperficieOscura,
            contentColor = TextoClaro,
            focusedContainerColor = AcentoPurpura,
            focusedContentColor = TextoSobreAcento,
        ),
    ) {
        Text(text = stringResource(R.string.mosaico_boton))
    }
}

/**
 * Pide el foco dejando pasar un fotograma: el elemento puede estar apareciendo ahora mismo. Si no
 * hay a dónde ir, lo prueba otra vez un fotograma después y, si sigue sin haberlo, usa [alternativa].
 */
internal suspend fun pedirFocoTrasFotograma(foco: FocusRequester, alternativa: FocusRequester? = null) {
    withFrameNanos { }
    if (runCatching { foco.requestFocus() }.getOrDefault(false)) return
    withFrameNanos { }
    if (runCatching { foco.requestFocus() }.getOrDefault(false)) return
    alternativa?.let { runCatching { it.requestFocus() } }
}
