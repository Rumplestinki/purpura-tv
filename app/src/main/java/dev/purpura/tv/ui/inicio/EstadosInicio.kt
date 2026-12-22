package dev.purpura.tv.ui.inicio

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoSecundario
import kotlinx.coroutines.launch

@Composable
internal fun ContenedorFilaInicio(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    var teniaFoco by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .onFocusChanged { estado ->
                val ahoraTieneFoco = estado.hasFocus
                if (ahoraTieneFoco && !teniaFoco) {
                    scope.launch {
                        bringIntoViewRequester.bringIntoView()
                    }
                }
                teniaFoco = ahoraTieneFoco
            },
    ) {
        content()
    }
}

@Composable
internal fun EstadoCargaInicio(
    focoInicial: FocusRequester,
    onEnfocado: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val descripcion = stringResource(R.string.inicio_cargando_directos)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focoInicial)
            .onFocusChanged { estado ->
                if (estado.isFocused) {
                    onEnfocado()
                }
            }
            .focusable()
            .padding(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SpinnerCargaInicio(
            tamano = (40f * dimensiones.escalaTitulos).dp,
            grosor = 3.5.dp,
            descripcion = descripcion,
        )
        Text(
            text = descripcion,
            color = TextoSecundario,
            fontSize = (15f * dimensiones.escalaTitulos).sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun IndicadorCargaDirectosDiscreto() {
    val dimensiones = LocalDimensionesPantalla.current
    val descripcion = stringResource(R.string.inicio_cargando_directos)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimensiones.margenHorizontal, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpinnerCargaInicio(
            tamano = (22f * dimensiones.escalaTitulos).dp,
            grosor = 2.5.dp,
            descripcion = descripcion,
        )
        Text(
            text = descripcion,
            color = TextoSecundario,
            fontSize = (14f * dimensiones.escalaTitulos).sp,
            lineHeight = (18f * dimensiones.escalaTitulos).sp,
        )
    }
}

@Composable
private fun SpinnerCargaInicio(
    tamano: Dp,
    grosor: Dp,
    descripcion: String,
    modifier: Modifier = Modifier,
) {
    val transicion = rememberInfiniteTransition(label = "carga_inicio")
    val angulo by transicion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_000, easing = LinearEasing),
        ),
        label = "angulo_carga_inicio",
    )
    val colorPista = SuperficieOscura
    val colorAcento = AcentoPurpura
    Canvas(
        modifier = modifier
            .size(tamano)
            .semantics { contentDescription = descripcion },
    ) {
        val trazo = grosor.toPx()
        drawArc(
            color = colorPista,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = trazo, cap = StrokeCap.Round),
        )
        drawArc(
            color = colorAcento,
            startAngle = angulo,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = trazo, cap = StrokeCap.Round),
        )
    }
}

@Composable
internal fun EstadoVacioInicio(
    focoBoton: FocusRequester,
    onExplorarDirectos: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.displaySmall.escalar(dimensiones.escalaTitulos),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.inicio_vacio_mensaje),
            style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
            color = TextoSecundario,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))
        Button(
            onClick = onExplorarDirectos,
            modifier = Modifier.focusRequester(focoBoton),
            colors = ButtonDefaults.colors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                focusedContainerColor = MaterialTheme.colorScheme.secondary,
                focusedContentColor = MaterialTheme.colorScheme.onSecondary,
            ),
            scale = ButtonDefaults.scale(focusedScale = 1.08f),
            border = ButtonDefaults.border(
                focusedBorder = Border(
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
                ),
            ),
        ) {
            Text(
                text = stringResource(R.string.inicio_boton_explorar_directos),
                style = MaterialTheme.typography.labelLarge.escalar(dimensiones.escalaTitulos),
            )
        }
    }
}
