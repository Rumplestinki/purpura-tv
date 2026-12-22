package dev.purpura.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ColorScheme
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Shapes
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

fun crearColorScheme(paleta: PaletaApariencia): ColorScheme = darkColorScheme(
    primary = paleta.acento,
    onPrimary = paleta.textoSobreAcento,
    secondary = paleta.acentoClaro,
    onSecondary = paleta.fondo,
    background = paleta.fondo,
    onBackground = paleta.textoClaro,
    surface = paleta.fondo,
    onSurface = paleta.textoClaro,
    surfaceVariant = paleta.superficie,
    onSurfaceVariant = paleta.textoSecundario,
    border = paleta.bordeFoco,
)

val PurpuraColorScheme = crearColorScheme(PaletaPorDefecto)

private val PurpuraTypography = Typography(
    displayMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 52.sp,
    ),
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
)

@Composable
fun PurpuraTvTheme(
    apariencia: EstadoApariencia? = null,
    content: @Composable () -> Unit,
) {
    val aparienciaActual = when {
        apariencia != null -> apariencia
        LocalInspectionMode.current -> EstadoApariencia()
        else -> {
            val contexto = LocalContext.current
            val almacen = remember(contexto) { AlmacenApariencia.obtener(contexto) }
            val estado by almacen.apariencia.collectAsState()
            estado
        }
    }
    val paleta = remember(aparienciaActual) {
        calcularPaletaApariencia(
            acento = aparienciaActual.acento,
            fondoNegroOled = aparienciaActual.fondoNegroOled,
        )
    }
    val colorScheme = remember(paleta) { crearColorScheme(paleta) }

    CompositionLocalProvider(LocalPaletaApariencia provides paleta) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PurpuraTypography,
            shapes = Shapes(),
            content = content,
        )
    }
}
