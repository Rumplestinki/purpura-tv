package dev.purpura.tv.ui.inicio

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

@Stable
internal class EstadoFocoInicio(
    val listStateColumna: LazyListState,
    val listStateContinuar: LazyListState,
    val listStateEnDirecto: LazyListState,
    val listStateRecomendados: LazyListState,
    filasIniciales: FilasInicio,
    cargandoInicial: Boolean,
) {
    val focosContinuar: MutableMap<String, FocusRequester> = mutableMapOf()
    val focosEnDirecto: MutableMap<String, FocusRequester> = mutableMapOf()
    val focosRecomendados: MutableMap<String, FocusRequester> = mutableMapOf()

    val focoFilaContinuar: FocusRequester = FocusRequester()
    val focoFilaEnDirecto: FocusRequester = FocusRequester()
    val focoFilaRecomendados: FocusRequester = FocusRequester()
    val focoAnclaCarga: FocusRequester = FocusRequester()

    val ultimoIdPorFila: MutableMap<FilaInicio, String> = mutableMapOf()

    var ultimaTarjeta: DestinoFocoInicio.Tarjeta? = null
    var tarjetaAbierta: DestinoFocoInicio.Tarjeta? = null
    var filasAlAbrir: FilasInicio? = null
    var resumeAlAbrir: Int = 0
    var filasAnteriores: FilasInicio = filasIniciales
    var estabaSoloCargando: Boolean by mutableStateOf(filasIniciales.estaVacio && cargandoInicial)
    var usuarioMovioFocoEnCarga: Boolean by mutableStateOf(false)
    var cargaRecibioFoco: Boolean by mutableStateOf(false)

    var enPrimerPlano: Boolean by mutableStateOf(true)
    var contadorResume: Int by mutableIntStateOf(0)

    fun registrarFocoEnCarga() {
        cargaRecibioFoco = true
        usuarioMovioFocoEnCarga = false
    }

    fun registrarTarjetaEnfocada(fila: FilaInicio, id: String) {
        ultimoIdPorFila[fila] = id
        ultimaTarjeta = DestinoFocoInicio.Tarjeta(fila = fila, id = id)
    }

    fun registrarTarjetaAbierta(
        fila: FilaInicio,
        id: String,
        filasActuales: FilasInicio,
    ) {
        tarjetaAbierta = DestinoFocoInicio.Tarjeta(fila = fila, id = id)
        filasAlAbrir = filasActuales
        resumeAlAbrir = contadorResume
    }

    fun focoPrimeraTarjetaDe(
        fila: FilaInicio,
        primeraFilaVisible: FilaInicio?,
        focoInicial: FocusRequester,
    ): FocusRequester {
        if (fila == primeraFilaVisible) return focoInicial
        return when (fila) {
            FilaInicio.CONTINUAR_VIENDO -> focoFilaContinuar
            FilaInicio.EN_DIRECTO -> focoFilaEnDirecto
            FilaInicio.RECOMENDADOS -> focoFilaRecomendados
        }
    }

    suspend fun enfocar(
        destino: DestinoFocoInicio,
        filasActuales: FilasInicio,
        focoInicial: FocusRequester,
    ) {
        when (destino) {
            DestinoFocoInicio.EstadoVacio,
            DestinoFocoInicio.IndicadorCarga,
            -> {
                withFrameNanos { }
                if (runCatching { focoInicial.requestFocus() }.isFailure) {
                    withFrameNanos { }
                    runCatching { focoInicial.requestFocus() }
                }
            }

            is DestinoFocoInicio.Tarjeta -> {
                val indiceFila = filasActuales.indiceDeFila(destino.fila)
                if (indiceFila >= 0) {
                    listStateColumna.scrollToItem(indiceFila)
                }
                val idsFila = filasActuales.idsDe(destino.fila)
                val indiceTarjeta = idsFila.indexOf(destino.id).coerceAtLeast(0)
                val idObjetivo = idsFila.getOrNull(indiceTarjeta) ?: return
                val listStateFila = when (destino.fila) {
                    FilaInicio.CONTINUAR_VIENDO -> listStateContinuar
                    FilaInicio.EN_DIRECTO -> listStateEnDirecto
                    FilaInicio.RECOMENDADOS -> listStateRecomendados
                }
                val focosFila = when (destino.fila) {
                    FilaInicio.CONTINUAR_VIENDO -> focosContinuar
                    FilaInicio.EN_DIRECTO -> focosEnDirecto
                    FilaInicio.RECOMENDADOS -> focosRecomendados
                }
                listStateFila.scrollToItem(indiceTarjeta)
                withFrameNanos { }
                if (focosFila[idObjetivo] == null) {
                    withFrameNanos { }
                }
                val focoObjetivo = focosFila[idObjetivo]
                    ?: if (indiceFila == 0 && indiceTarjeta == 0) focoInicial else null
                if (focoObjetivo != null && runCatching { focoObjetivo.requestFocus() }.isFailure) {
                    withFrameNanos { }
                    runCatching { focoObjetivo.requestFocus() }
                }
                registrarTarjetaEnfocada(fila = destino.fila, id = idObjetivo)
            }
        }
    }
}

@Composable
internal fun rememberEstadoFocoInicio(
    filasIniciales: FilasInicio,
    cargandoInicial: Boolean,
): EstadoFocoInicio {
    val listStateColumna = rememberLazyListState()
    val listStateContinuar = rememberLazyListState()
    val listStateEnDirecto = rememberLazyListState()
    val listStateRecomendados = rememberLazyListState()
    return remember(
        listStateColumna,
        listStateContinuar,
        listStateEnDirecto,
        listStateRecomendados,
    ) {
        EstadoFocoInicio(
            listStateColumna = listStateColumna,
            listStateContinuar = listStateContinuar,
            listStateEnDirecto = listStateEnDirecto,
            listStateRecomendados = listStateRecomendados,
            filasIniciales = filasIniciales,
            cargandoInicial = cargandoInicial,
        )
    }
}

@Composable
internal fun EfectosFocoInicio(
    estadoFoco: EstadoFocoInicio,
    filasActuales: FilasInicio,
    cargandoDirectos: Boolean,
    focoInicial: FocusRequester,
    focoEnMenu: () -> Boolean,
    solicitarFocoAlIniciar: Boolean,
    dialogoAbierto: Boolean,
    contenidoTieneFoco: Boolean,
    destinoFocoPendiente: DestinoFocoInicio?,
    idVodEsperandoEliminar: String?,
    onPendienteConsumido: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val ventanaEnfocada = LocalWindowInfo.current.isWindowFocused
    val enPrimerPlano = estadoFoco.enPrimerPlano
    val contadorResume = estadoFoco.contadorResume
    val soloCargando = filasActuales.estaVacio && cargandoDirectos
    val focoEnMenuActual by rememberUpdatedState(focoEnMenu)

    DisposableEffect(lifecycleOwner, estadoFoco) {
        val observador = LifecycleEventObserver { _, evento ->
            when (evento) {
                Lifecycle.Event.ON_RESUME -> {
                    estadoFoco.enPrimerPlano = true
                    estadoFoco.contadorResume++
                }

                Lifecycle.Event.ON_PAUSE -> {
                    estadoFoco.enPrimerPlano = false
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observador)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observador)
        }
    }

    LaunchedEffect(soloCargando, estadoFoco.cargaRecibioFoco) {
        snapshotFlow { focoEnMenuActual() }
            .distinctUntilChanged()
            .collect { enMenu ->
                if (
                    debeRegistrarMenuAbiertoEnCarga(
                        soloCargando = soloCargando,
                        cargaTuvoFoco = estadoFoco.cargaRecibioFoco,
                        focoEnMenu = enMenu,
                    )
                ) {
                    estadoFoco.usuarioMovioFocoEnCarga = true
                }
            }
    }

    if (solicitarFocoAlIniciar) {
        LaunchedEffect(focoInicial) {
            withFrameNanos { }
            runCatching { focoInicial.requestFocus() }
        }
    }

    LaunchedEffect(
        destinoFocoPendiente,
        idVodEsperandoEliminar,
        filasActuales,
        cargandoDirectos,
        dialogoAbierto,
        enPrimerPlano,
        ventanaEnfocada,
    ) {
        val destino = destinoFocoPendiente ?: return@LaunchedEffect
        if (dialogoAbierto || !enPrimerPlano || !ventanaEnfocada) return@LaunchedEffect
        if (idVodEsperandoEliminar != null && idVodEsperandoEliminar in filasActuales.continuarViendo) {
            return@LaunchedEffect
        }
        val destinoEfectivo = when (destino) {
            is DestinoFocoInicio.Tarjeta -> if (destino.id in filasActuales.idsDe(destino.fila)) {
                destino
            } else {
                calcularFocoInicial(filas = filasActuales, cargandoDirectos = cargandoDirectos)
            }

            DestinoFocoInicio.EstadoVacio,
            DestinoFocoInicio.IndicadorCarga,
            -> calcularFocoInicial(filas = filasActuales, cargandoDirectos = cargandoDirectos)
        }
        estadoFoco.enfocar(destinoEfectivo, filasActuales, focoInicial)
        estadoFoco.filasAnteriores = filasActuales
        val ahoraSoloCargando = filasActuales.estaVacio && cargandoDirectos
        estadoFoco.estabaSoloCargando = ahoraSoloCargando
        if (ahoraSoloCargando) {
            val enMenu = focoEnMenuActual()
            estadoFoco.cargaRecibioFoco = !enMenu
            estadoFoco.usuarioMovioFocoEnCarga = enMenu
        } else {
            estadoFoco.cargaRecibioFoco = false
            estadoFoco.usuarioMovioFocoEnCarga = false
        }
        onPendienteConsumido()
    }

    val focoEnMenuAlReanudar = remember(
        contadorResume,
        enPrimerPlano,
        ventanaEnfocada,
        filasActuales,
        cargandoDirectos,
    ) {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    LaunchedEffect(contadorResume, enPrimerPlano, ventanaEnfocada, filasActuales, cargandoDirectos) {
        val abierta = estadoFoco.tarjetaAbierta ?: return@LaunchedEffect
        if (contadorResume <= estadoFoco.resumeAlAbrir) return@LaunchedEffect
        if (!enPrimerPlano || !ventanaEnfocada || focoEnMenuAlReanudar || dialogoAbierto) return@LaunchedEffect
        val destino = calcularFocoAlVolver(
            filasAnteriores = estadoFoco.filasAlAbrir ?: estadoFoco.filasAnteriores,
            filasActuales = filasActuales,
            tarjetaAbierta = abierta,
            ultimaTarjetaEnfocada = estadoFoco.ultimaTarjeta,
            ultimoIdPorFila = estadoFoco.ultimoIdPorFila,
            cargandoDirectos = cargandoDirectos,
        )
        estadoFoco.enfocar(destino, filasActuales, focoInicial)
        estadoFoco.tarjetaAbierta = null
        estadoFoco.filasAlAbrir = null
        estadoFoco.filasAnteriores = filasActuales
    }

    val focoEnMenuAlCambiarFilas = remember(
        filasActuales,
        cargandoDirectos,
        enPrimerPlano,
        ventanaEnfocada,
        dialogoAbierto,
        destinoFocoPendiente,
    ) {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    LaunchedEffect(
        filasActuales,
        cargandoDirectos,
        enPrimerPlano,
        ventanaEnfocada,
        dialogoAbierto,
        destinoFocoPendiente,
    ) {
        if (
            !enPrimerPlano ||
            !ventanaEnfocada ||
            dialogoAbierto ||
            destinoFocoPendiente != null ||
            estadoFoco.tarjetaAbierta != null
        ) {
            return@LaunchedEffect
        }
        if (filasActuales.estaVacio && cargandoDirectos) {
            estadoFoco.estabaSoloCargando = true
            estadoFoco.filasAnteriores = filasActuales
            return@LaunchedEffect
        }
        if (estadoFoco.estabaSoloCargando) {
            val destino = calcularFocoAlLlegarContenidoInicial(
                estabaSoloCargando = true,
                usuarioMovioFoco = estadoFoco.usuarioMovioFocoEnCarga,
                focoEnMenu = focoEnMenuAlCambiarFilas,
                filas = filasActuales,
                cargandoDirectos = cargandoDirectos,
                cargaTuvoFoco = estadoFoco.cargaRecibioFoco,
            )
            if (destino != null) {
                estadoFoco.enfocar(destino, filasActuales, focoInicial)
            }
            estadoFoco.estabaSoloCargando = false
            estadoFoco.usuarioMovioFocoEnCarga = false
            estadoFoco.cargaRecibioFoco = false
            estadoFoco.filasAnteriores = filasActuales
            return@LaunchedEffect
        }
        if (estadoFoco.filasAnteriores != filasActuales) {
            val anteriores = estadoFoco.filasAnteriores
            estadoFoco.filasAnteriores = filasActuales
            if (!focoEnMenuAlCambiarFilas) {
                val destino = calcularFocoTrasCambioDatos(
                    filasAnteriores = anteriores,
                    filasActuales = filasActuales,
                    tarjetaEnfocada = estadoFoco.ultimaTarjeta,
                    ultimoIdPorFila = estadoFoco.ultimoIdPorFila,
                    cargandoDirectos = cargandoDirectos,
                )
                if (destino != null) {
                    estadoFoco.enfocar(destino, filasActuales, focoInicial)
                }
            }
        }
    }

    LaunchedEffect(
        filasActuales,
        cargandoDirectos,
        contenidoTieneFoco,
        dialogoAbierto,
        enPrimerPlano,
        ventanaEnfocada,
        destinoFocoPendiente,
    ) {
        if (
            !enPrimerPlano ||
            !ventanaEnfocada ||
            dialogoAbierto ||
            contenidoTieneFoco ||
            destinoFocoPendiente != null ||
            estadoFoco.tarjetaAbierta != null
        ) {
            return@LaunchedEffect
        }
        snapshotFlow { focoEnMenuActual() }
            .distinctUntilChanged()
            .collectLatest { enMenu ->
                if (enMenu) return@collectLatest
                withFrameNanos { }
                withFrameNanos { }
                if (
                    estadoFoco.enPrimerPlano &&
                    ventanaEnfocada &&
                    !focoEnMenuActual() &&
                    !dialogoAbierto &&
                    !contenidoTieneFoco &&
                    destinoFocoPendiente == null &&
                    estadoFoco.tarjetaAbierta == null
                ) {
                    val destino = calcularFocoAlVolver(
                        filasAnteriores = estadoFoco.filasAnteriores,
                        filasActuales = filasActuales,
                        tarjetaAbierta = null,
                        ultimaTarjetaEnfocada = estadoFoco.ultimaTarjeta,
                        ultimoIdPorFila = estadoFoco.ultimoIdPorFila,
                        cargandoDirectos = cargandoDirectos,
                    )
                    estadoFoco.enfocar(destino, filasActuales, focoInicial)
                }
            }
    }
}
