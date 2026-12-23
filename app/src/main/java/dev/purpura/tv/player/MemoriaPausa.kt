package dev.purpura.tv.player

import androidx.media3.common.Player
import dev.purpura.tv.player.stream.OrigenStream

/** Clave del estado guardado de la actividad, por si el sistema cierra la app en segundo plano. */
internal const val CLAVE_EN_PAUSA = "en_pausa"

/**
 * Recuerda si lo que se veía estaba en pausa: al salir se suelta el player, y el nuevo tiene que
 * volver igual. Un directo siempre vuelve reproduciendo.
 */
internal class MemoriaPausa(private val origenActual: () -> OrigenStream) {
    private var enPausa = false

    val volverEnPausa: Boolean
        get() = enPausa && origenActual().permiteControlTiempo

    /**
     * @param motivo el `PLAY_WHEN_READY_CHANGE_REASON_*` de Media3.
     * @param aLaVista false desde que se sale: si entonces otra app se queda el sonido, el player se
     * pausa, pero nadie lo pidió.
     */
    fun alCambiar(quiereReproducir: Boolean, motivo: Int, aLaVista: Boolean) {
        val perdioElSonidoAlSalir = !quiereReproducir && !aLaVista &&
            motivo == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
        if (perdioElSonidoAlSalir) return
        enPausa = !quiereReproducir
    }

    fun restaurar(enPausa: Boolean) {
        this.enPausa = enPausa
    }

    /** Al abrir otro video o reintentar: lo que se pide es verlo. */
    fun olvidar() {
        enPausa = false
    }
}
