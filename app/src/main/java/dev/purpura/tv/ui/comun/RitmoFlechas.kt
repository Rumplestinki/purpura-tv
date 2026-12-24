package dev.purpura.tv.ui.comun

import android.view.KeyEvent

/** Tiempo mínimo entre dos flechas que dejamos pasar mientras se mantiene pulsada una. */
const val INTERVALO_MIN_FLECHA_REPETIDA_MS = 120L

/**
 * Frena las repeticiones de una flecha mantenida (Android repite cada ~50 ms, más rápido de lo que
 * la rejilla pinta la fila siguiente y el foco cae en la última columna). Una instancia por pantalla.
 *
 * Solo toca las cuatro flechas del D-pad, en DOWN y con `repeatCount > 0`; todo lo demás pasa.
 * Usa la hora del evento (`eventTime`), no el reloj del sistema, y no crea objetos por tecla.
 */
class RitmoFlechas {
    // Así la primera repetición, si llegara sin pulsación previa, también pasa (y no hay desbordes).
    private var ultimaFlechaMs = -INTERVALO_MIN_FLECHA_REPETIDA_MS

    /** `true` si el evento debe consumirse (no llegar a la pantalla). */
    fun debeConsumir(event: KeyEvent): Boolean =
        debeConsumir(event.keyCode, event.action == KeyEvent.ACTION_DOWN, event.repeatCount, event.eventTime)

    fun debeConsumir(keyCode: Int, esDown: Boolean, repeatCount: Int, eventTimeMs: Long): Boolean {
        if (!esDown || !esFlecha(keyCode)) return false
        if (repeatCount > 0 && eventTimeMs - ultimaFlechaMs < INTERVALO_MIN_FLECHA_REPETIDA_MS) {
            return true
        }
        ultimaFlechaMs = eventTimeMs
        return false
    }

    private fun esFlecha(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_UP ||
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
}
