package dev.purpura.tv.player.mosaico

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import dev.purpura.tv.player.PistaVideo
import dev.purpura.tv.player.extraerPistasVideo

internal fun elegirPistaParaAltura(
    pistas: List<PistaVideo>,
    altoObjetivo: Int,
    preferirBajosFps: Boolean = true,
): PistaVideo? = pistas
    .asSequence()
    .filter { it.alto == altoObjetivo }
    .minWithOrNull(
        if (preferirBajosFps) {
            compareBy<PistaVideo> { it.fps > 35f }
                .thenByDescending { it.bitrate }
        } else {
            compareByDescending<PistaVideo> { it.fps }
                .thenByDescending { it.bitrate }
        },
    )

fun aplicarCalidadMosaico(
    player: Player,
    calidad: CalidadSecundario,
) {
    aplicarAlturaObjetivoMosaico(
        player = player,
        altoMaximo = calidad.altoMaximo,
        preferirBajosFps = true,
    )
}

fun aplicarCalidadPrincipalMosaico(
    player: Player,
    calidad: CalidadPrincipal,
) {
    aplicarAlturaObjetivoMosaico(
        player = player,
        altoMaximo = calidad.altoMaximo,
        preferirBajosFps = false,
    )
}

private fun aplicarAlturaObjetivoMosaico(
    player: Player,
    altoMaximo: Int?,
    preferirBajosFps: Boolean,
) {
    val builder = player.trackSelectionParameters
        .buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)

    if (altoMaximo == null) {
        builder
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .clearVideoSizeConstraints()
    } else {
        builder.setMaxVideoSize(Int.MAX_VALUE, altoMaximo)
        val pistas = extraerPistasVideo(player.currentTracks)
        val pistaObjetivo = elegirPistaParaAltura(
            pistas = pistas,
            altoObjetivo = altoMaximo,
            preferirBajosFps = preferirBajosFps,
        )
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
