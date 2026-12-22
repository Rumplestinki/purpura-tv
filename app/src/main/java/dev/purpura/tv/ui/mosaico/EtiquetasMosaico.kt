package dev.purpura.tv.ui.mosaico

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.player.mosaico.EstadoRecuadro
import dev.purpura.tv.player.mosaico.PosicionSecundarios
import dev.purpura.tv.player.mosaico.RecuadroMosaico
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario
import dev.purpura.tv.ui.theme.TextoSobreAcento

internal val FondoEtiqueta = Color(0xBD000000)
private val BordeInactivo = Color(0x28FFFFFF)
private const val DURACION_DESVANECER_MS = 350

/** Ayuda del secundario enfocado; se desvanece con las etiquetas sin recomponer el resto. */
@Composable
internal fun AyudaSecundario(
    etiquetasVisibles: () -> Boolean,
    posicion: PosicionSecundarios,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val alfa by animateFloatAsState(
        targetValue = if (etiquetasVisibles()) 1f else 0f,
        animationSpec = tween(DURACION_DESVANECER_MS),
        label = "alfaAyudaSecundario",
    )
    Text(
        text = stringResource(R.string.mosaico_ayuda_secundario),
        style = MaterialTheme.typography.bodySmall.escalar(dimensiones.escalaTitulos),
        color = TextoClaro,
        // Con chat y 3 secundarios la zona se estrecha: que baje a otra línea en vez de cortarse.
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .graphicsLayer { alpha = alfa }
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .background(FondoEtiqueta, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/**
 * Nombre, insignias, resolución y borde de foco. Es el único sitio que lee la
 * visibilidad: al cambiar solo se redibuja esta capa (alfa diferido), no el video.
 * Un recuadro que no está reproduciendo mantiene su nombre a la vista.
 */
@Composable
internal fun CapaEtiquetasRecuadro(
    recuadro: RecuadroMosaico,
    textoResolucion: String,
    mosaicoSilenciado: Boolean,
    enfocado: State<Boolean>,
    etiquetasVisibles: () -> Boolean,
    forma: RoundedCornerShape,
) {
    val mantenerNombre = recuadro.estado != EstadoRecuadro.Reproduciendo
    val alfa by animateFloatAsState(
        targetValue = if (etiquetasVisibles()) 1f else 0f,
        animationSpec = tween(DURACION_DESVANECER_MS),
        label = "alfaEtiquetas",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = alfa }
                .border(
                    width = if (enfocado.value) 3.dp else 1.dp,
                    color = if (enfocado.value) AcentoPurpura else BordeInactivo,
                    shape = forma,
                ),
        ) {
            if (!mantenerNombre) {
                EtiquetaRecuadro(
                    recuadro = recuadro,
                    textoResolucion = textoResolucion,
                    mosaicoSilenciado = mosaicoSilenciado,
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
        if (mantenerNombre) {
            EtiquetaRecuadro(
                recuadro = recuadro,
                textoResolucion = textoResolucion,
                mosaicoSilenciado = mosaicoSilenciado,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
    }
}

@Composable
private fun EtiquetaRecuadro(
    recuadro: RecuadroMosaico,
    textoResolucion: String,
    mosaicoSilenciado: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .padding(8.dp)
            .background(FondoEtiqueta, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = recuadro.nombreVisible,
            color = Color.White,
            fontSize = if (recuadro.esPrincipal) 14.sp else 12.sp,
            lineHeight = if (recuadro.esPrincipal) 18.sp else 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (recuadro.esPrincipal) {
            Text(
                text = stringResource(R.string.mosaico_insignia_principal),
                color = TextoSobreAcento,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(AcentoPurpura, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Text(
            text = textoResolucion,
            color = TextoSecundario,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        if (recuadro.tieneSonido) {
            Text(
                text = stringResource(R.string.mosaico_insignia_sonido),
                color = TextoClaro,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        } else if (recuadro.esPrincipal && mosaicoSilenciado) {
            Text(
                text = stringResource(R.string.mosaico_insignia_silenciado),
                color = TextoSecundario,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}
