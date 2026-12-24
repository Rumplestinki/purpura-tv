package dev.purpura.tv.ui.comun

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import android.provider.Settings
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro

/** Piezas comunes de las tarjetas con aire de Twitch: sin recuadro de fondo salvo con el foco. */
internal val FormaTarjeta = RoundedCornerShape(10.dp)
internal val FormaMiniatura = RoundedCornerShape(6.dp)
internal val RellenoTarjeta = 6.dp
internal val SeparacionLineasTarjeta = 2.dp
internal const val ESCALA_FOCO_TARJETA = 1.05f
internal val GrosorFocoTarjeta = 3.dp
internal val GrisCategoria = Color(0xFF9A9AA6)

private val FormaRotulo = RoundedCornerShape(3.dp)
private val FondoRotulo = Color(0xCC000000)
private const val TEXTO_MINIMO_SP = 11f
private const val INTERLINEADO = 1.3f
private val PaddingVerticalEtiqueta = 2.dp

private val SinPaddingFuente = PlatformTextStyle(includeFontPadding = false)
private val AltoLineaFijo = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
    mode = LineHeightStyle.Mode.Fixed,
)

/** Estilos y alturas de cada línea; fijos, así la tarjeta mide siempre lo mismo. */
@Immutable
internal class EstilosTarjeta(
    val titulo: TextStyle,
    val canal: TextStyle,
    val categoria: TextStyle,
    val etiqueta: TextStyle,
    val altoTitulo: Dp,
    val altoCanal: Dp,
    val altoCategoria: Dp,
    val altoEtiquetas: Dp,
)

@Composable
internal fun rememberEstilosTarjeta(): EstilosTarjeta {
    val escala = LocalDimensionesPantalla.current.escalaTitulos
    val densidad = LocalDensity.current
    return remember(escala, densidad) { crearEstilosTarjeta(escala, densidad) }
}

private fun crearEstilosTarjeta(escalaTitulos: Float, densidad: Density): EstilosTarjeta {
    val escala = escalaTitulos.coerceIn(0.9f, 1.2f)
    fun estilo(base: Float, peso: FontWeight): TextStyle {
        val tamano = (base * escala).coerceAtLeast(TEXTO_MINIMO_SP)
        return TextStyle(
            fontSize = tamano.sp,
            lineHeight = (tamano * INTERLINEADO).sp,
            fontWeight = peso,
            platformStyle = SinPaddingFuente,
            lineHeightStyle = AltoLineaFijo,
        )
    }
    val titulo = estilo(14f, FontWeight.Bold)
    val canal = estilo(12.5f, FontWeight.Normal)
    val categoria = estilo(12f, FontWeight.Normal)
    val etiqueta = estilo(11f, FontWeight.Medium)
    return with(densidad) {
        EstilosTarjeta(
            titulo = titulo,
            canal = canal,
            categoria = categoria,
            etiqueta = etiqueta,
            altoTitulo = titulo.lineHeight.toDp(),
            altoCanal = canal.lineHeight.toDp(),
            altoCategoria = categoria.lineHeight.toDp(),
            altoEtiquetas = etiqueta.lineHeight.toDp() + PaddingVerticalEtiqueta * 2,
        )
    }
}

/**
 * Tarjeta enfocable: transparente en reposo; con el foco, borde morado, fondo suave y un poco más
 * grande. El relleno interior deja el borde fuera del texto y de la miniatura.
 *
 * Mide [ancho] salvo que [modifier] ya fije otro (`width`, `fillMaxWidth`, `tarjetaEnRejilla`).
 */
@Composable
internal fun TarjetaTwitch(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    ancho: Dp = LocalDimensionesPantalla.current.anchoTarjeta,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val fuenteInteraccion = remember { MutableInteractionSource() }
    // Solo se pasa el `State`, no su valor: leerlo aquí recompondría toda la tarjeta con cada foco.
    val enfocada = fuenteInteraccion.collectIsFocusedAsState()
    CompositionLocalProvider(LocalTarjetaEnfocada provides enfocada) {
        Card(
            onClick = onClick,
            onLongClick = null,
            modifier = modifier.width(ancho),
            shape = CardDefaults.shape(shape = FormaTarjeta),
            colors = CardDefaults.colors(
                containerColor = Color.Transparent,
                focusedContainerColor = SuperficieOscura,
            ),
            scale = CardDefaults.scale(focusedScale = ESCALA_FOCO_TARJETA),
            border = CardDefaults.border(
                focusedBorder = Border(
                    border = BorderStroke(GrosorFocoTarjeta, AcentoPurpura),
                    shape = FormaTarjeta,
                ),
            ),
            interactionSource = fuenteInteraccion,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(RellenoTarjeta)) {
                contenido()
            }
        }
    }
}

private const val PROPORCION_AVATAR = 0.2f

/** Tamaño de la foto del canal según el ancho de la tarjeta. */
internal fun avatarTarjeta(anchoTarjeta: Dp): Dp = (anchoTarjeta * PROPORCION_AVATAR).coerceIn(32.dp, 48.dp)

/** Texto sobre una esquina de la miniatura: «EN VIVO», duración, espectadores… */
@Composable
internal fun RotuloMiniatura(
    texto: String,
    modifier: Modifier = Modifier,
    fondo: Color = FondoRotulo,
    colorTexto: Color = TextoClaro,
    peso: FontWeight = FontWeight.Medium,
) {
    val tamanoTexto = rememberEstilosTarjeta().etiqueta.fontSize
    Text(
        text = texto,
        modifier = modifier
            .background(fondo, FormaRotulo)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        color = colorTexto,
        fontSize = tamanoTexto,
        lineHeight = tamanoTexto * 1.2f,
        fontWeight = peso,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Línea de texto de alto fijo; vacía, conserva su hueco. */
@Composable
internal fun LineaTarjeta(texto: String, color: Color, estilo: TextStyle, alto: Dp) {
    Text(
        text = texto,
        color = color,
        style = estilo,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.height(alto),
    )
}

private object NuncaEnfocada : State<Boolean> {
    override val value: Boolean = false
}

/** Si la tarjeta que contiene al componente tiene el foco; fuera de una tarjeta, nunca. */
private val LocalTarjetaEnfocada = staticCompositionLocalOf<State<Boolean>> { NuncaEnfocada }

internal const val ESPERA_TITULO_MS = 1000L
internal const val VUELTAS_TITULO = 2
private const val MARGEN_FIN_TITULO_MS = 300L
private const val VELOCIDAD_TITULO_DP_POR_SEG = 40
private const val ESPACIO_TITULO_DP = 32

/** Sin animaciones en el sistema (escala 0, o ajuste raro negativo) el título no se desliza. */
internal fun animacionesActivas(escala: Float): Boolean = escala > 0f

/** Cuánto dura todo el desplazamiento: cada vuelta recorre el texto más el hueco, y hace una pausa. */
internal fun duracionDesplazamientoMs(
    anchoTextoPx: Float,
    espacioPx: Float,
    velocidadPxPorSeg: Float,
    vueltas: Int,
    pausaMs: Long,
): Long {
    if (velocidadPxPorSeg <= 0f || vueltas <= 0) return 0L
    val recorridoMs = ((anchoTextoPx + espacioPx) / velocidadPxPorSeg * 1000f).toLong()
    return vueltas * (recorridoMs + pausaMs) + MARGEN_FIN_TITULO_MS
}

/** Solo se desliza un título que no cabe, con foco y con las animaciones del sistema encendidas. */
internal fun debeDesplazarTitulo(enfocada: Boolean, desborda: Boolean, animaciones: Boolean): Boolean =
    enfocada && desborda && animaciones

/** Lo último que midió el texto sin desplazar: si se cortó y cuánto ancho tenía el hueco. */
private class DesbordeTitulo {
    var desborda = false
    var anchoHuecoPx = 0
}

/** El texto en una sola línea no cabe si supera el ancho del hueco (con redondeo de un píxel). */
internal fun textoNoCabe(anchoTextoPx: Float, anchoHuecoPx: Float): Boolean =
    anchoHuecoPx > 0f && anchoTextoPx > anchoHuecoPx + 1f

private fun escalaAnimacionesSistema(contexto: android.content.Context): Float =
    Settings.Global.getFloat(contexto.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)

/**
 * Título de una tarjeta: una línea con puntos suspensivos; si la tarjeta tiene el foco y no cabe,
 * espera [ESPERA_TITULO_MS], se desliza [VUELTAS_TITULO] veces y se queda quieto en el principio.
 *
 * Solo este componente lee el foco, así que al moverlo se recomponen los dos títulos implicados y nada más.
 */
@Composable
internal fun TituloTarjeta(texto: String, color: Color, estilo: TextStyle, alto: Dp) {
    val enfocada by LocalTarjetaEnfocada.current
    var desplazando by remember(texto) { mutableStateOf(false) }
    val desborde = remember(texto) { DesbordeTitulo() }
    val contexto = LocalContext.current
    val densidad = LocalDensity.current
    val medidor = rememberTextMeasurer()

    LaunchedEffect(enfocada, texto, estilo) {
        desplazando = false
        if (!enfocada) return@LaunchedEffect
        delay(ESPERA_TITULO_MS)
        val animaciones = animacionesActivas(escalaAnimacionesSistema(contexto))
        if (!animaciones || !desborde.desborda) return@LaunchedEffect
        val anchoTexto = medidor.measure(texto, estilo, softWrap = false, maxLines = 1).size.width
        val cabe = !textoNoCabe(anchoTexto.toFloat(), desborde.anchoHuecoPx.toFloat())
        if (!debeDesplazarTitulo(enfocada = true, desborda = !cabe, animaciones = animaciones)) {
            return@LaunchedEffect
        }
        val duracion = with(densidad) {
            duracionDesplazamientoMs(
                anchoTextoPx = anchoTexto.toFloat(),
                espacioPx = ESPACIO_TITULO_DP.dp.toPx(),
                velocidadPxPorSeg = VELOCIDAD_TITULO_DP_POR_SEG.dp.toPx(),
                vueltas = VUELTAS_TITULO,
                pausaMs = ESPERA_TITULO_MS,
            )
        }
        desplazando = true
        delay(duracion)
        desplazando = false
    }

    val desplazamiento = if (enfocada && desplazando) {
        Modifier.basicMarquee(
            iterations = VUELTAS_TITULO,
            initialDelayMillis = 0,
            repeatDelayMillis = ESPERA_TITULO_MS.toInt(),
            spacing = MarqueeSpacing(ESPACIO_TITULO_DP.dp),
            velocity = VELOCIDAD_TITULO_DP_POR_SEG.dp,
        )
    } else {
        Modifier
    }
    Text(
        text = texto,
        color = color,
        style = estilo,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = {
            if (!desplazando) {
                // Con una línea y puntos suspensivos el ancho no se pasa: lo que se corta es el alto.
                desborde.desborda = it.hasVisualOverflow
                desborde.anchoHuecoPx = it.size.width
            }
        },
        modifier = Modifier.height(alto).then(desplazamiento),
    )
}
