package dev.purpura.tv.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class AcentoApp(
    val valorPreferencia: String,
    val color: Color,
) {
    VIOLETA("violeta", Color(0xFF9146FF)),
    AZUL("azul", Color(0xFF3B82F6)),
    TURQUESA("turquesa", Color(0xFF14B8A6)),
    VERDE("verde", Color(0xFF22C55E)),
    NARANJA("naranja", Color(0xFFF97316)),
    ROSA("rosa", Color(0xFFEC4899)),
    ;

    companion object {
        fun desdeValor(valor: String?): AcentoApp =
            entries.firstOrNull { it.valorPreferencia == valor } ?: VIOLETA
    }
}

@Immutable
data class PaletaApariencia(
    val acento: Color,
    val acentoClaro: Color,
    val acentoTenue: Color,
    val textoSobreAcento: Color,
    val fondo: Color,
    val superficie: Color,
    val textoClaro: Color = TextoClaro,
    val textoSecundario: Color = TextoSecundario,
    val bordeFoco: Color = BordeFoco,
)

private val AcentoVioletaClaroExacto = Color(0xFFA970FF)
private val FondoNegroPuro = Color(0xFF000000)
private val SuperficieNegroPuro = Color(0xFF121212)
private val FondoOscuroSuave = Color(0xFF0B0B10)
private val SuperficieOscuraSuave = Color(0xFF191922)

private const val FRACCION_MEZCLA_CLARO = 0.35f
private const val FRACCION_MEZCLA_TENUE = 0.24f

val PaletaPorDefecto: PaletaApariencia = calcularPaletaApariencia(
    acento = AcentoApp.VIOLETA,
    fondoNegroOled = true,
)

fun calcularPaletaApariencia(
    acento: AcentoApp,
    fondoNegroOled: Boolean,
): PaletaApariencia {
    val fondo = if (fondoNegroOled) FondoNegroPuro else FondoOscuroSuave
    val superficie = if (fondoNegroOled) SuperficieNegroPuro else SuperficieOscuraSuave
    val colorAcento = acento.color
    val acentoClaro = if (acento == AcentoApp.VIOLETA) {
        AcentoVioletaClaroExacto
    } else {
        mezclarSrgb(colorAcento, Color.White, FRACCION_MEZCLA_CLARO)
    }
    val acentoTenue = mezclarSrgb(fondo, colorAcento, FRACCION_MEZCLA_TENUE)
    val textoSobreAcento = elegirTextoSobreAcento(colorAcento)

    return PaletaApariencia(
        acento = colorAcento,
        acentoClaro = acentoClaro,
        acentoTenue = acentoTenue,
        textoSobreAcento = textoSobreAcento,
        fondo = fondo,
        superficie = superficie,
    )
}

/** Blanco o negro, el que más contraste: siempre hay uno que llega a 4,5. */
fun elegirTextoSobreAcento(colorAcento: Color): Color =
    if (contrasteWcag(Color.White, colorAcento) >= contrasteWcag(Color.Black, colorAcento)) {
        Color.White
    } else {
        Color.Black
    }

fun contrasteWcag(primero: Color, segundo: Color): Double {
    val lum1 = luminanciaRelativa(primero)
    val lum2 = luminanciaRelativa(segundo)
    val mayor = max(lum1, lum2)
    val menor = min(lum1, lum2)
    return (mayor + 0.05) / (menor + 0.05)
}

private fun luminanciaRelativa(color: Color): Double {
    val r = canalLineal(color.red.toDouble())
    val g = canalLineal(color.green.toDouble())
    val b = canalLineal(color.blue.toDouble())
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

private fun canalLineal(canal: Double): Double =
    if (canal <= 0.03928) {
        canal / 12.92
    } else {
        ((canal + 0.055) / 1.055).pow(2.4)
    }

internal fun mezclarSrgb(origen: Color, destino: Color, fraccion: Float): Color {
    val t = fraccion.coerceIn(0f, 1f)
    return Color(
        red = origen.red + (destino.red - origen.red) * t,
        green = origen.green + (destino.green - origen.green) * t,
        blue = origen.blue + (destino.blue - origen.blue) * t,
        alpha = origen.alpha + (destino.alpha - origen.alpha) * t,
    )
}
