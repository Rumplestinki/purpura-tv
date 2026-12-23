package dev.purpura.tv.player

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * La capa de controles: mostrarla, ocultarla sola, sus listas y Atrás. Las reglas están en
 * [EstadoCapaReproductor]; aquí van los temporizadores y lo que lee la pantalla.
 *
 * @param puedeMostrarse solo hay capa con el video en marcha.
 * @param controlaTiempo si lo que se ve tiene barra de progreso (VOD y clip).
 * @param refrescarProgreso relee la posición del player para la barra.
 * @param alCambiar avisa cada vez que la capa o sus listas pudieron cambiar.
 */
internal class ControlCapaReproductor(
    private val alcance: CoroutineScope,
    private val puedeMostrarse: () -> Boolean,
    private val controlaTiempo: () -> Boolean,
    private val refrescarProgreso: () -> Unit,
    private val alCambiar: () -> Unit,
    ahoraMs: () -> Long = SystemClock::elapsedRealtime,
) {
    private val estadoCapa = EstadoCapaReproductor(ahoraMs = ahoraMs)

    var capaVisible by mutableStateOf(false)
        private set
    var listaCalidadAbierta by mutableStateOf(false)
        private set
    var listaChatAbierta by mutableStateOf(false)
        private set
    var silenciado by mutableStateOf(false)
        private set

    val hayListaAbierta: Boolean
        get() = listaCalidadAbierta || listaChatAbierta

    val volumen: Float
        get() = estadoCapa.volumenReproductor()

    private var trabajoAutoOcultado: Job? = null
    private var trabajoProgreso: Job? = null

    fun mostrar() {
        if (!puedeMostrarse()) return
        refrescarProgreso()
        if (estadoCapa.pulsarOk()) {
            sincronizar()
        }
    }

    /** Tras pausar o reanudar: enseña la capa o, si ya se ve, le da más tiempo. */
    fun mostrarORegistrarActividad() {
        if (!estadoCapa.capaVisible) {
            estadoCapa.pulsarOk()
            sincronizar()
        } else {
            registrarActividad()
        }
    }

    fun abrirListaCalidad() {
        estadoCapa.abrirListaCalidad()
        sincronizar()
    }

    fun abrirListaChat() {
        estadoCapa.abrirListaChat()
        sincronizar()
    }

    fun alElegirCalidad() {
        estadoCapa.alElegirCalidad()
        sincronizar()
    }

    fun alternarSilencio(aplicarVolumen: (Float) -> Unit) {
        silenciado = estadoCapa.alternarSilencio()
        aplicarVolumen(volumen)
        programarAutoOcultado()
    }

    fun registrarActividad() {
        if (!estadoCapa.capaVisible) return
        estadoCapa.registrarInteraccion()
        programarAutoOcultado()
    }

    fun ocultar() {
        estadoCapa.ocultar()
        sincronizar()
    }

    /** @return si Atrás cerró una lista o la capa; si no, le toca a la pantalla. */
    fun atras(): Boolean {
        val consumido = estadoCapa.atras()
        if (consumido) {
            sincronizar()
        }
        return consumido
    }

    fun cancelarSeguimientoProgreso() {
        trabajoProgreso?.cancel()
        trabajoProgreso = null
    }

    fun cancelarTemporizadores() {
        trabajoAutoOcultado?.cancel()
        trabajoAutoOcultado = null
        cancelarSeguimientoProgreso()
    }

    /** Para onStop: cierra todo sin llamar a [alCambiar] ni programar nada. */
    fun cerrarSinAvisar() {
        estadoCapa.ocultar()
        capaVisible = false
        listaCalidadAbierta = false
        listaChatAbierta = false
    }

    private fun sincronizar() {
        capaVisible = estadoCapa.capaVisible
        listaCalidadAbierta = estadoCapa.listaCalidadAbierta
        listaChatAbierta = estadoCapa.listaChatAbierta
        alCambiar()
        programarAutoOcultado()
        actualizarSeguimientoProgreso()
    }

    private fun actualizarSeguimientoProgreso() {
        cancelarSeguimientoProgreso()
        if (!estadoCapa.capaVisible || !controlaTiempo()) return
        trabajoProgreso = alcance.launch {
            while (estadoCapa.capaVisible && controlaTiempo()) {
                refrescarProgreso()
                delay(INTERVALO_PROGRESO_MS)
            }
        }
    }

    private fun programarAutoOcultado() {
        trabajoAutoOcultado?.cancel()
        trabajoAutoOcultado = null
        if (!estadoCapa.capaVisible || estadoCapa.hayListaAbierta) return
        trabajoAutoOcultado = alcance.launch {
            while (estadoCapa.capaVisible && !estadoCapa.hayListaAbierta) {
                val esperaMs = estadoCapa.tiempoRestanteOcultadoMs()
                if (esperaMs <= 0L) {
                    if (estadoCapa.evaluarTemporizador()) {
                        sincronizar()
                    }
                    break
                }
                delay(esperaMs)
            }
        }
    }

    companion object {
        const val INTERVALO_PROGRESO_MS = 500L
    }
}
