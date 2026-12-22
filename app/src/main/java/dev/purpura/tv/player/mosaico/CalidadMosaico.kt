package dev.purpura.tv.player.mosaico

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import dev.purpura.tv.player.PistaVideo
import dev.purpura.tv.player.extraerPistasVideo

internal fun elegirPistaParaAltura(
    pistas: List<PistaVideo>,
    altoObjetivo: Int,
): PistaVideo? = pistas
    .asSequence()
    .filter { it.alto == altoObjetivo }
    .minWithOrNull(
        compareBy<PistaVideo> { it.fps > 35f }
            .thenByDescending { it.bitrate },
    )

fun aplicarCalidadMosaico(
    player: Player,
    calidad: CalidadSecundario,
) {
    val builder = player.trackSelectionParameters
        .buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)

    val altoMaximo = calidad.altoMaximo
    if (altoMaximo == null) {
        builder
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .clearVideoSizeConstraints()
    } else {
        builder.setMaxVideoSize(Int.MAX_VALUE, altoMaximo)
        val pistas = extraerPistasVideo(player.currentTracks)
        val pistaObjetivo = elegirPistaParaAltura(pistas, altoMaximo)
        val grupo = pistaObjetivo?.let { pista ->
            player.currentTracks.groups
                .getOrNull(pista.indiceGrupo)
                ?.takeIf {
                    it.type == C.TRACK_TYPE_VIDEO &&
                        pista.indicePista in 0 until it.length
                }
        }
        if (pistaObjetivo != null && grupo != null) {
            builder.setOverrideForType(
                TrackSelectionOverride(
                    grupo.mediaTrackGroup,
                    listOf(pistaObjetivo.indicePista),
                ),
            )
        } else {
            builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        }
    }

    player.trackSelectionParameters = builder.build()
}
