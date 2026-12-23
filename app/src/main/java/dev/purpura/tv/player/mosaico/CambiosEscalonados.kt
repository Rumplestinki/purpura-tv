package dev.purpura.tv.player.mosaico

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lo que un directo necesita en el búfer para volver a pintar tras cambiar de calidad. */
internal const val SEPARACION_CAMBIOS_CALIDAD_MS = 1_500L

/**
 * Hace cambios de uno en uno, con una pausa entre ellos: cambiar de calidad vacía el búfer y
 * reinicia el decodificador, y varios a la vez dan un tirón en los aparatos justos.
 *
 * [siguientePendiente] se consulta en cada turno, así que siempre manda lo último que se pidió.
 */
internal class CambiosEscalonados(
    private val scope: CoroutineScope,
    private val siguientePendiente: () -> String?,
    private val aplicar: (login: String) -> Unit,
    private val separacionMs: Long = SEPARACION_CAMBIOS_CALIDAD_MS,
) {
    private var trabajo: Job? = null

    /** El primero cambia al momento, salvo que aún no haya pasado la pausa del anterior. */
    fun iniciar() {
        if (trabajo?.isActive == true) return
        trabajo = scope.launch {
            while (true) {
                val login = siguientePendiente() ?: break
                aplicar(login)
                delay(separacionMs)
            }
        }
    }

    fun cancelar() {
        trabajo?.cancel()
        trabajo = null
    }
}
