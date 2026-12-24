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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.purpura.tv.ui.comun.LocalRestauradorFoco
import dev.purpura.tv.ui.comun.PosicionFila
import dev.purpura.tv.ui.comun.RegistrarFilaFoco
import dev.purpura.tv.ui.comun.TarjetaEnFila
import dev.purpura.tv.ui.comun.posicionTrasCambio
import dev.purpura.tv.ui.explorar.PeticionFoco
import dev.purpura.tv.ui.explorar.aplicarPeticionFoco
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/** Desplazamiento y focos de una fila. Sobrevive a que la fila salga de la vista. */
@Stable
internal class EstadoFilaInicio {
    val listState = LazyListState()
    val focosTarjetas: MutableMap<String, FocusRequester> = mutableMapOf()
    val focoPrimeraTarjeta = FocusRequester()
}

private const val INTENTOS_FOCO = 5

@Stable
internal class EstadoFocoInicio(
    val listStateColumna: LazyListState,
    filasIniciales: FilasInicio,
    cargandoInicial: Boolean,
) {
    private val estadosFila: MutableMap<String, EstadoFilaInicio> = mutableMapOf()

    /** Claves de todo lo que hay en la columna, también lo que no recibe el foco. */
    var clavesColumna: List<String> = emptyList()
        private set

    val focoAnclaCarga: FocusRequester = FocusRequester()

    val ultimoIdPorFila: MutableMap<String, String> = mutableMapOf()

    var ultimaTarjeta: DestinoFocoInicio.Tarjeta? = null
        private set
    var tarjetaConFoco: DestinoFocoInicio.Tarjeta? = null
        private set
    var filaConFoco: String? = null
        private set
    var tarjetaAbierta: DestinoFocoInicio.Tarjeta? = null
    var filasAlAbrir: FilasInicio? = null
    var resumeAlAbrir: Int = 0
    var filasAnteriores: FilasInicio = filasIniciales
    var estabaSoloCargando: Boolean by mutableStateOf(filasIniciales.estaVacio && cargandoInicial)
    var usuarioMovioFocoEnCarga: Boolean by mutableStateOf(false)
    var cargaRecibioFoco: Boolean by mutableStateOf(false)

    var enPrimerPlano: Boolean by mutableStateOf(true)
    var contadorResume: Int by mutableIntStateOf(0)

    fun estadoDe(fila: String): EstadoFilaInicio = estadosFila.getOrPut(fila) { EstadoFilaInicio() }

    fun ordenDe(fila: String): Int = clavesColumna.indexOf(fila)

    fun registrarFocoEnCarga() {
        cargaRecibioFoco = true
        usuarioMovioFocoEnCarga = false
    }

    fun alCambiarFocoFila(fila: String, tieneFoco: Boolean) {
        if (tieneFoco) {
            filaConFoco = fila
        } else if (filaConFoco == fila) {
            filaConFoco = null
        }
    }

    fun alCambiarFocoTarjeta(fila: String, id: String, tieneFoco: Boolean) {
        val tarjeta = DestinoFocoInicio.Tarjeta(fila = fila, id = id)
        if (tieneFoco) {
            tarjetaConFoco = tarjeta
            ultimaTarjeta = tarjeta
            ultimoIdPorFila[fila] = id
        } else if (tarjetaConFoco == tarjeta) {
            tarjetaConFoco = null
        }
    }

    fun registrarTarjetaAbierta(
        fila: String,
        id: String,
        filasActuales: FilasInicio,
    ) {
        tarjetaAbierta = DestinoFocoInicio.Tarjeta(fila = fila, id = id)
        filasAlAbrir = filasActuales
        resumeAlAbrir = contadorResume
    }

    fun focoPrimeraTarjetaDe(
        fila: String,
        primeraFila: String?,
        focoInicial: FocusRequester,
    ): FocusRequester = if (fila == primeraFila) focoInicial else estadoDe(fila).focoPrimeraTarjeta

    /**
     * Al cambiar la columna: si algo se movió por encima de la fila enfocada, esta se queda donde
     * estaba en la pantalla. También olvida el estado de las filas que ya no existen.
     */
    fun alCambiarColumna(claves: List<String>) {
        val anteriores = clavesColumna
        if (anteriores == claves) return
        clavesColumna = claves
        estadosFila.keys.retainAll(claves.toSet())
        ultimoIdPorFila.keys.retainAll(claves.toSet())
        val fila = filaConFoco ?: return
        if (!cambiaLoDeArriba(anteriores, claves, fila)) return
        val info = listStateColumna.layoutInfo
        val visible = info.visibleItemsInfo.firstOrNull { it.key == fila } ?: return
        val posicion = posicionTrasCambio(
            claves = claves,
            actual = PosicionFila(visible.index, 0),
            enfocada = TarjetaEnFila(
                clave = fila,
                margen = visible.offset,
                margenMaximo = info.viewportEndOffset - info.afterContentPadding - visible.size,
            ),
        )
        listStateColumna.requestScrollToItem(posicion.indice, posicion.desplazamiento)
    }

    suspend fun enfocar(
        destino: DestinoFocoInicio,
        filasActuales: FilasInicio,
        focoInicial: FocusRequester,
    ) {
        when (destino) {
            DestinoFocoInicio.EstadoVacio,
            DestinoFocoInicio.IndicadorCarga,
            -> aplicarPeticionFoco(PeticionFoco.TRAS_UN_FOTOGRAMA, focoInicial)

            is DestinoFocoInicio.Tarjeta -> enfocarTarjeta(destino, filasActuales)
        }
    }

    private suspend fun enfocarTarjeta(destino: DestinoFocoInicio.Tarjeta, filasActuales: FilasInicio) {
        val indice = filasActuales.idsDe(destino.fila).indexOf(destino.id)
        if (indice < 0) return
        val estadoFila = estadoDe(destino.fila)
        ultimoIdPorFila[destino.fila] = destino.id
        listStateColumna.mostrarEntero(destino.fila, clavesColumna.indexOf(destino.fila))
        estadoFila.listState.mostrarEntero(destino.id, indice)
        repeat(INTENTOS_FOCO) { intento ->
            withFrameNanos { }
            val foco = estadoFila.focosTarjetas[destino.id]
            if (foco == null) {
                // Parecía a la vista, pero la lista se movió al cambiar: se trae a la fuerza.
                if (intento == 1) {
                    listStateColumna.requestScrollToItem(clavesColumna.indexOf(destino.fila).coerceAtLeast(0))
                    estadoFila.listState.requestScrollToItem(indice)
                }
                return@repeat
            }
            foco.pedir()
            // Al entrar en una fila manda su última tarjeta; ya dentro, la segunda petición sí llega.
            if (tarjetaConFoco != destino) foco.pedir()
            if (tarjetaConFoco == destino) return
        }
    }
}

private fun FocusRequester.pedir(): Boolean = runCatching { requestFocus() }.getOrDefault(false)

/** Solo se desplaza si el elemento no se ve entero: lo que ya está a la vista no salta. */
private fun LazyListState.mostrarEntero(clave: String, indice: Int) {
    if (indice < 0) return
    val info = layoutInfo
    val visible = info.visibleItemsInfo.firstOrNull { it.key == clave }
    val finVisible = info.viewportEndOffset - info.afterContentPadding
    val seVeEntero = visible != null && visible.offset >= 0 && visible.offset + visible.size <= finVisible
    if (!seVeEntero) requestScrollToItem(indice)
}

/** Avisa de cuándo tiene el foco una tarjeta; va en el `Modifier` que recibe la tarjeta. */
internal fun Modifier.vigilarFoco(estadoFoco: EstadoFocoInicio, fila: String, id: String): Modifier =
    onFocusChanged { estadoFoco.alCambiarFocoTarjeta(fila, id, it.hasFocus) }

/** Foco de una fila que es un solo elemento (el carrusel, «Reintentar»): su id es el de la fila. */
@Composable
internal fun Modifier.focoFilaUnica(
    estadoFoco: EstadoFocoInicio,
    fila: String,
    foco: FocusRequester,
): Modifier {
    val restaurador = LocalRestauradorFoco.current
    val focos = estadoFoco.estadoDe(fila).focosTarjetas
    DisposableEffect(focos, fila, foco) {
        focos[fila] = foco
        onDispose { if (focos[fila] === foco) focos.remove(fila) }
    }
    RegistrarFilaFoco(
        fila = fila,
        orden = estadoFoco.ordenDe(fila),
        claves = remember(fila) { listOf(fila) },
        foco = { foco },
    )
    return this
        .onFocusChanged { estado ->
            if (estado.hasFocus) restaurador?.recordar(fila, fila, 0)
        }
        .vigilarFoco(estadoFoco, fila, fila)
        .focusRequester(foco)
}

@Composable
internal fun rememberEstadoFocoInicio(
    filasIniciales: FilasInicio,
    cargandoInicial: Boolean,
): EstadoFocoInicio {
    val listStateColumna = rememberLazyListState()
    return remember(listStateColumna) {
        EstadoFocoInicio(
            listStateColumna = listStateColumna,
            filasIniciales = filasIniciales,
            cargandoInicial = cargandoInicial,
        )
    }
}

@Composable
internal fun EfectosFocoInicio(
    estadoFoco: EstadoFocoInicio,
    filasActuales: FilasInicio,
    cargando: Boolean,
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
    val soloCargando = filasActuales.estaVacio && cargando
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
        cargando,
        dialogoAbierto,
        enPrimerPlano,
        ventanaEnfocada,
    ) {
        val destino = destinoFocoPendiente ?: return@LaunchedEffect
        if (dialogoAbierto || !enPrimerPlano || !ventanaEnfocada) return@LaunchedEffect
        if (idVodEsperandoEliminar != null && idVodEsperandoEliminar in filasActuales.idsDe(FILA_CONTINUAR_VIENDO)) {
            return@LaunchedEffect
        }
        val destinoEfectivo = when (destino) {
            is DestinoFocoInicio.Tarjeta -> if (destino.id in filasActuales.idsDe(destino.fila)) {
                destino
            } else {
                calcularFocoInicial(filas = filasActuales, cargando = cargando)
            }

            DestinoFocoInicio.EstadoVacio,
            DestinoFocoInicio.IndicadorCarga,
            -> calcularFocoInicial(filas = filasActuales, cargando = cargando)
        }
        estadoFoco.enfocar(destinoEfectivo, filasActuales, focoInicial)
        estadoFoco.filasAnteriores = filasActuales
        val ahoraSoloCargando = filasActuales.estaVacio && cargando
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
        cargando,
    ) {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    LaunchedEffect(contadorResume, enPrimerPlano, ventanaEnfocada, filasActuales, cargando) {
        val abierta = estadoFoco.tarjetaAbierta ?: return@LaunchedEffect
        if (contadorResume <= estadoFoco.resumeAlAbrir) return@LaunchedEffect
        if (!enPrimerPlano || !ventanaEnfocada || focoEnMenuAlReanudar || dialogoAbierto) return@LaunchedEffect
        val destino = calcularFocoAlVolver(
            filasAnteriores = estadoFoco.filasAlAbrir ?: estadoFoco.filasAnteriores,
            filasActuales = filasActuales,
            tarjetaAbierta = abierta,
            ultimaTarjetaEnfocada = estadoFoco.ultimaTarjeta,
            ultimoIdPorFila = estadoFoco.ultimoIdPorFila,
            cargando = cargando,
        )
        estadoFoco.enfocar(destino, filasActuales, focoInicial)
        estadoFoco.tarjetaAbierta = null
        estadoFoco.filasAlAbrir = null
        estadoFoco.filasAnteriores = filasActuales
    }

    val focoEnMenuAlCambiarFilas = remember(
        filasActuales,
        cargando,
        enPrimerPlano,
        ventanaEnfocada,
        dialogoAbierto,
        destinoFocoPendiente,
    ) {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    LaunchedEffect(
        filasActuales,
        cargando,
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
        if (filasActuales.estaVacio && cargando) {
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
                cargando = cargando,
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
            val enMostrarTodo = focoEnMostrarTodo(
                filaConFoco = estadoFoco.filaConFoco,
                tarjetaConFoco = estadoFoco.tarjetaConFoco,
                filasActuales = filasActuales,
            )
            if (!focoEnMenuAlCambiarFilas && !enMostrarTodo) {
                val destino = calcularFocoTrasCambioDatos(
                    filasAnteriores = anteriores,
                    filasActuales = filasActuales,
                    tarjetaEnfocada = estadoFoco.ultimaTarjeta,
                    ultimoIdPorFila = estadoFoco.ultimoIdPorFila,
                    cargando = cargando,
                )
                if (destino != null) {
                    estadoFoco.enfocar(destino, filasActuales, focoInicial)
                }
            }
        }
    }

    LaunchedEffect(
        filasActuales,
        cargando,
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
                        cargando = cargando,
                    )
                    estadoFoco.enfocar(destino, filasActuales, focoInicial)
                }
            }
    }
}
