package dev.purpura.tv.player.latencia

import dev.purpura.tv.player.stream.OrigenStream

/**
 * Recuerda que un directo volvió al retraso normal hasta que se cambia de canal, aunque entre medias
 * se renueve la URL, se reintente o se salga un momento de la app.
 */
internal class CanalConRetrasoNormal {

    private var actual: OrigenStream? = null
    private var marcado = false

    /** Anota que se abre [origen] y dice si puede verse cerca del borde. */
    fun permiteAcercarse(origen: OrigenStream): Boolean {
        if (origen != actual) {
            actual = origen
            marcado = false
        }
        return !marcado
    }

    fun marcarActual() {
        marcado = true
    }
}
