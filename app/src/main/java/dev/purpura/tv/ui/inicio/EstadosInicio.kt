package dev.purpura.tv.ui.inicio

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.ui.comun.EsqueletoTarjetaDirecto
import dev.purpura.tv.ui.comun.EstadoConAccion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoSecundario
import kotlinx.coroutines.launch

enum class EstadoPantallaInicio {
    CARGANDO,
    BIENVENIDA,
    VACIO_CON_SESION,
    SIN_CONEXION,
    ERROR,
    CONTENIDO,
}

fun resolverEstadoPantallaInicio(
    filas: FilasInicio,
    estadoDirectos: EstadoSiguiendo,
    estadoSesion: EstadoSesion? = null,
): EstadoPantallaInicio {
    if (!filas.estaVacio) return EstadoPantallaInicio.CONTENIDO
    if (estadoSesion is EstadoSesion.Restaurando) return EstadoPantallaInicio.CARGANDO
    if (estadoSesion is EstadoSesion.SinConexion) return EstadoPantallaInicio.SIN_CONEXION
    if (estadoDirectos is EstadoSiguiendo.Cargando) return EstadoPantallaInicio.CARGANDO
    if (estadoSesion != null) {
        return when (estadoSesion) {
            is EstadoSesion.Conectado -> when (estadoDirectos) {
                is EstadoSiguiendo.SesionCaducada -> EstadoPantallaInicio.BIENVENIDA
                is EstadoSiguiendo.Error -> EstadoPantallaInicio.ERROR
                else -> EstadoPantallaInicio.VACIO_CON_SESION
            }

            EstadoSesion.Restaurando -> EstadoPantallaInicio.CARGANDO
            EstadoSesion.SinConexion -> EstadoPantallaInicio.SIN_CONEXION
            is EstadoSesion.SinSesion,
            is EstadoSesion.EsperandoAprobacion,
            EstadoSesion.PidiendoCodigo,
            is EstadoSesion.Error,
            -> EstadoPantallaInicio.BIENVENIDA
        }
    }
    return when (estadoDirectos) {
        EstadoSiguiendo.Cargando -> EstadoPantallaInicio.CARGANDO
        EstadoSiguiendo.SinSesion,
        EstadoSiguiendo.SesionCaducada,
        -> EstadoPantallaInicio.BIENVENIDA

        is EstadoSiguiendo.Error -> EstadoPantallaInicio.ERROR
        is EstadoSiguiendo.Listo -> EstadoPantallaInicio.VACIO_CON_SESION
    }
}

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
internal fun EstadoCargaInicio() {
    val dimensiones = LocalDimensionesPantalla.current
    val descripcion = stringResource(R.string.inicio_cargando_directos)
    Column(
        modifier = Modifier
            .fillMaxSize()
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
        Spacer(modifier = Modifier.height(12.dp))
        // Las tarjetas se cortan en el borde: se pintan unas pocas más de las que caben.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .wrapContentWidth(align = Alignment.Start, unbounded = true),
            horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
        ) {
            repeat(TARJETAS_ESQUELETO) { EsqueletoTarjetaDirecto() }
        }
    }
}

private const val TARJETAS_ESQUELETO = 6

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

@Composable
internal fun EstadoReintentarInicio(
    mensaje: String,
    focoBoton: FocusRequester,
    onReintentar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EstadoConAccion(
        iconoRes = R.drawable.ic_estado_aviso,
        titulo = mensaje,
        textoBoton = stringResource(R.string.sesion_reintentar),
        focoBoton = focoBoton,
        onClickBoton = onReintentar,
        modifier = modifier,
    )
}

@Composable
internal fun EstadoBienvenidaInicio(
    focoBoton: FocusRequester,
    onIniciarSesion: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val tamanoCirculo = (80f * dimensiones.escalaTitulos).dp.coerceIn(60.dp, 96.dp)
    val tamanoLogo = tamanoCirculo * 1.12f

    EstadoConAccion(
        titulo = stringResource(R.string.bienvenida_titulo),
        descripcion = stringResource(R.string.bienvenida_descripcion),
        textoBoton = stringResource(R.string.estado_iniciar_sesion),
        focoBoton = focoBoton,
        onClickBoton = onIniciarSesion,
        modifier = modifier,
        encabezado = {
            Box(
                modifier = Modifier
                    .size(tamanoCirculo)
                    .background(AcentoTenue, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(tamanoLogo),
                )
            }
        },
    )
}

@Preview(
    name = "Bienvenida 1080p",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewBienvenidaInicio1080p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            EstadoBienvenidaInicio(
                focoBoton = remember { FocusRequester() },
                onIniciarSesion = {},
            )
        }
    }
}

@Preview(
    name = "Bienvenida 720p fontScale 1.3",
    widthDp = 640,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewBienvenidaInicio720p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            EstadoBienvenidaInicio(
                focoBoton = remember { FocusRequester() },
                onIniciarSesion = {},
            )
        }
    }
}

@Preview(
    name = "Inicio vacío con sesión 1080p",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewEstadoVacioInicio1080p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            EstadoVacioInicio(
                focoBoton = remember { FocusRequester() },
                onExplorarDirectos = {},
            )
        }
    }
}

@Preview(
    name = "Inicio cargando 1080p",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewEstadoCargaInicio1080p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            EstadoCargaInicio()
        }
    }
}
