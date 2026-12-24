package dev.purpura.tv.ui.comun

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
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
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(RellenoTarjeta)) {
            contenido()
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
