package dev.purpura.tv.player.latencia

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LivePlaybackSpeedControl
import androidx.media3.exoplayer.hls.HlsManifest
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import dev.purpura.tv.player.stream.OrigenStream
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Acerca los directos al borde usando los segmentos adelantados de Twitch y los devuelve al retraso
 * normal si el reproductor se queda sin datos. Se usa desde el hilo principal.
 *
 * @param activado si la opción de Ajustes está encendida; se consulta al abrir cada directo.
 * @param registrarParada apunta una parada y dice si ya son demasiadas (`PoliticaRecuperacion`).
 */
@OptIn(UnstableApi::class)
internal class ControlLatencia(
    private val activado: () -> Boolean,
    private val registrarParada: () -> Boolean,
) {
    private val hiloPrincipal = Handler(Looper.getMainLooper())
    private val canales = CanalConRetrasoNormal()

    @Volatile
    private var estado: EstadoLatencia? = null
    private var velocidad: VelocidadLatencia? = null
    private var saltoPendiente = false

    /** Cada reproductor necesita el suyo. */
    fun crearControlVelocidad(): LivePlaybackSpeedControl =
        VelocidadLatencia(
            estado = { estado },
            onParada = { afectado -> hiloPrincipal.post { alQuedarseSinDatos(afectado) } },
        ).also { velocidad = it }

    /** Fuente para ver [origen] cerca del borde, o `null` si hay que reproducirlo como siempre. */
    fun crearFuente(contexto: Context, item: MediaItem, origen: OrigenStream): MediaSource? {
        saltoPendiente = false
        estado = null
        val permitido = canales.permiteAcercarse(origen)
        if (origen !is OrigenStream.Directo || !permitido || !activado()) return null

        val nuevo = EstadoLatencia()
        estado = nuevo
        val datos = ResolvingDataSource.Factory(DefaultDataSource.Factory(contexto)) { peticion ->
            if (nuevo.esAdelantada(peticion.uri.toString())) {
                peticion.buildUpon()
                    .setFlags(peticion.flags or DataSpec.FLAG_MIGHT_NOT_USE_FULL_NETWORK_SPEED)
                    .build()
            } else {
                peticion
            }
        }
        return HlsMediaSource.Factory(datos)
            .setPlaylistParserFactory(AnalizadorListasLatencia(nuevo))
            .createMediaSource(item)
    }

    private fun alQuedarseSinDatos(afectado: EstadoLatencia) {
        // Pudo cambiar el canal mientras el aviso llegaba al hilo principal.
        if (afectado !== estado || saltoPendiente || !registrarParada()) return
        afectado.volverARetrasoNormal()
        canales.marcarActual()
        saltoPendiente = true
    }

    /**
     * Tras volver al retraso normal, retrocede en cuanto llega la primera lista sin adaptar: su
     * posición por defecto ya es la de siempre.
     */
    fun alCambiarLinea(player: ExoPlayer) {
        if (!saltoPendiente) return
        val lista = (player.currentManifest as? HlsManifest)?.mediaPlaylist ?: return
        if (lista.serverControl.holdBackUs != C.TIME_UNSET) return
        saltoPendiente = false
        player.seekToDefaultPosition()
    }

    /** Solo en depuración: una línea cada 5 s, sin canal ni direcciones. */
    suspend fun registrarRetraso(player: ExoPlayer) {
        while (true) {
            delay(INTERVALO_REGISTRO_MS)
            if (!player.isCurrentMediaItemLive || player.currentLiveOffset == C.TIME_UNSET) continue
            val objetivoUs = velocidad?.targetLiveOffsetUs ?: C.TIME_UNSET
            Log.d(
                ETIQUETA_REGISTRO,
                String.format(
                    Locale.ROOT,
                    "modo=%s retraso=%.1fs objetivo=%s bufer=%.1fs velocidad=%.2f adelantados=%d",
                    if (estado?.cerca == true) "cerca" else "normal",
                    player.currentLiveOffset / MS_POR_SEGUNDO,
                    if (objetivoUs == C.TIME_UNSET) {
                        "-"
                    } else {
                        String.format(Locale.ROOT, "%.1fs", objetivoUs / US_POR_SEGUNDO)
                    },
                    player.totalBufferedDuration / MS_POR_SEGUNDO,
                    velocidad?.velocidad ?: 1f,
                    estado?.adelantados ?: 0,
                ),
            )
        }
    }

    private companion object {
        const val ETIQUETA_REGISTRO = "PurpuraLatencia"
        const val INTERVALO_REGISTRO_MS = 5_000L
        const val MS_POR_SEGUNDO = 1_000.0
        const val US_POR_SEGUNDO = 1_000_000.0
    }
}
