package dev.purpura.tv.player.latencia

/**
 * Suaviza el objetivo de retraso. Media3 lo recalcula en cada recarga y baila hasta una recarga según
 * el instante en que cae; sin esto la velocidad cambiaría sin parar. El menor valor visto es el bueno
 * (la lista recién publicada) y solo sube si el directo se retrasa de verdad.
 */
internal class ObjetivoEstable(private val subidaRealMs: Long = SUBIDA_REAL_MS) {

    private var actualMs: Long? = null

    fun actualizar(nuevoMs: Long): Long {
        val previo = actualMs
        val elegido = if (previo == null || nuevoMs < previo || nuevoMs - previo > subidaRealMs) nuevoMs else previo
        actualMs = elegido
        return elegido
    }

    fun olvidar() {
        actualMs = null
    }

    companion object {
        /** Más que la recarga más larga entre dos listas nuevas. */
        const val SUBIDA_REAL_MS = 5_000L
    }
}
