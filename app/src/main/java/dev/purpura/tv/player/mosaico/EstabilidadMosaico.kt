package dev.purpura.tv.player.mosaico

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Cuenta cinco minutos seguidos con los mismos directos y, si aguantan, recuerda que el aparato
 * puede con esa cantidad. Solo empieza con [MIN_DIRECTOS_MOSAICO] reproduciendo de verdad.
 */
class EstabilidadMosaico(
    private val scope: CoroutineScope,
    private val gestor: () -> GestorMosaico,
    private val preferencias: PreferenciasMosaico,
    private val onEvento: (String) -> Unit = {},
) {
    private var trabajo: Job? = null
    private var cantidadObjetivo: Int = 0

    /** Empieza la cuenta si toca; si ya cuenta con la misma cantidad de directos, no la toca. */
    fun evaluar() {
        val activos = contarActivos()
        val reproduciendo = gestor().estado.value.todosLosRecuadros
            .count { it.estado == EstadoRecuadro.Reproduciendo }
        if (reproduciendo < MIN_DIRECTOS_MOSAICO) {
            if (activos < MIN_DIRECTOS_MOSAICO) {
                cancelar()
            }
            return
        }
        if (trabajo?.isActive == true && cantidadObjetivo == activos) {
            return
        }
        iniciar(activos)
    }

    fun reiniciar() {
        cancelar()
        evaluar()
    }

    fun cancelar() {
        trabajo?.cancel()
        trabajo = null
        cantidadObjetivo = 0
    }

    private fun iniciar(cantidad: Int) {
        cancelar()
        cantidadObjetivo = cantidad
        trabajo = scope.launch {
            delay(DURACION_ESTABILIDAD_MOSAICO_MS)
            val activosFinales = contarActivos()
            if (activosFinales >= MIN_DIRECTOS_MOSAICO) {
                val nuevoMax = preferencias.registrarEstabilidadConDirectos(activosFinales)
                onEvento(
                    "Estabilidad confirmada tras 5 min con $activosFinales directos; maxEstable=$nuevoMax",
                )
            }
        }
    }

    private fun contarActivos(): Int = gestor().estado.value.todosLosRecuadros.count {
        it.estado == EstadoRecuadro.Reproduciendo || it.estado == EstadoRecuadro.Buffering
    }
}
