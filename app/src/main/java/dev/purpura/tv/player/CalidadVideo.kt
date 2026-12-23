package dev.purpura.tv.player

import androidx.compose.runtime.Immutable
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import dev.purpura.tv.player.stream.VarianteStream
import kotlin.math.abs

@Immutable
data class PistaVideo(
    val alto: Int,
    val fps: Float,
    val bitrate: Int,
    val indiceGrupo: Int,
    val indicePista: Int,
)

@Immutable
sealed interface OpcionCalidad {
    data object Auto : OpcionCalidad

    @Immutable
    data class Fija(
        val etiqueta: String,
        val pista: PistaVideo,
    ) : OpcionCalidad

    @Immutable
    data class Directa(
        val etiqueta: String,
        val alto: Int,
        val fps: Float,
        val url: String,
    ) : OpcionCalidad

    data object SoloAudio : OpcionCalidad
}

fun etiquetaCalidad(alto: Int, fps: Float): String =
    if (fps >= 50f) "${alto}p60" else "${alto}p"

fun opcionesCalidad(pistas: List<PistaVideo>): List<OpcionCalidad> {
    val fijas = pistas
        .asSequence()
        .filter { it.alto > 0 }
        .groupBy { etiquetaCalidad(it.alto, it.fps) }
        .map { (etiqueta, grupo) ->
            val mejor = grupo.maxWith(
                compareBy<PistaVideo> { it.bitrate }
                    .thenBy { it.fps },
            )
            OpcionCalidad.Fija(
                etiqueta = etiqueta,
                pista = mejor,
            )
        }
        .sortedWith(
            compareByDescending<OpcionCalidad.Fija> { it.pista.alto }
                .thenByDescending { it.pista.fps >= 50f }
                .thenByDescending { it.pista.fps },
        )

    return buildList(fijas.size + 2) {
        add(OpcionCalidad.Auto)
        addAll(fijas)
        add(OpcionCalidad.SoloAudio)
    }
}

fun opcionesCalidadDesdeVariantes(variantes: List<VarianteStream>): List<OpcionCalidad.Directa> =
    variantes
        .asSequence()
        .filter { it.url.isNotBlank() }
        .map { variante ->
            val alto = variante.alto ?: 0
            val fps = (variante.fps ?: 0.0).toFloat()
            val etiqueta = if (alto > 0) {
                etiquetaCalidad(alto, fps)
            } else {
                variante.nombre.ifBlank { "Video" }
            }
            OpcionCalidad.Directa(
                etiqueta = etiqueta,
                alto = alto,
                fps = fps,
                url = variante.url,
            )
        }
        .groupBy { it.etiqueta }
        .map { (_, grupo) ->
            grupo.maxBy { it.fps }
        }
        .sortedWith(
            compareByDescending<OpcionCalidad.Directa> { it.alto }
                .thenByDescending { it.fps >= 50f }
                .thenByDescending { it.fps },
        )

/**
 * La opción de [opciones] que corresponde a la [elegida] cuando cambian las pistas del video: la
 * misma o, si ya no existe, la más cercana (a igual distancia, la más baja, que pide menos red).
 * Null mientras no haya ninguna pista de video.
 */
internal fun calidadEquivalente(
    elegida: OpcionCalidad.Fija,
    opciones: List<OpcionCalidad>,
): OpcionCalidad.Fija? {
    val fijas = opciones.filterIsInstance<OpcionCalidad.Fija>()
    return fijas.firstOrNull { it.etiqueta == elegida.etiqueta }
        ?: fijas.minWithOrNull(
            compareBy<OpcionCalidad.Fija> { abs(it.pista.alto - elegida.pista.alto) }
                .thenBy { it.pista.alto }
                .thenBy { abs(it.pista.fps - elegida.pista.fps) },
        )
}

fun extraerPistasVideo(tracks: Tracks): List<PistaVideo> {
    val pistas = mutableListOf<PistaVideo>()
    tracks.groups.forEachIndexed { indiceGrupo, grupo ->
        if (grupo.type != C.TRACK_TYPE_VIDEO) return@forEachIndexed
        for (indicePista in 0 until grupo.length) {
            if (!grupo.isTrackSupported(indicePista, /* allowExceedsCapabilities= */ true)) continue
            val formato = grupo.getTrackFormat(indicePista)
            if (formato.height > 0) {
                pistas += PistaVideo(
                    alto = formato.height,
                    fps = formato.frameRate,
                    bitrate = formato.bitrate,
                    indiceGrupo = indiceGrupo,
                    indicePista = indicePista,
                )
            }
        }
    }
    return pistas
}

fun aplicarOpcionCalidad(player: Player, opcion: OpcionCalidad) {
    val builder = player.trackSelectionParameters.buildUpon()
    when (opcion) {
        OpcionCalidad.Auto -> {
            builder
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
        }

        is OpcionCalidad.Fija -> {
            val grupo = player.currentTracks.groups
                .getOrNull(opcion.pista.indiceGrupo)
                ?.takeIf {
                    it.type == C.TRACK_TYPE_VIDEO &&
                        opcion.pista.indicePista in 0 until it.length
                }
                ?: return
            builder
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                .setOverrideForType(
                    TrackSelectionOverride(
                        grupo.mediaTrackGroup,
                        listOf(opcion.pista.indicePista),
                    ),
                )
        }

        is OpcionCalidad.Directa -> {
            return
        }

        OpcionCalidad.SoloAudio -> {
            builder
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
        }
    }
    player.trackSelectionParameters = builder.build()
}
