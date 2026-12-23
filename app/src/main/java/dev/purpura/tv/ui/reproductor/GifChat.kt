package dev.purpura.tv.ui.reproductor

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.gif.AnimatedImageDecoder
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Dimension
import coil3.size.Precision
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.datos.chat.MensajeChat
import dev.purpura.tv.datos.chat.Segmento

internal const val MAX_GIF_ANIMADOS = 2
private const val URL_BASE_GIF = "https://media.giphy.com/media"
private const val FACTOR_ALTO_GIF = 5.5f
private const val FACTOR_ALTO_GIF_SUPERPUESTO = 4f
private const val FACTOR_LINEA_DESCRIPCION = 1.3f
private const val LINEAS_DESCRIPCION = 3

internal fun urlGifQuieto(id: String): String = "$URL_BASE_GIF/$id/200w_s.gif"

internal fun urlGifAnimado(id: String): String = "$URL_BASE_GIF/$id/200w.webp"

/** El GIF que se dibuja debajo del texto. Twitch manda como mucho uno por mensaje. */
internal fun gifDelMensaje(mensaje: MensajeChat): Segmento.Gif? =
    mensaje.segmentos.firstNotNullOfOrNull { it as? Segmento.Gif }

/** Ids de los mensajes cuyo GIF se anima: los [maximo] más recientes de toda la lista. */
internal fun idsConGifAnimado(tramos: TramosChat, maximo: Int = MAX_GIF_ANIMADOS): Set<String> =
    (tramos.directos.asSequence() + tramos.anteriores.asSequence())
        .filter { it.aviso == null && gifDelMensaje(it) != null }
        .take(maximo)
        .map { it.id }
        .toSet()

/** El decodificador de animaciones del sistema existe desde Android 9. */
internal fun sePuedeAnimarGif(preferenciaActivada: Boolean, versionSdk: Int): Boolean =
    preferenciaActivada && versionSdk >= Build.VERSION_CODES.P

/** Alto del hueco según la letra; en el chat superpuesto es más bajo para tapar menos video. */
internal fun calcularAltoGif(tamanoFuente: TextUnit, conSombra: Boolean): TextUnit =
    tamanoFuente * (if (conSombra) FACTOR_ALTO_GIF_SUPERPUESTO else FACTOR_ALTO_GIF)

@Composable
internal fun recogerAnimarGif(contexto: Context): Boolean {
    if (LocalInspectionMode.current) return false
    val preferencia = remember(contexto) {
        (contexto.applicationContext as? PurpuraApp)?.preferenciaGifChat
    } ?: return false
    val animados by preferencia.animados.collectAsState()
    return sePuedeAnimarGif(animados, Build.VERSION.SDK_INT)
}

/**
 * GIF en un hueco de alto fijo, reservado antes de cargar para que el chat no salte. El quieto
 * se pide siempre y la animación se pone encima: así se ve algo antes y, al dejar de ser de los
 * más recientes, vuelve al quieto sin parpadeo.
 */
@Composable
internal fun GifChat(
    gif: Segmento.Gif,
    animar: Boolean,
    tamanoFuente: TextUnit,
    contexto: Context,
    conSombra: Boolean,
    modifier: Modifier = Modifier,
) {
    val densidad = LocalDensity.current
    val alto = with(densidad) { calcularAltoGif(tamanoFuente, conSombra).toDp() }
    val altoPx = with(densidad) { alto.roundToPx() }.coerceAtLeast(1)
    val quieto = remember(gif.id, altoPx, contexto) {
        peticionGif(contexto, urlGifQuieto(gif.id), altoPx).build()
    }
    val animado = remember(gif.id, altoPx, contexto, animar) {
        if (animar) peticionGifAnimado(contexto, gif.id, altoPx) else null
    }
    var falloQuieto by remember(quieto) { mutableStateOf(false) }
    var animadoListo by remember(animado) { mutableStateOf(false) }
    val textoLector = stringResource(R.string.chat_gif_lector, gif.descripcion)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(alto)
            .clearAndSetSemantics { contentDescription = textoLector },
    ) {
        if (falloQuieto && !animadoListo) {
            Text(
                text = gif.descripcion,
                style = if (conSombra) EstiloSombraChat else LocalTextStyle.current,
                fontSize = tamanoFuente,
                lineHeight = tamanoFuente * FACTOR_LINEA_DESCRIPCION,
                color = ColorMensajeTexto,
                maxLines = LINEAS_DESCRIPCION,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AsyncImage(
            model = quieto,
            contentDescription = null,
            onError = { falloQuieto = true },
            alignment = Alignment.TopStart,
            contentScale = ContentScale.Fit,
            // Con fondo transparente se verían los dos a la vez
            alpha = if (animadoListo) 0f else 1f,
            modifier = Modifier.fillMaxSize(),
        )
        if (animado != null) {
            AsyncImage(
                model = animado,
                contentDescription = null,
                onSuccess = { animadoListo = true },
                alignment = Alignment.TopStart,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** INEXACT: los de Giphy miden 200 px de ancho; agrandarlos al decodificar solo gastaría memoria. */
private fun peticionGif(contexto: Context, url: String, altoPx: Int): ImageRequest.Builder =
    ImageRequest.Builder(contexto)
        .data(url)
        .size(Dimension.Undefined, Dimension(altoPx))
        .precision(Precision.INEXACT)
        .crossfade(false)

/** El decodificador va solo en esta petición: en el cargador general animaría también los emotes. */
private fun peticionGifAnimado(contexto: Context, id: String, altoPx: Int): ImageRequest? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
    return peticionGif(contexto, urlGifAnimado(id), altoPx)
        .decoderFactory(AnimatedImageDecoder.Factory())
        .build()
}
