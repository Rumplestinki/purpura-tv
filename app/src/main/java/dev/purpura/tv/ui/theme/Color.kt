package dev.purpura.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val TextoClaro = Color(0xFFF5F5F7)
val TextoSecundario = Color(0xFFB3B3BD)
val BordeFoco = Color(0xFFFFFFFF)

val LocalPaletaApariencia = staticCompositionLocalOf { PaletaPorDefecto }

val FondoOled: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalPaletaApariencia.current.fondo

val SuperficieOscura: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalPaletaApariencia.current.superficie

val AcentoPurpura: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalPaletaApariencia.current.acento

val AcentoPurpuraClaro: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalPaletaApariencia.current.acentoClaro

val AcentoTenue: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalPaletaApariencia.current.acentoTenue

val TextoSobreAcento: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalPaletaApariencia.current.textoSobreAcento
