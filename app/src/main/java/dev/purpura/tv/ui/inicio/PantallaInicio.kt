package dev.purpura.tv.ui.inicio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.progreso.AlmacenProgreso
import dev.purpura.tv.datos.progreso.ProgresoVod
import dev.purpura.tv.ui.comun.FilaDirectos
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import dev.purpura.tv.ui.siguiendo.SiguiendoViewModel

@Composable
fun PantallaInicio(
    almacenProgreso: AlmacenProgreso,
    siguiendoViewModel: SiguiendoViewModel,
    onAbrirVod: (ProgresoVod) -> Unit,
    onAbrirDirecto: (Directo) -> Unit,
    onExplorarDirectos: () -> Unit,
    modifier: Modifier = Modifier,
    onAbrirCanal: ((Directo) -> Unit)? = null,
    gestorSesion: GestorSesion? = null,
    onIrAAjustes: () -> Unit = {},
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    solicitarFocoAlIniciar: Boolean = true,
) {
    val progresos by almacenProgreso.progresos.collectAsState()
    val estadoDirectos by siguiendoViewModel.estado.collectAsState()
    val estadoSesion = gestorSesion?.estado?.collectAsState()?.value
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, siguiendoViewModel) {
        val observador = LifecycleEventObserver { _, evento ->
            when (evento) {
                Lifecycle.Event.ON_START -> {
                    siguiendoViewModel.establecerVisible(true)
                    siguiendoViewModel.alAbrirPantalla()
                }

                Lifecycle.Event.ON_STOP -> siguiendoViewModel.establecerVisible(false)
                else -> Unit
            }
        }
        val yaIniciado = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        siguiendoViewModel.establecerVisible(yaIniciado)
        lifecycleOwner.lifecycle.addObserver(observador)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observador)
            siguiendoViewModel.establecerVisible(false)
        }
    }

    PantallaInicio(
        progresos = progresos,
        estadoDirectos = estadoDirectos,
        estadoSesion = estadoSesion,
        onAbrirVod = onAbrirVod,
        onAbrirDirecto = onAbrirDirecto,
        onAbrirCanal = onAbrirCanal,
        onQuitarVod = { progreso -> almacenProgreso.quitar(progreso.idVod) },
        onExplorarDirectos = onExplorarDirectos,
        onIrAAjustes = onIrAAjustes,
        onReintentarConexion = { gestorSesion?.reintentarConexion() },
        onReintentarDirectos = siguiendoViewModel::reintentar,
        modifier = modifier,
        focoInicial = focoInicial,
        focoEnMenu = focoEnMenu,
        solicitarFocoAlIniciar = solicitarFocoAlIniciar,
    )
}

@Composable
fun PantallaInicio(
    progresos: List<ProgresoVod>,
    estadoDirectos: EstadoSiguiendo = EstadoSiguiendo.SinSesion,
    estadoSesion: EstadoSesion? = null,
    onAbrirVod: (ProgresoVod) -> Unit,
    onAbrirDirecto: (Directo) -> Unit = {},
    onAbrirCanal: ((Directo) -> Unit)? = null,
    onQuitarVod: (ProgresoVod) -> Unit,
    onExplorarDirectos: () -> Unit,
    onIrAAjustes: () -> Unit = {},
    onReintentarConexion: () -> Unit = {},
    onReintentarDirectos: () -> Unit = {},
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    solicitarFocoAlIniciar: Boolean = true,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val progresosVisibles = remember(progresos) {
        progresos.distinctBy { it.idVod }.take(MAX_TARJETAS_FILA_INICIO)
    }
    val enVivoVisibles = remember(estadoDirectos) {
        (estadoDirectos as? EstadoSiguiendo.Listo)?.enVivo
            .orEmpty()
            .distinctBy { it.login }
            .take(MAX_TARJETAS_FILA_INICIO)
    }
    val recomendadosVisibles = remember(estadoDirectos) {
        (estadoDirectos as? EstadoSiguiendo.Listo)?.recomendados
            .orEmpty()
            .distinctBy { it.login }
            .take(MAX_TARJETAS_FILA_INICIO)
    }
    val cargandoDirectos = estadoDirectos is EstadoSiguiendo.Cargando ||
        estadoSesion is EstadoSesion.Restaurando
    val filasActuales = remember(progresosVisibles, enVivoVisibles, recomendadosVisibles) {
        FilasInicio(
            continuarViendo = progresosVisibles.map { it.idVod },
            enDirecto = enVivoVisibles.map { it.login },
            recomendados = recomendadosVisibles.map { it.login },
        )
    }
    val estadoPantalla = resolverEstadoPantallaInicio(
        filas = filasActuales,
        estadoDirectos = estadoDirectos,
        estadoSesion = estadoSesion,
    )
    val primeraFilaVisible = filasActuales.filasVisibles().firstOrNull()
    val estadoFoco = rememberEstadoFocoInicio(
        filasIniciales = filasActuales,
        cargandoInicial = cargandoDirectos,
    )

    var vodParaQuitar by remember { mutableStateOf<ProgresoVod?>(null) }
    var destinoFocoPendiente by remember { mutableStateOf<DestinoFocoInicio?>(null) }
    var idVodEsperandoEliminar by remember { mutableStateOf<String?>(null) }
    var contenidoTieneFoco by remember { mutableStateOf(false) }

    EfectosFocoInicio(
        estadoFoco = estadoFoco,
        filasActuales = filasActuales,
        cargandoDirectos = cargandoDirectos,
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
            destinoFocoPendiente = DestinoFocoInicio.Tarjeta(FilaInicio.CONTINUAR_VIENDO, idDeVolver)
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
                EstadoPantallaInicio.CARGANDO -> {
                    EstadoCargaInicio()
                }

                EstadoPantallaInicio.BIENVENIDA -> {
                    EstadoBienvenidaInicio(
                        focoBoton = focoInicial,
                        onIniciarSesion = onIrAAjustes,
                    )
                }

                EstadoPantallaInicio.SIN_CONEXION -> {
                    EstadoReintentarInicio(
                        mensaje = stringResource(R.string.sin_conexion_mensaje),
                        focoBoton = focoInicial,
                        onReintentar = onReintentarConexion,
                    )
                }

                EstadoPantallaInicio.ERROR -> {
                    EstadoReintentarInicio(
                        mensaje = (estadoDirectos as? EstadoSiguiendo.Error)?.mensaje.orEmpty(),
                        focoBoton = focoInicial,
                        onReintentar = onReintentarDirectos,
                    )
                }

                EstadoPantallaInicio.VACIO_CON_SESION -> {
                    EstadoVacioInicio(
                        focoBoton = focoInicial,
                        onExplorarDirectos = onExplorarDirectos,
                    )
                }

                EstadoPantallaInicio.CONTENIDO -> {
                    LazyColumn(
                        state = estadoFoco.listStateColumna,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = dimensiones.margenVertical),
                        verticalArrangement = Arrangement.spacedBy(dimensiones.espaciadoSecciones),
                    ) {
                        if (progresosVisibles.isNotEmpty()) {
                            item(key = "fila_continuar_viendo") {
                                ContenedorFilaInicio {
                                    FilaContinuarViendo(
                                        progresos = progresosVisibles,
                                        onAbrirVod = { progreso ->
                                            estadoFoco.registrarTarjetaAbierta(
                                                fila = FilaInicio.CONTINUAR_VIENDO,
                                                id = progreso.idVod,
                                                filasActuales = filasActuales,
                                            )
                                            onAbrirVod(progreso)
                                        },
                                        onAbrirOpciones = { progreso ->
                                            vodParaQuitar = progreso
                                        },
                                        habilitado = vodParaQuitar == null,
                                        focoPrimeraTarjeta = estadoFoco.focoPrimeraTarjetaDe(
                                            fila = FilaInicio.CONTINUAR_VIENDO,
                                            primeraFilaVisible = primeraFilaVisible,
                                            focoInicial = focoInicial,
                                        ),
                                        listState = estadoFoco.listStateContinuar,
                                        focosTarjetas = estadoFoco.focosContinuar,
                                        ultimoIdInicial = estadoFoco.ultimoIdPorFila[FilaInicio.CONTINUAR_VIENDO],
                                        onTarjetaEnfocada = { progreso ->
                                            estadoFoco.registrarTarjetaEnfocada(
                                                fila = FilaInicio.CONTINUAR_VIENDO,
                                                id = progreso.idVod,
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        if (enVivoVisibles.isNotEmpty()) {
                            item(key = "fila_en_directo") {
                                FilaDirectosInicio(
                                    titulo = stringResource(R.string.inicio_titulo_en_directo_ahora),
                                    fila = FilaInicio.EN_DIRECTO,
                                    directos = enVivoVisibles,
                                    estadoFoco = estadoFoco,
                                    filasActuales = filasActuales,
                                    primeraFilaVisible = primeraFilaVisible,
                                    focoInicial = focoInicial,
                                    onAbrirDirecto = onAbrirDirecto,
                                    onAbrirCanal = onAbrirCanal,
                                    mostrarAyudaCanal = onAbrirCanal != null,
                                )
                            }
                        }

                        if (recomendadosVisibles.isNotEmpty()) {
                            item(key = "fila_recomendados") {
                                FilaDirectosInicio(
                                    titulo = stringResource(R.string.inicio_titulo_recomendados),
                                    fila = FilaInicio.RECOMENDADOS,
                                    directos = recomendadosVisibles,
                                    estadoFoco = estadoFoco,
                                    filasActuales = filasActuales,
                                    primeraFilaVisible = primeraFilaVisible,
                                    focoInicial = focoInicial,
                                    onAbrirDirecto = onAbrirDirecto,
                                    onAbrirCanal = onAbrirCanal,
                                    mostrarAyudaCanal = enVivoVisibles.isEmpty() && onAbrirCanal != null,
                                )
                            }
                        }

                        if (cargandoDirectos) {
                            item(key = "cargando_directos") {
                                IndicadorCargaDirectosDiscreto()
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
                        destinoFocoPendiente = calcularFocoTrasQuitarVod(
                            filas = filasActuales,
                            idEliminado = vodSeleccionado.idVod,
                            ultimoIdPorFila = estadoFoco.ultimoIdPorFila,
                            cargandoDirectos = cargandoDirectos,
                        )
                        idVodEsperandoEliminar = vodSeleccionado.idVod
                        vodParaQuitar = null
                        onQuitarVod(vodSeleccionado)
                    },
                    onCancelar = {
                        idVodEsperandoEliminar = null
                        destinoFocoPendiente = DestinoFocoInicio.Tarjeta(
                            fila = FilaInicio.CONTINUAR_VIENDO,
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
private fun FilaDirectosInicio(
    titulo: String,
    fila: FilaInicio,
    directos: List<Directo>,
    estadoFoco: EstadoFocoInicio,
    filasActuales: FilasInicio,
    primeraFilaVisible: FilaInicio?,
    focoInicial: FocusRequester,
    onAbrirDirecto: (Directo) -> Unit,
    onAbrirCanal: ((Directo) -> Unit)?,
    mostrarAyudaCanal: Boolean,
) {
    val listState = if (fila == FilaInicio.EN_DIRECTO) {
        estadoFoco.listStateEnDirecto
    } else {
        estadoFoco.listStateRecomendados
    }
    val focosTarjetas = if (fila == FilaInicio.EN_DIRECTO) {
        estadoFoco.focosEnDirecto
    } else {
        estadoFoco.focosRecomendados
    }
    ContenedorFilaInicio {
        FilaDirectos(
            titulo = titulo,
            directos = directos,
            focoPrimeraTarjeta = estadoFoco.focoPrimeraTarjetaDe(
                fila = fila,
                primeraFilaVisible = primeraFilaVisible,
                focoInicial = focoInicial,
            ),
            onClickDirecto = { directo ->
                estadoFoco.registrarTarjetaAbierta(
                    fila = fila,
                    id = directo.login,
                    filasActuales = filasActuales,
                )
                onAbrirDirecto(directo)
            },
            onMantenerDirecto = onAbrirCanal?.let { accion ->
                { directo ->
                    estadoFoco.registrarTarjetaAbierta(
                        fila = fila,
                        id = directo.login,
                        filasActuales = filasActuales,
                    )
                    accion(directo)
                }
            },
            textoAyuda = if (mostrarAyudaCanal) {
                stringResource(R.string.canal_ayuda_mantener_ok)
            } else {
                null
            },
            listState = listState,
            focosTarjetas = focosTarjetas,
            ultimoLoginInicial = estadoFoco.ultimoIdPorFila[fila],
            idFilaFoco = fila.name,
            ordenFilaFoco = fila.ordinal,
            onTarjetaEnfocada = { directo ->
                estadoFoco.registrarTarjetaEnfocada(fila = fila, id = directo.login)
            },
        )
    }
}
