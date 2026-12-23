package dev.purpura.tv.player.mosaico

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player

/** Lo que le toca a un recuadro en el audio: solo el que tiene sonido maneja el foco. */
data class TurnoAudio(
    val login: String,
    val volumen: Float,
    val manejaFoco: Boolean,
)

/**
 * Primero los que sueltan el foco y al final el que lo pide, para que no se lo quiten entre
 * ellos. Con el mosaico en silencio no lo pide nadie.
 */
fun ordenarTurnosAudio(recuadros: List<RecuadroMosaico>): List<TurnoAudio> =
    recuadros.map { it.turnoAudio() }.sortedBy { it.manejaFoco }

fun RecuadroMosaico.turnoAudio(): TurnoAudio =
    TurnoAudio(login = login, volumen = volumen, manejaFoco = tieneSonido)

private val atributosAudio: AudioAttributes by lazy {
    AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()
}

fun aplicarTurnoAudio(player: Player, turno: TurnoAudio) {
    player.volume = turno.volumen
    player.setAudioAttributes(atributosAudio, turno.manejaFoco)
    // Uno que se paró al perder el foco no debe quedarse parado cuando ya no suena.
    if (!turno.manejaFoco) reanudarEnDirecto(player)
}

/** Vuelve a reproducir por el punto en vivo si estaba parado; si no lo estaba, no toca nada. */
fun reanudarEnDirecto(player: Player) {
    if (player.playWhenReady) return
    if (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING) {
        player.seekToDefaultPosition()
    }
    player.play()
}
