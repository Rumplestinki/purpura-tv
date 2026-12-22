package dev.purpura.tv.ui.canal

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario
import dev.purpura.tv.ui.theme.TextoSobreAcento

@Composable
internal fun EstadoCargandoPestana(descripcion: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        IndicadorCargaCanal(descripcion = descripcion)
    }
}

@Composable
internal fun EstadoVacioPestana(mensaje: String) {
    val dimensiones = LocalDimensionesPantalla.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = mensaje,
            style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
            color = TextoSecundario,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun EstadoErrorPestana(
    mensaje: String,
    focoReintentar: FocusRequester,
    focoPestanaActiva: FocusRequester,
    onReintentar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = mensaje,
            style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
            color = TextoClaro,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onReintentar,
            modifier = Modifier
                .focusRequester(focoReintentar)
                .focusProperties {
                    up = focoPestanaActiva
                },
            colors = ButtonDefaults.colors(
                containerColor = SuperficieOscura,
                contentColor = TextoClaro,
                focusedContainerColor = AcentoPurpura,
                focusedContentColor = TextoSobreAcento,
            ),
        ) {
            Text(text = stringResource(R.string.canal_reintentar))
        }
    }
}

@Composable
internal fun IndicadorCargandoMasCanal() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        IndicadorCargaCanal(
            descripcion = stringResource(R.string.canal_cargando_mas),
            tamano = 32.dp,
        )
    }
}

@Composable
internal fun ErrorPaginacionCanal(mensaje: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = mensaje,
            style = MaterialTheme.typography.bodyMedium,
            color = TextoSecundario,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun PantallaEstadoAccionCanal(
    mensaje: String,
    textoBoton: String,
    focoBoton: FocusRequester,
    onClickBoton: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FondoOled)
            .padding(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(
            dimensiones.espaciadoSecciones,
            Alignment.CenterVertically,
        ),
    ) {
        Text(
            text = mensaje,
            style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
            color = TextoClaro,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onClickBoton,
            modifier = Modifier.focusRequester(focoBoton),
            colors = ButtonDefaults.colors(
                containerColor = SuperficieOscura,
                contentColor = TextoClaro,
                focusedContainerColor = AcentoPurpura,
                focusedContentColor = TextoSobreAcento,
            ),
        ) {
            Text(text = textoBoton)
        }
    }
}

@Composable
internal fun IndicadorCargaCanal(
    descripcion: String,
    modifier: Modifier = Modifier,
    tamano: Dp = 44.dp,
) {
    val transicion = rememberInfiniteTransition(label = "carga_canal")
    val angulo by transicion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_000, easing = LinearEasing),
        ),
        label = "angulo_carga_canal",
    )
    val colorPista = SuperficieOscura
    val colorAcento = AcentoPurpura
    Canvas(
        modifier = modifier
            .size(tamano)
            .semantics { contentDescription = descripcion },
    ) {
        val grosor = 4.dp.toPx()
        drawArc(
            color = colorPista,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
        drawArc(
            color = colorAcento,
            startAngle = angulo,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
    }
}
