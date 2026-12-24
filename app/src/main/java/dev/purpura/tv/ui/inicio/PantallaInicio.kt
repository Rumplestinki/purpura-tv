package dev.purpura.tv.ui.inicio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import dev.purpura.tv.R
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.portada.ClipPortada
import dev.purpura.tv.datos.portada.EstadoPortada
import dev.purpura.tv.datos.portada.FalloPortada
import dev.purpura.tv.datos.progreso.AlmacenProgreso
import dev.purpura.tv.datos.progreso.ProgresoVod
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import dev.purpura.tv.ui.siguiendo.SiguiendoViewModel

/** Todo lo que se puede abrir desde Inicio. Se crea una vez, con `remember`. */
@Stable
class AccionesInicio(
    val abrirVod: (ProgresoVod) -> Unit = {},
    val abrirDirecto: (Directo) -> Unit = {},
    val abrirCanal: (Directo) -> Unit = {},
    val abrirClip: (ClipPortada) -> Unit = {},
    val abrirCategoria: (Categoria) -> Unit = {},
    val irAExplorar: () -> Unit = {},
    val irAAjustes: () -> Unit = {},
)

@Composable
fun PantallaInicio(
    almacenProgreso: AlmacenProgreso,
    siguiendoViewModel: SiguiendoViewModel,
    portadaViewModel: PortadaViewModel,
    gestorSesion: GestorSesion,
    acciones: AccionesInicio,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    solicitarFocoAlIniciar: Boolean = true,
) {
    val progresos by almacenProgreso.progresos.collectAsState()
    val portada by portadaViewModel.estado.collectAsState()
    val sesion by gestorSesion.estado.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, siguiendoViewModel, portadaViewModel) {
        val observador = LifecycleEventObserver { _, evento ->
            when (evento) {
                Lifecycle.Event.ON_START -> {
                    siguiendoViewModel.establecerVisible(true)
                    siguiendoViewModel.alAbrirPantalla()
                    portadaViewModel.establecerVisible(true)
                }

                Lifecycle.Event.ON_STOP -> {
                    siguiendoViewModel.establecerVisible(false)
                    portadaViewModel.establecerVisible(false)
                }

                else -> Unit
            }
        }
        val yaIniciado = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        siguiendoViewModel.establecerVisible(yaIniciado)
        lifecycleOwner.lifecycle.addObserver(observador)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observador)
            siguiendoViewModel.establecerVisible(false)
            portadaViewModel.establecerVisible(false)
        }
    }

    PantallaInicio(
        progresos = progresos,
        portada = portada,
        sesion = sesion,
        acciones = acciones,
        onQuitarVod = { progreso -> almacenProgreso.quitar(progreso.idVod) },
        onReintentar = {
            // Si lo que falló fue la lista de seguidos (o la conexión), se empieza por ahí.
            val haySeguidos = siguiendoViewModel.estado.value is EstadoSiguiendo.Listo
            if (!haySeguidos || sesion is EstadoSesion.SinConexion) siguiendoViewModel.reintentar()
            portadaViewModel.reintentar()
        },
        modifier = modifier,
        focoInicial = focoInicial,
        focoEnMenu = focoEnMenu,
        solicitarFocoAlIniciar = solicitarFocoAlIniciar,
    )
}

@Composable
internal fun PantallaInicio(
    progresos: List<ProgresoVod>,
    portada: EstadoPortada,
    sesion: EstadoSesion?,
    acciones: AccionesInicio,
    onQuitarVod: (ProgresoVod) -> Unit,
    onReintentar: () -> Unit,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    solicitarFocoAlIniciar: Boolean = true,
) {
    val progresosVisibles = remember(progresos) {
        progresos.distinctBy { it.idVod }.take(MAX_TARJETAS_FILA_INICIO)
    }
    val fase = resolverFasePortada(portada, sesion)
    val cargando = fase == FasePortada.CARGANDO
    val columna = remember(progresosVisibles, portada, fase) {
        construirColumna(progresosVisibles, portada, fase)
    }
    val filasActuales = remember(columna) { filasDeFoco(columna) }
    val estadoPantalla = resolverEstadoPantallaInicio(filasActuales, fase)
    val estadoFoco = rememberEstadoFocoInicio(
        filasIniciales = filasActuales,
        cargandoInicial = cargando,
    )
    val estadoCarrusel = remember { EstadoCarrusel() }
    SideEffect { estadoFoco.alCambiarColumna(columna.map { it.clave }) }

    var vodParaQuitar by remember { mutableStateOf<ProgresoVod?>(null) }
    var destinoFocoPendiente by remember { mutableStateOf<DestinoFocoInicio?>(null) }
    var idVodEsperandoEliminar by remember { mutableStateOf<String?>(null) }
    var contenidoTieneFoco by remember { mutableStateOf(false) }

    EfectosFocoInicio(
        estadoFoco = estadoFoco,
        filasActuales = filasActuales,
        cargando = cargando,
        focoInicial = focoInicial,
        focoEnMenu = focoEnMenu,
        solicitarFocoAlIniciar = solicitarFocoAlIniciar,
        dialogoAbierto = vodParaQuitar != null,
        contenidoTieneFoco = contenidoTieneFoco,
        destinoFocoPendiente = destinoFocoPendiente,
        idVodEsperandoEliminar = idVodEsperandoEliminar,
        onPendienteConsumido = {
            destinoFocoPendiente = null
            idVodEsperandoEliminar = null
        },
    )

    BackHandler(enabled = vodParaQuitar != null) {
        val idDeVolver = vodParaQuitar?.idVod
        vodParaQuitar = null
        if (idDeVolver != null) {
            idVodEsperandoEliminar = null
            destinoFocoPendiente = DestinoFocoInicio.Tarjeta(FILA_CONTINUAR_VIENDO, idDeVolver)
        }
    }

    val soloCargando = estadoPantalla == EstadoPantallaInicio.CARGANDO
    val mantenerAnclaCarga = debeMantenerAnclaCarga(
        soloCargando = soloCargando,
        estabaSoloCargando = estadoFoco.estabaSoloCargando,
        usuarioMovioFocoEnCarga = estadoFoco.usuarioMovioFocoEnCarga,
    )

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
                .onFocusChanged { estado ->
                    contenidoTieneFoco = estado.hasFocus
                },
        ) {
            if (mantenerAnclaCarga) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRequester(
                            if (soloCargando) focoInicial else estadoFoco.focoAnclaCarga,
                        )
                        .onFocusChanged { estado ->
                            if (estado.isFocused && soloCargando) {
                                estadoFoco.registrarFocoEnCarga()
                            }
                        }
                        .focusable(),
                )
            }

            when (estadoPantalla) {
                EstadoPantallaInicio.BIENVENIDA -> {
                    EstadoBienvenidaInicio(
                        focoBoton = focoInicial,
                        onIniciarSesion = acciones.irAAjustes,
                    )
                }

                EstadoPantallaInicio.SIN_CONEXION,
                EstadoPantallaInicio.ERROR,
                -> {
                    EstadoReintentarInicio(
                        mensaje = mensajeDeFallo(fase, portada),
                        focoBoton = focoInicial,
                        onReintentar = onReintentar,
                    )
                }

                EstadoPantallaInicio.VACIO_CON_SESION -> {
                    EstadoVacioInicio(
                        focoBoton = focoInicial,
                        onExplorarDirectos = acciones.irAExplorar,
                    )
                }

                // La misma columna: al llegar el contenido, cada hueco se cambia en su sitio.
                EstadoPantallaInicio.CARGANDO,
                EstadoPantallaInicio.CONTENIDO,
                -> {
                    ColumnaInicio(
                        columna = columna,
                        filasActuales = filasActuales,
                        estadoFoco = estadoFoco,
                        estadoCarrusel = estadoCarrusel,
                        focoInicial = focoInicial,
                        acciones = acciones,
                        videosHabilitados = vodParaQuitar == null,
                        onAbrirOpciones = { progreso -> vodParaQuitar = progreso },
                        mensajeFallo = mensajeDeFallo(fase, portada),
                        onReintentar = onReintentar,
                    )
                }
            }

            val vodSeleccionado = vodParaQuitar
            if (vodSeleccionado != null) {
                DialogoQuitarDeLista(
                    progreso = vodSeleccionado,
                    onConfirmarQuitar = {
                        destinoFocoPendiente = calcularFocoTrasQuitarVod(
                            filas = filasActuales,
                            idEliminado = vodSeleccionado.idVod,
                            ultimoIdPorFila = estadoFoco.ultimoIdPorFila,
                            cargando = cargando,
                        )
                        idVodEsperandoEliminar = vodSeleccionado.idVod
                        vodParaQuitar = null
                        onQuitarVod(vodSeleccionado)
                    },
                    onCancelar = {
                        idVodEsperandoEliminar = null
                        destinoFocoPendiente = DestinoFocoInicio.Tarjeta(
                            fila = FILA_CONTINUAR_VIENDO,
                            id = vodSeleccionado.idVod,
                        )
                        vodParaQuitar = null
                    },
                )
            }
        }
    }
}

@Composable
private fun mensajeDeFallo(fase: FasePortada, portada: EstadoPortada): String = stringResource(
    when {
        fase == FasePortada.SIN_CONEXION -> R.string.sin_conexion_mensaje
        (portada as? EstadoPortada.Error)?.fallo == FalloPortada.LIMITE_EXCEDIDO -> R.string.siguiendo_error_limite
        else -> R.string.siguiendo_error_generico
    },
)

@Composable
private fun ColumnaInicio(
    columna: List<ElementoInicio>,
    filasActuales: FilasInicio,
    estadoFoco: EstadoFocoInicio,
    estadoCarrusel: EstadoCarrusel,
    focoInicial: FocusRequester,
    acciones: AccionesInicio,
    videosHabilitados: Boolean,
    onAbrirOpciones: (ProgresoVod) -> Unit,
    mensajeFallo: String,
    onReintentar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val primeraFila = filasActuales.filas.firstOrNull()?.id
    LazyColumn(
        state = estadoFoco.listStateColumna,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = dimensiones.margenVertical),
        verticalArrangement = Arrangement.spacedBy(dimensiones.espaciadoSecciones),
    ) {
        items(
            items = columna,
            key = { it.clave },
            contentType = { it::class },
        ) { elemento ->
            val fila = elemento.clave
            val focoPrimera = estadoFoco.focoPrimeraTarjetaDe(fila, primeraFila, focoInicial)
            val antesDeAbrir: (String) -> Unit = { id ->
                estadoFoco.registrarTarjetaAbierta(fila = fila, id = id, filasActuales = filasActuales)
            }
            ContenedorFilaInicio(
                onCambioFoco = { tieneFoco -> estadoFoco.alCambiarFocoFila(fila, tieneFoco) },
            ) {
                when (elemento) {
                    is ElementoInicio.Destacados -> CarruselDestacados(
                        destacados = elemento.directos,
                        estado = estadoCarrusel,
                        onAbrirDirecto = { directo ->
                            antesDeAbrir(fila)
                            acciones.abrirDirecto(directo)
                        },
                        onAbrirCanal = { directo ->
                            antesDeAbrir(fila)
                            acciones.abrirCanal(directo)
                        },
                        modificadorFoco = Modifier.focoFilaUnica(estadoFoco, fila, focoPrimera),
                    )

                    is ElementoInicio.ContinuarViendo -> FilaContinuarViendo(
                        progresos = elemento.progresos,
                        estadoFoco = estadoFoco,
                        focoPrimeraTarjeta = focoPrimera,
                        onAbrirVod = { progreso ->
                            antesDeAbrir(progreso.idVod)
                            acciones.abrirVod(progreso)
                        },
                        onAbrirOpciones = onAbrirOpciones,
                        habilitado = videosHabilitados,
                    )

                    is ElementoInicio.DePortada -> FilaDePortada(
                        fila = elemento.fila,
                        conAyuda = elemento.conAyuda,
                        estadoFoco = estadoFoco,
                        focoPrimeraTarjeta = focoPrimera,
                        acciones = acciones,
                        onAntesDeAbrir = antesDeAbrir,
                    )

                    ElementoInicio.Reintentar -> FilaReintentarInicio(
                        mensaje = mensajeFallo,
                        onReintentar = onReintentar,
                        modificadorBoton = Modifier.focoFilaUnica(estadoFoco, fila, focoPrimera),
                    )

                    ElementoInicio.EsqueletoDestacados -> EsqueletoCarrusel()
                    is ElementoInicio.EsqueletoFila -> EsqueletoFilaInicio()
                }
            }
        }
    }
}
