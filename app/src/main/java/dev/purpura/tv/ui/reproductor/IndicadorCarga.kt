package dev.purpura.tv.ui.reproductor

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import kotlinx.coroutines.delay

/** Espera mínima antes de mostrar el anillo por una pausa de red, para que no parpadee. */
internal const val RETRASO_ANILLO_BUFFER_MS = 500L

/** Tiempo seguido con `isPlaying` tras el cual la carga inicial se quita aunque falte el fotograma. */
internal const val RETRASO_SONANDO_ESTABLE_MS = 2000L

private const val DURACION_VUELTA_MS = 1100
private const val BARRIDO_GRADOS = 110f
private const val FRACCION_ALTO_ANILLO = 0.11f
private const val FRACCION_GROSOR_ANILLO = 0.09f
private const val ALPHA_PISTA = 0.22f
private const val ALPHA_TEXTO_SECUNDARIO = 0.6f
private const val ALPHA_VELO = 0.55f
private val ANILLO_MIN = 40.dp
private val ANILLO_MAX = 88.dp

/** Qué pantalla de carga se dibuja encima del video; nunca las dos a la vez. */
internal enum class CargaVisible { NINGUNA, INICIAL, BUFFER }

/** Ya hay imagen o sonido: desde aquí se cuentan los 500 ms del anillo de búfer. */
internal fun hayAlgoQueVer(
    primerFotograma: Boolean,
    sonandoEstable: Boolean,
    soloAudio: Boolean,
    sonando: Boolean,
): Boolean = primerFotograma || sonandoEstable || (soloAudio && sonando)

/**
 * Decide la carga visible.
 *
 * La inicial dura desde que se busca el video hasta el primer fotograma (o, en «Solo audio»,
 * hasta que suena). Red de seguridad: si lleva [RETRASO_SONANDO_ESTABLE_MS] sonando sin
 * interrupción, se quita aunque no haya llegado el fotograma. Después solo actúa el búfer, y únicamente si ya pasó el retraso.
 */
internal fun decidirCargaVisible(
    buscando: Boolean,
    primerFotograma: Boolean,
    soloAudio: Boolean,
    sonando: Boolean,
    sonandoEstable: Boolean,
    almacenandoTrasRetraso: Boolean,
): CargaVisible {
    val hayAlgoQueVer = hayAlgoQueVer(primerFotograma, sonandoEstable, soloAudio, sonando)
    return when {
        buscando || !hayAlgoQueVer -> CargaVisible.INICIAL
        almacenandoTrasRetraso && !soloAudio -> CargaVisible.BUFFER
        else -> CargaVisible.NINGUNA
    }
}

/** Tamaño y grosor del anillo, proporcionales al alto útil para verse igual en 720p, 1080p y 4K. */
internal data class MedidasAnillo(val diametro: Dp, val grosor: Dp)

internal fun medidasAnillo(altoPantalla: Dp): MedidasAnillo {
    val diametro = (altoPantalla * FRACCION_ALTO_ANILLO).coerceIn(ANILLO_MIN, ANILLO_MAX)
    return MedidasAnillo(diametro = diametro, grosor = diametro * FRACCION_GROSOR_ANILLO)
}

/** Verdadero cuando [activo] lleva al menos [retrasoMs] sin interrupción; falso al instante al apagarse. */
@Composable
internal fun rememberActivoTrasRetraso(activo: Boolean, retrasoMs: Long): Boolean {
    var listo by remember { mutableStateOf(false) }
    LaunchedEffect(activo) {
        if (activo) {
            delay(retrasoMs)
            listo = true
        } else {
            listo = false
        }
    }
    return activo && listo
}

@Composable
internal fun AnilloCarga(modifier: Modifier = Modifier) {
    val medidas = medidasAnillo(LocalDimensionesPantalla.current.altoPantalla)
    val acento = AcentoPurpura
    // Un solo valor animado: se lee dentro del dibujo, así que solo se redibuja el Canvas.
    val angulo = rememberInfiniteTransition(label = "anilloCarga").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(DURACION_VUELTA_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "anguloAnillo",
    )
    Canvas(modifier = modifier.size(medidas.diametro)) {
        val grosor = medidas.grosor.toPx()
        val lado = size.minDimension - grosor
        val origen = Offset(grosor / 2f, grosor / 2f)
        val tamano = Size(lado, lado)
        drawArc(
            color = acento.copy(alpha = ALPHA_PISTA),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = origen,
            size = tamano,
            style = Stroke(width = grosor),
        )
        drawArc(
            color = acento,
            startAngle = angulo.value,
            sweepAngle = BARRIDO_GRADOS,
            useCenter = false,
            topLeft = origen,
            size = tamano,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
    }
}

/** Carga inicial: anillo, título de lo que se abre y «Cargando…». Ocupa el área del video. */
@Composable
internal fun CargaInicial(titulo: String, modifier: Modifier = Modifier) {
    val dimensiones = LocalDimensionesPantalla.current
    val textoCargando = stringResource(R.string.reproductor_cargando)
    val descripcion = "${stringResource(R.string.reproductor_cargando_accesibilidad)}, $titulo"
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clearAndSetSemantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dimensiones.margenVertical.coerceAtMost(20.dp)),
            modifier = Modifier.padding(horizontal = dimensiones.margenHorizontal * 2),
        ) {
            AnilloCarga()
            Text(
                text = titulo,
                style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = textoCargando,
                style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                color = Color.White.copy(alpha = ALPHA_TEXTO_SECUNDARIO),
            )
        }
    }
}

/** Pausa por la red: solo el anillo sobre el velo, y únicamente si la espera pasa de 500 ms. */
@Composable
internal fun CargaBuffer(modifier: Modifier = Modifier) {
    val descripcion = stringResource(R.string.reproductor_cargando_accesibilidad)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = ALPHA_VELO))
            .clearAndSetSemantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) {
        AnilloCarga()
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 960, heightDp = 540)
@Composable
private fun PreviewCargaInicial() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            CargaInicial(titulo = "Directo de ejemplo con un título bastante largo para comprobar dos líneas")
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1B1B1B, widthDp = 960, heightDp = 540)
@Composable
private fun PreviewCargaBuffer() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla { CargaBuffer() }
    }
}
