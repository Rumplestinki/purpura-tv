package dev.purpura.tv.ui.avisos

import android.os.SystemClock
import android.view.KeyEvent
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import dev.purpura.tv.datos.avisos.AvisoDirecto
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.comun.TipoEventoTecla
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AnfitrionAvisos(
    private val avisos: Flow<AvisoDirecto>,
    private val puedeMostrar: (AvisoDirecto) -> Boolean,
    private val onAbrir: (Directo) -> Unit,
    private val alcance: CoroutineScope,
    private val ahoraMs: () -> Long = { SystemClock.uptimeMillis() },
    private val duracionVisibleMs: Long = DURACION_VISIBLE_MS,
    private val umbralPulsacionLargaMs: Long = ControlOkAviso.UMBRAL_PULSACION_LARGA_MS,
) : DefaultLifecycleObserver {

    private val controlOk = ControlOkAviso(umbralLargaMs = umbralPulsacionLargaMs)
    private val _avisoVisible = MutableStateFlow<AvisoDirecto?>(null)
    val avisoVisible: StateFlow<AvisoDirecto?> = _avisoVisible.asStateFlow()

    val hayPulsacionRetenida: Boolean
        get() = controlOk.hayPulsacionRetenida

    private var trabajoAvisos: Job? = null
    private var trabajoOcultar: Job? = null
    private var trabajoPulsacionLarga: Job? = null
    private var reenviarDownRetenido: (() -> Unit)? = null

    override fun onStart(owner: LifecycleOwner) {
        alIniciar()
    }

    override fun onStop(owner: LifecycleOwner) {
        alDetener()
    }

    fun alIniciar() {
        if (trabajoAvisos?.isActive == true) return
        trabajoAvisos = alcance.launch {
            avisos.collect { aviso ->
                if (!puedeMostrar(aviso)) return@collect
                mostrarAviso(aviso)
            }
        }
    }

    fun alDetener() {
        trabajoAvisos?.cancel()
        trabajoAvisos = null
        ocultar()
    }

    fun ocultar() {
        trabajoOcultar?.cancel()
        trabajoOcultar = null
        cancelarTemporizadorPulsacionLarga()
        _avisoVisible.value = null
        controlOk.cancelar()
        reenviarDownRetenido = null
    }

    fun despacharTecla(
        evento: KeyEvent,
        reenviar: (KeyEvent) -> Boolean,
    ): Boolean {
        val esTeclaOk = esCodigoTeclaOk(evento.keyCode)
        val tipo = when (evento.action) {
            KeyEvent.ACTION_DOWN -> TipoEventoTecla.DOWN
            KeyEvent.ACTION_UP -> TipoEventoTecla.UP
            else -> TipoEventoTecla.OTRO
        }
        return procesarEventoTecla(
            evento = evento,
            esTeclaOk = esTeclaOk,
            tipo = tipo,
            repeatCount = evento.repeatCount,
            copiarParaRetener = { KeyEvent(it) },
            reenviar = reenviar,
        )
    }

    internal fun <E> procesarEventoTecla(
        evento: E,
        esTeclaOk: Boolean,
        tipo: TipoEventoTecla,
        repeatCount: Int = 0,
        copiarParaRetener: (E) -> E = { it },
        reenviar: (E) -> Boolean,
    ): Boolean {
        val accion = controlOk.procesarEvento(
            esTeclaOk = esTeclaOk,
            tipo = tipo,
            repeatCount = repeatCount,
            tarjetaVisible = _avisoVisible.value != null,
            ahoraMs = ahoraMs(),
        )

        return when (accion) {
            AccionOkAviso.PASAR -> reenviar(evento)

            AccionOkAviso.CONSUMIR -> {
                if (tipo == TipoEventoTecla.DOWN && repeatCount == 0) {
                    val copiaDown = copiarParaRetener(evento)
                    reenviarDownRetenido = { reenviar(copiaDown) }
                    programarTemporizadorPulsacionLarga()
                } else if (tipo == TipoEventoTecla.UP) {
                    cancelarTemporizadorPulsacionLarga()
                    reenviarDownRetenido = null
                }
                true
            }

            AccionOkAviso.ENTREGAR_CORTA -> {
                cancelarTemporizadorPulsacionLarga()
                val reenviarDown = reenviarDownRetenido
                reenviarDownRetenido = null
                reenviarDown?.invoke()
                reenviar(evento)
            }

            AccionOkAviso.ABRIR -> {
                abrirAvisoActual()
                true
            }
        }
    }

    private fun mostrarAviso(aviso: AvisoDirecto) {
        _avisoVisible.value = aviso
        trabajoOcultar?.cancel()
        trabajoOcultar = alcance.launch {
            delay(duracionVisibleMs)
            ocultarTarjetaPorTiempo()
        }
    }

    private fun ocultarTarjetaPorTiempo() {
        trabajoOcultar = null
        _avisoVisible.value = null
        controlOk.alDesaparecerTarjeta()
        cancelarTemporizadorPulsacionLarga()
    }

    private fun programarTemporizadorPulsacionLarga() {
        cancelarTemporizadorPulsacionLarga()
        trabajoPulsacionLarga = alcance.launch {
            delay(umbralPulsacionLargaMs)
            val accion = controlOk.alComprobarTiempo(
                tarjetaVisible = _avisoVisible.value != null,
                ahoraMs = ahoraMs(),
            )
            if (accion == AccionOkAviso.ABRIR) {
                abrirAvisoActual()
            }
        }
    }

    private fun cancelarTemporizadorPulsacionLarga() {
        trabajoPulsacionLarga?.cancel()
        trabajoPulsacionLarga = null
    }

    private fun abrirAvisoActual() {
        cancelarTemporizadorPulsacionLarga()
        trabajoOcultar?.cancel()
        trabajoOcultar = null
        reenviarDownRetenido = null
        val aviso = _avisoVisible.value ?: return
        _avisoVisible.value = null
        onAbrir(aviso.directo)
    }

    companion object {
        const val DURACION_VISIBLE_MS: Long = 10_000L

        internal fun esCodigoTeclaOk(keyCode: Int): Boolean =
            keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
    }
}
