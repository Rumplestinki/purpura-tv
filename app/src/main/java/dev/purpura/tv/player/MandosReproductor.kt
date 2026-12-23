package dev.purpura.tv.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import dev.purpura.tv.player.stream.OrigenStream

/**
 * Lo que hace el control remoto sobre el player: pausa, saltos y velocidad, y la posición que
 * se ve en la barra. Vive en la actividad (no en el player) para sobrevivir al ExoPlayer nuevo
 * de onStart.
 */
internal class MandosReproductor(
    private val origenActual: () -> OrigenStream,
    private val reproductor: () -> Player?,
    private val capa: ControlCapaReproductor,
    private val progresoVod: ControlProgresoVod,
) {
    var posicionMs by mutableLongStateOf(0L)
    var duracionMs by mutableLongStateOf(0L)
        private set
    var reproduciendoAhora by mutableStateOf(true)

    /** Reflejo de `playWhenReady` para la pantalla. */
    var quiereReproducir by mutableStateOf(true)
    var velocidad by mutableStateOf(VelocidadVideo.X1)
        private set

    /** Antes de cargar un video: como si ya se reprodujera, desde [posicionInicialMs]. */
    fun reiniciar(posicionInicialMs: Long) {
        reproduciendoAhora = true
        quiereReproducir = true
        posicionMs = posicionInicialMs
        duracionMs = 0L
    }

    fun reiniciarVelocidad() {
        velocidad = VelocidadVideo.X1
        reproductor()?.setPlaybackSpeed(VelocidadVideo.X1.factor)
    }

    fun ciclarVelocidad() {
        if (!origenActual().permiteControlTiempo) return
        velocidad = velocidad.siguiente()
        reproductor()?.setPlaybackSpeed(velocidad.factor)
    }

    /** El player no siempre sabe la duración: entonces se conserva la última. */
    fun anotarDuracion(duracion: Long) {
        if (duracion > 0L) {
            duracionMs = duracion
        }
    }

    fun refrescarProgreso() {
        if (!origenActual().permiteControlTiempo) return
        val player = reproductor() ?: return
        anotarDuracion(player.duration)
        posicionMs = player.currentPosition.coerceAtLeast(0L)
    }

    /**
     * OK sobre un directo en pausa. Solo llama a play(): el salto al punto actual del directo lo
     * hace la actividad en onPlayWhenReadyChanged, que también cubre la voz. Saltar aquí además
     * vaciaría el búfer dos veces seguidas.
     */
    fun reanudarDirecto() {
        val player = reproductor() ?: return
        if (origenActual() !is OrigenStream.Directo) return
        player.play()
    }

    fun alternarPausa() {
        val player = reproductor() ?: return
        if (origenActual() is OrigenStream.Directo) {
            if (player.playWhenReady) {
                player.pause()
                quiereReproducir = false
            } else {
                reanudarDirecto()
                quiereReproducir = true
            }
            capa.mostrarORegistrarActividad()
            return
        }
        if (!origenActual().permiteControlTiempo) return
        if (player.playbackState == Player.STATE_ENDED) {
            volverAlPrincipio(player)
            player.playWhenReady = true
            quiereReproducir = true
            reproduciendoAhora = true
        } else {
            val nuevoEstado = !player.playWhenReady
            player.playWhenReady = nuevoEstado
            quiereReproducir = nuevoEstado
            reproduciendoAhora = nuevoEstado
            if (!nuevoEstado) {
                progresoVod.guardarSiIniciado()
            }
        }
        refrescarProgreso()
        capa.mostrarORegistrarActividad()
    }

    /** Las teclas de reproducir y pausar del mando, que no alternan. */
    fun establecerPausa(reproducir: Boolean) {
        if (!origenActual().permiteControlTiempo) return
        val player = reproductor() ?: return
        if (reproducir && player.playbackState == Player.STATE_ENDED) {
            volverAlPrincipio(player)
        }
        player.playWhenReady = reproducir
        quiereReproducir = reproducir
        reproduciendoAhora = reproducir
        if (!reproducir) {
            progresoVod.guardarSiIniciado()
        }
        refrescarProgreso()
        capa.mostrarORegistrarActividad()
    }

    fun desplazar(deltaMs: Long) {
        if (!origenActual().permiteControlTiempo) return
        val player = reproductor() ?: return
        saltarA(calcularNuevaPosicionMs(player.currentPosition, player.duration, deltaMs))
    }

    /** Posición real del player, al momento (la de [posicionMs] puede tener hasta medio segundo). */
    fun leerPosicionActual(): Long {
        refrescarProgreso()
        return posicionMs
    }

    /** Un salto de verdad a [destinoMs]; es el que cuenta para el progreso guardado. */
    fun saltarA(destinoMs: Long) {
        if (!origenActual().permiteControlTiempo) return
        val player = reproductor() ?: return
        val duracion = player.duration
        val nuevaPosicion = calcularNuevaPosicionMs(
            posicionActualMs = destinoMs,
            duracionMs = duracion,
            deltaMs = 0L,
        )
        player.seekTo(nuevaPosicion)
        posicionMs = nuevaPosicion
        progresoVod.alSaltar(nuevaPosicion)
        anotarDuracion(duracion)
        capa.registrarActividad()
    }

    private fun volverAlPrincipio(player: Player) {
        player.seekTo(0L)
        posicionMs = 0L
        progresoVod.alSaltar(0L)
    }
}
