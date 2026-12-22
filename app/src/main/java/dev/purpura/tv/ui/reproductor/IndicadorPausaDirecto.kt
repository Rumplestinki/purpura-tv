package dev.purpura.tv.ui.reproductor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar

private const val ALPHA_VELO_PAUSA = 0.55f
private const val ALPHA_TEXTO_SECUNDARIO_PAUSA = 0.6f

/**
 * Un directo parado y listo (por voz o porque otra app pidió el audio) no tiene otra forma de
 * reanudarse. No asoma durante la carga, el búfer, un error ni el cambio de calidad, ni con
 * «Solo audio» sonando (ahí `playWhenReady` es verdadero). Una interrupción corta que ExoPlayer
 * gestiona solo (`suppressionReason`) vuelve sola y tampoco necesita el texto.
 */
internal fun debeMostrarPausaDirecto(
    esDirecto: Boolean,
    reproduciendoEstado: Boolean,
    playbackState: Int,
    playWhenReady: Boolean,
    suppressionReason: Int,
    capaVisible: Boolean,
    listaCalidadAbierta: Boolean,
): Boolean = esDirecto &&
    reproduciendoEstado &&
    playbackState == Player.STATE_READY &&
    !playWhenReady &&
    suppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
    !capaVisible &&
    !listaCalidadAbierta

/** «En pausa» centrado sobre el video, al estilo del indicador de carga. */
@Composable
internal fun IndicadorPausaDirecto(modifier: Modifier = Modifier) {
    val dimensiones = LocalDimensionesPantalla.current
    val titulo = stringResource(R.string.reproductor_en_pausa)
    val ayuda = stringResource(R.string.reproductor_en_pausa_ayuda)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = ALPHA_VELO_PAUSA))
            .clearAndSetSemantics { contentDescription = "$titulo. $ayuda" },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dimensiones.margenVertical.coerceAtMost(20.dp)),
            modifier = Modifier.padding(horizontal = dimensiones.margenHorizontal * 2),
        ) {
            Text(
                text = titulo,
                style = MaterialTheme.typography.headlineMedium.escalar(dimensiones.escalaTitulos),
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text = ayuda,
                style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                color = Color.White.copy(alpha = ALPHA_TEXTO_SECUNDARIO_PAUSA),
                textAlign = TextAlign.Center,
            )
        }
    }
}
