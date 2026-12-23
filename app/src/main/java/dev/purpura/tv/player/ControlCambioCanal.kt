package dev.purpura.tv.player

import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class TeclaCambioCanal {
    CANAL_ARRIBA,
    CANAL_ABAJO,
    DPAD_ARRIBA,
    DPAD_ABAJO,
    OTRA,
}

enum class DireccionCanal {
    SIGUIENTE,
    ANTERIOR,
}

sealed interface DecisionTeclaCanal {
    data object Ignorar : DecisionTeclaCanal
    data object ConsumirSinAccion : DecisionTeclaCanal
    data class Cambiar(val direccion: DireccionCanal) : DecisionTeclaCanal
}

sealed interface EstadoAvisoCanal {
    data class Canal(val directo: Directo) : EstadoAvisoCanal
    data object SinMasCanales : EstadoAvisoCanal
}

fun decidirTeclaCanal(
    tecla: TeclaCambioCanal,
    esAccionDown: Boolean,
    esAccionUp: Boolean,
    repeatCount: Int,
    origen: OrigenStream,
    estadoReproductor: EstadoReproductor,
    capaVisible: Boolean,
    listaCalidadAbierta: Boolean,
): DecisionTeclaCanal {
    if (origen !is OrigenStream.Directo) return DecisionTeclaCanal.Ignorar
    val direccion = when (tecla) {
        TeclaCambioCanal.CANAL_ARRIBA -> DireccionCanal.SIGUIENTE
        TeclaCambioCanal.CANAL_ABAJO -> DireccionCanal.ANTERIOR
        TeclaCambioCanal.DPAD_ARRIBA -> {
            if (!permiteDpadVertical(estadoReproductor, capaVisible, listaCalidadAbierta)) {
                return DecisionTeclaCanal.Ignorar
            }
            DireccionCanal.SIGUIENTE
        }

        TeclaCambioCanal.DPAD_ABAJO -> {
            if (!permiteDpadVertical(estadoReproductor, capaVisible, listaCalidadAbierta)) {
                return DecisionTeclaCanal.Ignorar
            }
            DireccionCanal.ANTERIOR
        }

        TeclaCambioCanal.OTRA -> return DecisionTeclaCanal.Ignorar
    }

    return when {
        esAccionDown && repeatCount == 0 -> DecisionTeclaCanal.Cambiar(direccion)
        esAccionDown || esAccionUp -> DecisionTeclaCanal.ConsumirSinAccion
        else -> DecisionTeclaCanal.Ignorar
    }
}

private fun permiteDpadVertical(
    estadoReproductor: EstadoReproductor,
    capaVisible: Boolean,
    listaCalidadAbierta: Boolean,
): Boolean = when (estadoReproductor) {
    // «No está en vivo» no tiene botones: las flechas son la forma de seguir a otro canal.
    EstadoReproductor.Cargando,
    EstadoReproductor.Desconectado,
    -> true

    is EstadoReproductor.Reproduciendo -> !capaVisible && !listaCalidadAbierta
    is EstadoReproductor.Error -> false
}

fun calcularCanalDestino(
    lista: List<Directo>,
    loginActual: String,
    direccion: DireccionCanal,
): Directo? {
    if (lista.isEmpty()) return null
    val loginLimpio = loginActual.trim()
    val indiceActual = lista.indexOfFirst { it.login.equals(loginLimpio, ignoreCase = true) }
    if (indiceActual == -1) {
        return when (direccion) {
            DireccionCanal.SIGUIENTE -> lista.first()
            DireccionCanal.ANTERIOR -> lista.last()
        }
    }
    if (lista.size == 1) return null
    val indiceDestino = when (direccion) {
        DireccionCanal.SIGUIENTE -> (indiceActual + 1) % lista.size
        DireccionCanal.ANTERIOR -> (indiceActual - 1 + lista.size) % lista.size
    }
    return lista[indiceDestino]
}

class ControlCambioCanal(
    private val scope: CoroutineScope,
    private val cargarLista: suspend () -> EstadoSiguiendo,
    private val onCambiarCanal: (Directo) -> Unit,
    private val ahoraMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val esperar: suspend (Long) -> Unit = { delay(it) },
    private val esperaDebounceMs: Long = ESPERA_DEBOUNCE_MS,
    private val duracionAvisoMs: Long = DURACION_AVISO_MS,
    private val caducidadListaMs: Long = CADUCIDAD_LISTA_MS,
) {
    private var canalActualLogin: String = ""
    private var canalPendiente: Directo? = null
    private var listaEnVivo: List<Directo>? = null
    private var ultimaCargaMs: Long? = null
    private var trabajoCarga: Job? = null
    private var trabajoDebounce: Job? = null
    private var trabajoAviso: Job? = null
    private val pasosPendientesCarga = ArrayDeque<DireccionCanal>()
    private var ultimaPulsacionMientrasCargabaMs: Long? = null

    private val _aviso = MutableStateFlow<EstadoAvisoCanal?>(null)
    val aviso: StateFlow<EstadoAvisoCanal?> = _aviso.asStateFlow()

    fun iniciarParaDirecto(login: String) {
        canalActualLogin = login.trim()
        if (listaEnVivo == null) {
            lanzarCarga(esRenovacion = false)
        }
    }

    fun limpiarOrigen() {
        cancelar()
        canalActualLogin = ""
    }

    fun solicitarCambio(direccion: DireccionCanal) {
        val listaActual = listaEnVivo
        if (listaActual != null) {
            val cargaMs = ultimaCargaMs
            if (cargaMs != null && ahoraMs() - cargaMs >= caducidadListaMs) {
                lanzarCarga(esRenovacion = true)
            }
            val referencia = canalPendiente?.login ?: canalActualLogin
            val destino = calcularCanalDestino(listaActual, referencia, direccion)
            if (destino == null) {
                trabajoDebounce?.cancel()
                trabajoDebounce = null
                canalPendiente = null
                mostrarAviso(EstadoAvisoCanal.SinMasCanales)
                return
            }
            canalPendiente = destino
            mostrarAviso(EstadoAvisoCanal.Canal(destino))
            programarDebounce(esperaDebounceMs)
            return
        }

        pasosPendientesCarga.addLast(direccion)
        ultimaPulsacionMientrasCargabaMs = ahoraMs()
        if (trabajoCarga?.isActive != true) {
            lanzarCarga(esRenovacion = false)
        }
    }

    fun cancelar() {
        trabajoCarga?.cancel()
        trabajoCarga = null
        trabajoDebounce?.cancel()
        trabajoDebounce = null
        trabajoAviso?.cancel()
        trabajoAviso = null
        pasosPendientesCarga.clear()
        ultimaPulsacionMientrasCargabaMs = null
        canalPendiente = null
        _aviso.value = null
    }

    private fun lanzarCarga(esRenovacion: Boolean) {
        if (trabajoCarga?.isActive == true) return
        trabajoCarga = scope.launch {
            val resultado = try {
                cargarLista()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                EstadoSiguiendo.Error("")
            }
            when (resultado) {
                is EstadoSiguiendo.Listo -> {
                    listaEnVivo = resultado.enVivo
                    ultimaCargaMs = ahoraMs()
                    if (!esRenovacion && pasosPendientesCarga.isNotEmpty()) {
                        aplicarPasosPendientesAlCargar()
                    }
                }

                EstadoSiguiendo.SinSesion,
                EstadoSiguiendo.SesionCaducada,
                is EstadoSiguiendo.Error,
                EstadoSiguiendo.Cargando,
                -> {
                    if (!esRenovacion && pasosPendientesCarga.isNotEmpty()) {
                        pasosPendientesCarga.clear()
                        ultimaPulsacionMientrasCargabaMs = null
                        mostrarAviso(EstadoAvisoCanal.SinMasCanales)
                    }
                }
            }
        }
    }

    private fun aplicarPasosPendientesAlCargar() {
        val lista = listaEnVivo ?: return
        val pasos = pasosPendientesCarga.toList()
        pasosPendientesCarga.clear()
        val momentoUltimaPulsacion = ultimaPulsacionMientrasCargabaMs
        ultimaPulsacionMientrasCargabaMs = null

        var referencia = canalPendiente?.login ?: canalActualLogin
        var destinoFinal: Directo? = null
        for (paso in pasos) {
            val siguiente = calcularCanalDestino(lista, referencia, paso)
            if (siguiente == null) {
                destinoFinal = null
                break
            }
            destinoFinal = siguiente
            referencia = siguiente.login
        }

        if (destinoFinal == null) {
            mostrarAviso(EstadoAvisoCanal.SinMasCanales)
            return
        }

        canalPendiente = destinoFinal
        mostrarAviso(EstadoAvisoCanal.Canal(destinoFinal))
        val esperaRestante = if (momentoUltimaPulsacion != null) {
            (esperaDebounceMs - (ahoraMs() - momentoUltimaPulsacion)).coerceAtLeast(0L)
        } else {
            esperaDebounceMs
        }
        if (esperaRestante == 0L) {
            confirmarCambioPendiente()
        } else {
            programarDebounce(esperaRestante)
        }
    }

    private fun programarDebounce(esperaMs: Long) {
        trabajoDebounce?.cancel()
        trabajoDebounce = scope.launch {
            esperar(esperaMs)
            confirmarCambioPendiente()
        }
    }

    private fun confirmarCambioPendiente() {
        trabajoDebounce = null
        val destino = canalPendiente ?: return
        canalPendiente = null
        if (destino.login.equals(canalActualLogin, ignoreCase = true)) {
            return
        }
        canalActualLogin = destino.login
        onCambiarCanal(destino)
    }

    private fun mostrarAviso(estado: EstadoAvisoCanal) {
        trabajoAviso?.cancel()
        _aviso.value = estado
        trabajoAviso = scope.launch {
            esperar(duracionAvisoMs)
            _aviso.value = null
            trabajoAviso = null
        }
    }

    companion object {
        const val ESPERA_DEBOUNCE_MS = 400L
        const val DURACION_AVISO_MS = 3_000L
        const val CADUCIDAD_LISTA_MS = 5 * 60 * 1_000L
    }
}
