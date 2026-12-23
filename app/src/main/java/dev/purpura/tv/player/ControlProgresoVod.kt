package dev.purpura.tv.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import dev.purpura.tv.datos.progreso.AlmacenProgreso
import dev.purpura.tv.datos.progreso.ProgresoVod
import dev.purpura.tv.datos.progreso.formatearPosicionContinuar
import dev.purpura.tv.player.stream.OrigenStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Por dónde va el VOD: lo guarda cada poco y al salir, y muestra «Continuar» al retomarlo.
 * De un clip solo recuerda la posición mientras la pantalla siga abierta; de un directo, nada.
 *
 * @param almacen se pide solo con un VOD: abrirlo lee las preferencias del disco.
 * @param duracionConocidaMs la última duración vista, por si el player ya no la da.
 * @param textoContinuar texto del aviso a partir de la posición ya escrita («1:02:03»).
 */
internal class ControlProgresoVod(
    private val alcance: CoroutineScope,
    private val almacen: () -> AlmacenProgreso,
    private val origenActual: () -> OrigenStream,
    private val reproductor: () -> Player?,
    private val reproduciendo: () -> Boolean,
    private val titulo: () -> String,
    private val duracionConocidaMs: () -> Long,
    private val textoContinuar: (String) -> String,
) {
    /** Dónde seguir si hay que volver a cargar el video. */
    var posicionReanudacionMs: Long = 0L

    /** Si el player llegó a estar listo: antes, su posición todavía no vale. */
    var reproduccionIniciada: Boolean = false
        private set

    var canal: String = ""
        private set

    var avisoContinuando by mutableStateOf<String?>(null)
        private set

    private var miniaturaUrl: String? = null
    private var pendienteAvisoContinuar: Boolean = false
    private var posicionAvisoContinuarMs: Long = 0L
    private var trabajoGuardado: Job? = null
    private var trabajoAviso: Job? = null

    /** @return lo guardado del VOD que se abre, o null si no hay nada o no es un VOD. */
    fun alAbrir(pedido: PedidoReproductor): ProgresoVod? {
        reproduccionIniciada = false
        ocultarAviso()
        val origen = pedido.origen
        if (origen !is OrigenStream.Vod) {
            posicionReanudacionMs = 0L
            pendienteAvisoContinuar = false
            posicionAvisoContinuarMs = 0L
            canal = ""
            miniaturaUrl = null
            return null
        }
        val guardado = almacen().obtenerPorId(origen.id)
        posicionReanudacionMs = guardado?.posicionMs ?: 0L
        pendienteAvisoContinuar = posicionReanudacionMs > 0L
        posicionAvisoContinuarMs = posicionReanudacionMs
        canal = pedido.canal.ifBlank { guardado?.canal.orEmpty() }
        miniaturaUrl = pedido.miniaturaUrl ?: guardado?.miniaturaUrl
        return guardado
    }

    fun alEstarListo(posicionMs: Long) {
        if (!origenActual().permiteControlTiempo) return
        reproduccionIniciada = true
        posicionReanudacionMs = posicionMs
        if (pendienteAvisoContinuar && posicionAvisoContinuarMs > 0L) {
            pendienteAvisoContinuar = false
            mostrarAviso(posicionAvisoContinuarMs)
        }
    }

    /** El video llegó al final: ya no hay nada que continuar. */
    fun alTerminar() {
        val origen = origenActual()
        if (!origen.permiteControlTiempo) return
        cancelarGuardadoPeriodico()
        if (origen is OrigenStream.Vod) {
            almacen().quitar(origen.id)
        }
        posicionReanudacionMs = 0L
        reproduccionIniciada = false
    }

    fun alCambiarReproduciendo(reproduciendo: Boolean) {
        if (origenActual() !is OrigenStream.Vod) return
        actualizarGuardadoPeriodico(reproduciendo)
        if (reproduciendo) return
        val player = reproductor()
        if (
            player != null &&
            reproduccionIniciada &&
            player.playbackState != Player.STATE_ENDED &&
            !player.playWhenReady
        ) {
            guardar(player)
        }
    }

    /** Al saltar o volver al principio: en un directo no hay nada que retomar. */
    fun alSaltar(posicionMs: Long) {
        if (origenActual().permiteControlTiempo) {
            posicionReanudacionMs = posicionMs
        }
    }

    /** Al pausar o fallar. */
    fun guardarSiIniciado() {
        val player = reproductor() ?: return
        if (reproduccionIniciada) {
            guardar(player)
        }
    }

    /** Al salir o cambiar de video: uno terminado ya se quitó y no se vuelve a guardar. */
    fun guardarAlSalir() {
        val player = reproductor() ?: return
        if (reproduccionIniciada && player.playbackState != Player.STATE_ENDED) {
            guardar(player)
        }
    }

    fun cancelarGuardadoPeriodico() {
        trabajoGuardado?.cancel()
        trabajoGuardado = null
    }

    fun ocultarAviso() {
        trabajoAviso?.cancel()
        trabajoAviso = null
        avisoContinuando = null
    }

    /** Antes de soltar o recargar el player. No guarda: eso es [guardarAlSalir]. */
    fun detener() {
        cancelarGuardadoPeriodico()
        ocultarAviso()
        reproduccionIniciada = false
    }

    private fun actualizarGuardadoPeriodico(reproduciendoAhora: Boolean) {
        cancelarGuardadoPeriodico()
        if (!reproduciendoAhora) return
        trabajoGuardado = alcance.launch {
            while (reproduciendo() && origenActual() is OrigenStream.Vod) {
                delay(INTERVALO_GUARDADO_MS)
                val player = reproductor() ?: break
                if (reproduccionIniciada && player.isPlaying) {
                    guardar(player)
                }
            }
        }
    }

    private fun guardar(player: Player) {
        val origen = origenActual()
        if (!origen.permiteControlTiempo) return
        val posicion = player.currentPosition.coerceAtLeast(0L)
        posicionReanudacionMs = posicion
        if (origen !is OrigenStream.Vod || origen.id.isBlank()) return
        val duracion = player.duration.takeIf { it > 0L } ?: duracionConocidaMs()
        if (duracion <= 0L) return
        almacen().guardar(
            idVod = origen.id,
            titulo = titulo(),
            canal = canal,
            miniaturaUrl = miniaturaUrl,
            posicionMs = posicion,
            duracionMs = duracion,
        )
    }

    private fun mostrarAviso(posicionMs: Long) {
        trabajoAviso?.cancel()
        avisoContinuando = textoContinuar(formatearPosicionContinuar(posicionMs))
        trabajoAviso = alcance.launch {
            delay(DURACION_AVISO_MS)
            avisoContinuando = null
        }
    }

    companion object {
        const val INTERVALO_GUARDADO_MS = 10_000L
        const val DURACION_AVISO_MS = 3_500L
    }
}
