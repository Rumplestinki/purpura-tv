package dev.purpura.tv.ui.siguiendo

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.seguidos.EstadoSeguidos
import dev.purpura.tv.ui.comun.EstadoConAccion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.RellenoTarjeta
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoSecundario

/** Cuántas tarjetas de esqueleto lleva cada fila: de sobra para llenar la pantalla. */
private const val ESQUELETOS_POR_FILA = 8

/**
 * El contenido de una pestaña según el estado de su lista: esqueletos mientras carga, el [contenido]
 * cuando hay lista y, si no, una frase clara, «Reintentar» o «Iniciar sesión».
 *
 * [focoInicial] va al botón o a la frase vacía, para que el foco tenga adónde ir al entrar.
 */
@Composable
internal fun <T> ContenidoDeLista(
    estado: EstadoSeguidos<T>,
    textoVacio: String,
    focoInicial: FocusRequester,
    onReintentar: () -> Unit,
    onIrAAjustes: () -> Unit,
    esqueleto: @Composable () -> Unit,
    contenido: @Composable (EstadoSeguidos.Lista<T>) -> Unit,
) {
    when (estado) {
        EstadoSeguidos.Cargando -> esqueleto()
        is EstadoSeguidos.Lista<T> -> contenido(estado)
        EstadoSeguidos.Vacio -> MensajeVacio(texto = textoVacio, foco = focoInicial)
        is EstadoSeguidos.Error -> EstadoError(
            mensaje = estado.mensaje,
            foco = focoInicial,
            onReintentar = onReintentar,
        )
        EstadoSeguidos.SinSesion -> EstadoSesionCaducada(foco = focoInicial, onIrAAjustes = onIrAAjustes)
    }
}

@Composable
internal fun EstadoError(mensaje: String, foco: FocusRequester, onReintentar: () -> Unit) {
    EstadoConAccion(
        iconoRes = R.drawable.ic_estado_aviso,
        titulo = mensaje,
        textoBoton = stringResource(R.string.siguiendo_reintentar),
        focoBoton = foco,
        onClickBoton = onReintentar,
    )
}

@Composable
internal fun EstadoSesionCaducada(foco: FocusRequester, onIrAAjustes: () -> Unit) {
    EstadoConAccion(
        iconoRes = R.drawable.ic_estado_aviso,
        titulo = stringResource(R.string.estado_sesion_caducada_titulo),
        descripcion = stringResource(R.string.estado_sesion_caducada_descripcion),
        textoBoton = stringResource(R.string.estado_iniciar_sesion),
        focoBoton = foco,
        onClickBoton = onIrAAjustes,
    )
}

/** Quien no sigue a nadie: un mensaje con un botón que lo lleva a Explorar. */
@Composable
internal fun EstadoNoSiguesANadie(foco: FocusRequester, onIrAExplorar: () -> Unit) {
    EstadoConAccion(
        iconoRes = R.drawable.ic_nav_siguiendo,
        titulo = stringResource(R.string.siguiendo_no_sigues_titulo),
        descripcion = stringResource(R.string.siguiendo_no_sigues_descripcion),
        textoBoton = stringResource(R.string.siguiendo_no_sigues_boton),
        focoBoton = foco,
        onClickBoton = onIrAExplorar,
    )
}

/**
 * Una frase en el centro. Es enfocable (sin marco) para que el foco no se pierda hacia el menú al
 * entrar en una pestaña vacía; con «arriba» se llega a las pestañas.
 */
@Composable
internal fun MensajeVacio(texto: String, foco: FocusRequester, modifier: Modifier = Modifier) {
    val dimensiones = LocalDimensionesPantalla.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(foco)
            .focusable()
            .padding(horizontal = dimensiones.margenHorizontal, vertical = dimensiones.margenVertical),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = texto,
            style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
            color = TextoSecundario,
            textAlign = TextAlign.Center,
        )
    }
}

/** Filas de esqueletos con [tarjeta] repetida; no se desplazan ni toman el foco. */
@Composable
internal fun EsqueletoFilas(
    modifier: Modifier = Modifier,
    filas: Int = 2,
    tarjeta: @Composable () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val descripcion = stringResource(R.string.siguiendo_cargando_pestana)
    Column(
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = descripcion },
        verticalArrangement = Arrangement.spacedBy(dimensiones.espaciadoSecciones),
    ) {
        repeat(filas) {
            LazyRow(
                userScrollEnabled = false,
                contentPadding = PaddingValues(
                    horizontal = dimensiones.margenHorizontal - RellenoTarjeta,
                    vertical = 12.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
            ) {
                items(count = ESQUELETOS_POR_FILA) { tarjeta() }
            }
        }
    }
}

/** El círculo que gira de siempre: pantalla entera mientras llegan los directos y «cargando más». */
@Composable
internal fun IndicadorCarga(
    descripcion: String,
    modifier: Modifier = Modifier,
    tamano: Dp = 48.dp,
) {
    val transicion = rememberInfiniteTransition(label = "carga_siguiendo")
    val angulo by transicion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_000, easing = LinearEasing),
        ),
        label = "angulo_carga",
    )
    val colorPista = SuperficieOscura
    val colorAcento = AcentoPurpura
    Canvas(
        modifier = modifier
            .size(tamano)
            .semantics { contentDescription = descripcion },
    ) {
        val grosor = (tamano.toPx() / 12f).coerceAtLeast(2f)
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
