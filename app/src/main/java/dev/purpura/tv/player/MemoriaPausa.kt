package dev.purpura.tv.player

import dev.purpura.tv.player.stream.OrigenStream

/** Recuerda si lo que se veía estaba en pausa. */
internal class MemoriaPausa(private val origenActual: () -> OrigenStream) {
    val volverEnPausa: Boolean
        get() = false

    @Suppress("UNUSED_PARAMETER")
    fun alCambiar(quiereReproducir: Boolean, motivo: Int, aLaVista: Boolean) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun restaurar(enPausa: Boolean) = Unit

    fun olvidar() = Unit
}
