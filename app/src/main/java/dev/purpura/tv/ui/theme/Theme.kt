package dev.purpura.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Shapes
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

val PurpuraColorScheme = darkColorScheme(
    primary = AcentoPurpura,
    onPrimary = Color.White,
    secondary = AcentoPurpuraClaro,
    onSecondary = FondoOled,
    background = FondoOled,
    onBackground = TextoClaro,
    surface = FondoOled,
    onSurface = TextoClaro,
    surfaceVariant = SuperficieOscura,
    onSurfaceVariant = TextoSecundario,
    border = BordeFoco,
)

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
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = PurpuraColorScheme,
        typography = PurpuraTypography,
        shapes = Shapes(),
        content = content,
    )
}
