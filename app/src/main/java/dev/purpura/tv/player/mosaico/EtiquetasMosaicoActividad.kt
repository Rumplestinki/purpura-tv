package dev.purpura.tv.player.mosaico

import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pega [ControladorEtiquetasMosaico] con las teclas de la actividad y con el
 * temporizador de 5 s. `visibles` es un estado de Compose que la pantalla lee de
 * forma diferida, así que mostrar u ocultar las etiquetas no recompone los videos.
 */
class EtiquetasMosaicoActividad(
    private val scope: CoroutineScope,
    private val duracionMs: Long = DURACION_ETIQUETAS_MOSAICO_MS,
) {
    private val controlador = ControladorEtiquetasMosaico()
    private var trabajo: Job? = null

    var visibles: Boolean by mutableStateOf(true)
        private set

    /** Muestra las etiquetas y rearma el temporizador (entrada y reanudación). */
    fun mostrarYReiniciar(menuAbierto: Boolean = false) {
        controlador.reanudar(menuAbierto)
        visibles = true
        programarOcultado()
    }

    fun alCambiarMenu(abierto: Boolean) {
        val debeReiniciar = controlador.actualizarMenuAbierto(abierto)
        visibles = controlador.visibles
        if (abierto) {
            trabajo?.cancel()
            trabajo = null
        } else if (debeReiniciar) {
            programarOcultado()
        }
    }

    /** Devuelve `true` si la tecla se consume (solo despierta las etiquetas). */
    fun procesarTecla(evento: KeyEvent): Boolean {
        val accion = when (evento.action) {
            KeyEvent.ACTION_DOWN -> TipoAccionTeclaMosaico.DOWN
            KeyEvent.ACTION_UP -> TipoAccionTeclaMosaico.UP
            else -> TipoAccionTeclaMosaico.OTRA
        }
        val resultado = controlador.procesarTecla(
            codigoTecla = evento.keyCode.toLong(),
            categoria = categoriaDeTecla(evento.keyCode),
            accion = accion,
            repeatCount = evento.repeatCount,
        )
        visibles = controlador.visibles
        if (resultado.mostrarYReiniciarTemporizador) {
            programarOcultado()
        }
        return resultado.consumido
    }

    fun cancelar() {
        trabajo?.cancel()
        trabajo = null
    }

    private fun programarOcultado() {
        trabajo?.cancel()
        if (controlador.menuAbierto) {
            trabajo = null
            return
        }
        trabajo = scope.launch {
            delay(duracionMs)
            if (controlador.ocultarPorInactividad()) {
                visibles = false
            }
        }
    }

    private fun categoriaDeTecla(codigo: Int): CategoriaTeclaMosaico = when (codigo) {
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
        -> CategoriaTeclaMosaico.DIRECCION

        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        -> CategoriaTeclaMosaico.CONFIRMACION

        KeyEvent.KEYCODE_BACK -> CategoriaTeclaMosaico.ATRAS
        else -> CategoriaTeclaMosaico.OTRA
    }
}
