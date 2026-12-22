package dev.purpura.tv.player

import androidx.annotation.StringRes
import dev.purpura.tv.R

/** Velocidades de reproducción disponibles en un VOD. El orden define el ciclo del botón. */
enum class VelocidadVideo(val factor: Float, @StringRes val etiquetaRes: Int) {
    X1(1f, R.string.velocidad_1x),
    X1_25(1.25f, R.string.velocidad_1_25x),
    X1_5(1.5f, R.string.velocidad_1_5x),
    X1_75(1.75f, R.string.velocidad_1_75x),
    X2(2f, R.string.velocidad_2x),
    ;

    /** La siguiente velocidad; de la última vuelve a la primera. */
    fun siguiente(): VelocidadVideo = entries[(ordinal + 1) % entries.size]
}
