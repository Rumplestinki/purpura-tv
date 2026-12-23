package dev.purpura.tv.player.latencia

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl
import androidx.media3.exoplayer.LivePlaybackSpeedControl

/**
 * Corrección de velocidad de Media3 (±3 %, sin cambiar el tono de la voz) solo para los directos que
 * se ven cerca del borde. En los demás se comporta igual que la de serie.
 */
@OptIn(UnstableApi::class)
internal class VelocidadLatencia(
    private val estado: () -> EstadoLatencia?,
    private val onParada: (EstadoLatencia) -> Unit,
    private val base: LivePlaybackSpeedControl = DefaultLivePlaybackSpeedControl.Builder().build(),
) : LivePlaybackSpeedControl by base {

    private val objetivo = ObjetivoEstable()
    private var estadoDelObjetivo: EstadoLatencia? = null

    /** Última velocidad aplicada, para el registro de depuración. */
    @Volatile
    var velocidad: Float = 1f
        private set

    override fun setLiveConfiguration(liveConfiguration: MediaItem.LiveConfiguration) {
        val actual = estado()?.takeIf { it.cerca }
        if (actual !== estadoDelObjetivo) objetivo.olvidar()
        estadoDelObjetivo = actual
        if (actual == null) {
            base.setLiveConfiguration(liveConfiguration)
            return
        }
        base.setLiveConfiguration(
            liveConfiguration.buildUpon()
                .setTargetOffsetMs(objetivo.actualizar(liveConfiguration.targetOffsetMs))
                .setMinPlaybackSpeed(VELOCIDAD_MINIMA)
                .setMaxPlaybackSpeed(VELOCIDAD_MAXIMA)
                .build(),
        )
    }

    /** Media3 avisa aquí solo cuando se queda sin datos reproduciendo: ni al arrancar ni al saltar. */
    override fun notifyRebuffer() {
        base.notifyRebuffer()
        estado()?.takeIf { it.cerca }?.let(onParada)
    }

    override fun getAdjustedPlaybackSpeed(liveOffsetUs: Long, bufferedDurationUs: Long): Float =
        base.getAdjustedPlaybackSpeed(liveOffsetUs, bufferedDurationUs).also { velocidad = it }

    private companion object {
        const val VELOCIDAD_MINIMA = 0.97f
        const val VELOCIDAD_MAXIMA = 1.03f
    }
}
