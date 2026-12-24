package dev.purpura.tv.ui.comun

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import dev.purpura.tv.ui.reproductor.AnchoChat
import dev.purpura.tv.ui.reproductor.LetraChat
import kotlin.math.floor

internal const val MARGEN_HORIZONTAL_MIN_DP = 16f
internal const val MARGEN_HORIZONTAL_MAX_DP = 48f
internal const val MARGEN_VERTICAL_MIN_DP = 16f
internal const val MARGEN_VERTICAL_MAX_DP = 36f
internal const val ANCHO_MENU_CERRADO_MIN_DP = 68f
internal const val ANCHO_MENU_CERRADO_MAX_DP = 80f
internal const val ANCHO_MENU_ABIERTO_MIN_DP = 176f
internal const val ANCHO_MENU_ABIERTO_MAX_DP = 240f
internal const val SEPARACION_TARJETAS_MIN_DP = 7f
internal const val SEPARACION_TARJETAS_MAX_DP = 9f
internal const val ANCHO_TARJETA_MIN_DP = 120f
internal const val ANCHO_TARJETA_MAX_DP = 280f
internal const val TAMANO_QR_MIN_DP = 120f
internal const val TAMANO_QR_MAX_DP = 300f
internal const val UMBRAL_ANCHO_COLUMNA_DP = 600f
internal const val ANCHO_PANEL_CHAT_CHICO_MIN_DP = 200f
internal const val ANCHO_PANEL_CHAT_CHICO_MAX_DP = 330f
internal const val ANCHO_PANEL_CHAT_MIN_DP = 260f
internal const val ANCHO_PANEL_CHAT_MAX_DP = 420f
internal const val ANCHO_PANEL_CHAT_GRANDE_MIN_DP = 330f
internal const val ANCHO_PANEL_CHAT_GRANDE_MAX_DP = 560f
internal const val TAMANO_TEXTO_CHAT_MIN_SP = 14f
internal const val TAMANO_TEXTO_CHAT_MAX_SP = 18f
internal const val ALTO_CARATULA_BUSQUEDA_MIN_DP = 104f
internal const val ALTO_CARATULA_BUSQUEDA_MAX_DP = 200f
internal const val TAMANO_AVATAR_INFO_DIRECTO_MIN_DP = 48f
internal const val TAMANO_AVATAR_INFO_DIRECTO_MAX_DP = 68f

@Immutable
data class DimensionesPantalla(
    val anchoPantalla: Dp,
    val altoPantalla: Dp,
    val anchoTarjeta: Dp,
    val separacionTarjetas: Dp,
    val margenHorizontal: Dp,
    val margenVertical: Dp,
    val tamanoQr: Dp,
    val escalaTitulos: Float,
    val ajustesEnColumna: Boolean,
    val anchoMenuCerrado: Dp,
    val anchoMenuAbierto: Dp,
    val espaciadoSecciones: Dp,
    val paddingPanel: Dp,
    val altoScrimSuperior: Dp,
    val altoScrimInferior: Dp,
    val anchoMinSelectorCalidad: Dp,
    val anchoMaxSelectorCalidad: Dp,
    val altoMaxSelectorCalidad: Dp,
    val anchoPanelChat: Dp,
    val tamanoTextoChat: TextUnit,
    val altoCaratulaBusqueda: Dp,
    val tamanoAvatarInfoDirecto: Dp,
) {
    val anchoDisponibleFila: Dp
        get() = (anchoPantalla - anchoMenuCerrado - margenHorizontal).coerceAtLeast(160.dp)

    val anchoCategoriaBusqueda: Dp
        get() = altoCaratulaBusqueda * 0.75f
}

fun calcularDimensionesPantalla(
    ancho: Dp,
    alto: Dp,
): DimensionesPantalla {
    val anchoF = ancho.value.coerceAtLeast(240f)
    val altoF = alto.value.coerceAtLeast(240f)

    val margenHorizontal = (anchoF * 0.05f).coerceIn(MARGEN_HORIZONTAL_MIN_DP, MARGEN_HORIZONTAL_MAX_DP)
    val margenVertical = (altoF * 0.05f).coerceIn(MARGEN_VERTICAL_MIN_DP, MARGEN_VERTICAL_MAX_DP)

    val anchoMenuCerrado = (anchoF * 0.075f).coerceIn(ANCHO_MENU_CERRADO_MIN_DP, ANCHO_MENU_CERRADO_MAX_DP)
    val anchoMenuAbierto = (anchoF * 0.22f).coerceIn(ANCHO_MENU_ABIERTO_MIN_DP, ANCHO_MENU_ABIERTO_MAX_DP)

    // Lo justo para que el marco de la tarjeta enfocada (borde y aumento) no toque a la vecina;
    // `TarjetaTwitch` ya suma su relleno interior entre miniatura y miniatura.
    val separacionTarjetas = (anchoF * 0.0067f).coerceIn(SEPARACION_TARJETAS_MIN_DP, SEPARACION_TARJETAS_MAX_DP)
    val anchoDisponibleFila = (anchoF - anchoMenuCerrado - margenHorizontal).coerceAtLeast(160f)

    val esTelefonoVertical = anchoF < altoF && anchoF < UMBRAL_ANCHO_COLUMNA_DP
    val tarjetasObjetivo = if (esTelefonoVertical) {
        1.75f
    } else {
        val progreso = ((anchoF - 640f) / (1280f - 640f)).coerceIn(0f, 1f)
        val base = 3.65f + progreso * (5.35f - 3.65f)
        asegurarTarjetaParcial(base)
    }
    val tarjetasEnteras = floor(tarjetasObjetivo)
    val anchoTarjeta = ((anchoDisponibleFila - tarjetasEnteras * separacionTarjetas) / tarjetasObjetivo)
        .coerceIn(ANCHO_TARJETA_MIN_DP, ANCHO_TARJETA_MAX_DP)

    val paddingPanel = (minOf(anchoF, altoF) * 0.055f).coerceIn(16f, 36f)
    val anchoInteriorPanel = (anchoF - anchoMenuCerrado - margenHorizontal * 2f - paddingPanel * 2f)
        .coerceAtLeast(120f)
    val tamanoQr = minOf(altoF * 0.42f, anchoInteriorPanel * 0.8f)
        .coerceIn(TAMANO_QR_MIN_DP, TAMANO_QR_MAX_DP)

    val escalaTitulos = (anchoF / 960f).coerceIn(0.8f, 1.25f)
    val ajustesEnColumna = anchoF < altoF || anchoF < UMBRAL_ANCHO_COLUMNA_DP

    val espaciadoSecciones = (altoF * 0.03f).coerceIn(12f, 28f)
    val altoScrimSuperior = (altoF * 0.25f).coerceIn(96f, 180f)
    val altoScrimInferior = (altoF * 0.32f).coerceIn(120f, 220f)
    val anchoMaxDisponibleSelector = (anchoF - margenHorizontal * 2f).coerceAtLeast(180f)
    val anchoMinSelectorCalidad = (anchoF * 0.24f)
        .coerceIn(180f, 280f)
        .coerceAtMost(anchoMaxDisponibleSelector)
    val anchoMaxSelectorCalidad = (anchoF * 0.36f)
        .coerceIn(240f, 380f)
        .coerceAtMost(anchoMaxDisponibleSelector)
        .coerceAtLeast(anchoMinSelectorCalidad)
    val altoMaxSelectorCalidad = (altoF * 0.56f).coerceIn(160f, 420f)
    val anchoPanelChat = calcularAnchoPanelChat(anchoF.dp, AnchoChat.MEDIANO).value
    val progresoChat = ((anchoF - 640f) / (1280f - 640f)).coerceIn(0f, 1f)
    val tamanoTextoChat = (
        TAMANO_TEXTO_CHAT_MIN_SP +
            progresoChat * (TAMANO_TEXTO_CHAT_MAX_SP - TAMANO_TEXTO_CHAT_MIN_SP)
        ).coerceIn(TAMANO_TEXTO_CHAT_MIN_SP, TAMANO_TEXTO_CHAT_MAX_SP)
    val altoDisponibleBusqueda = (altoF - margenVertical * 2f - 52f).coerceAtLeast(180f)
    val altoCaratulaBusqueda = (altoDisponibleBusqueda * 0.38f)
        .coerceIn(ALTO_CARATULA_BUSQUEDA_MIN_DP, ALTO_CARATULA_BUSQUEDA_MAX_DP)
    val tamanoAvatarInfoDirecto = (58f * escalaTitulos)
        .coerceIn(TAMANO_AVATAR_INFO_DIRECTO_MIN_DP, TAMANO_AVATAR_INFO_DIRECTO_MAX_DP)

    return DimensionesPantalla(
        anchoPantalla = anchoF.dp,
        altoPantalla = altoF.dp,
        anchoTarjeta = anchoTarjeta.dp,
        separacionTarjetas = separacionTarjetas.dp,
        margenHorizontal = margenHorizontal.dp,
        margenVertical = margenVertical.dp,
        tamanoQr = tamanoQr.dp,
        escalaTitulos = escalaTitulos,
        ajustesEnColumna = ajustesEnColumna,
        anchoMenuCerrado = anchoMenuCerrado.dp,
        anchoMenuAbierto = anchoMenuAbierto.dp,
        espaciadoSecciones = espaciadoSecciones.dp,
        paddingPanel = paddingPanel.dp,
        altoScrimSuperior = altoScrimSuperior.dp,
        altoScrimInferior = altoScrimInferior.dp,
        anchoMinSelectorCalidad = anchoMinSelectorCalidad.dp,
        anchoMaxSelectorCalidad = anchoMaxSelectorCalidad.dp,
        altoMaxSelectorCalidad = altoMaxSelectorCalidad.dp,
        anchoPanelChat = anchoPanelChat.dp,
        tamanoTextoChat = tamanoTextoChat.sp,
        altoCaratulaBusqueda = altoCaratulaBusqueda.dp,
        tamanoAvatarInfoDirecto = tamanoAvatarInfoDirecto.dp,
    )
}

fun calcularAnchoPanelChat(
    anchoPantalla: Dp,
    anchoChat: AnchoChat = AnchoChat.MEDIANO,
): Dp {
    val anchoF = anchoPantalla.value.coerceAtLeast(240f)
    val (minDp, maxDp) = when (anchoChat) {
        AnchoChat.CHICO -> ANCHO_PANEL_CHAT_CHICO_MIN_DP to ANCHO_PANEL_CHAT_CHICO_MAX_DP
        AnchoChat.MEDIANO -> ANCHO_PANEL_CHAT_MIN_DP to ANCHO_PANEL_CHAT_MAX_DP
        AnchoChat.GRANDE -> ANCHO_PANEL_CHAT_GRANDE_MIN_DP to ANCHO_PANEL_CHAT_GRANDE_MAX_DP
    }
    val deseado = (anchoF * anchoChat.fraccionPantalla).coerceIn(minDp, maxDp)
    val maximoPermitido = anchoF * 0.5f
    return minOf(deseado, maximoPermitido).dp
}

fun calcularTamanoTextoChat(
    tamanoBase: TextUnit,
    letraChat: LetraChat = LetraChat.MEDIANA,
): TextUnit = if (letraChat.factorEscala == 1f) {
    tamanoBase
} else {
    tamanoBase * letraChat.factorEscala
}

fun calcularTarjetasVisibles(
    anchoDisponible: Dp,
    anchoTarjeta: Dp,
    separacion: Dp,
): Float {
    val disponible = anchoDisponible.value
    val tarjeta = anchoTarjeta.value
    val sep = separacion.value
    if (disponible <= 0f || tarjeta <= 0f) return 0f
    val paso = tarjeta + sep
    val completas = floor(disponible / paso)
    val restante = disponible - completas * paso
    val fraccion = (restante / tarjeta).coerceIn(0f, 1f)
    return completas + fraccion
}

private fun asegurarTarjetaParcial(valor: Float): Float {
    val entero = floor(valor)
    val fraccion = valor - entero
    return when {
        fraccion < 0.30f -> entero + 0.35f
        fraccion > 0.70f -> entero + 0.65f
        else -> valor
    }
}

fun TextStyle.escalar(escala: Float): TextStyle {
    if (escala == 1f) return this
    return copy(
        fontSize = if (fontSize.isSpecified) fontSize * escala else fontSize,
        lineHeight = if (lineHeight.isSpecified) lineHeight * escala else lineHeight,
    )
}

val LocalDimensionesPantalla = compositionLocalOf {
    calcularDimensionesPantalla(ancho = 960.dp, alto = 540.dp)
}

@Composable
fun rememberDimensionesPantalla(): DimensionesPantalla {
    val configuracion = LocalConfiguration.current
    val ancho = configuracion.screenWidthDp.dp
    val alto = configuracion.screenHeightDp.dp
    return remember(ancho, alto) {
        calcularDimensionesPantalla(ancho = ancho, alto = alto)
    }
}

/** Convierte el tamaño de la pantalla en píxeles y la densidad a dp y calcula las medidas. */
internal fun calcularDimensionesDesdePixeles(
    anchoPx: Int,
    altoPx: Int,
    densidad: Float,
): DimensionesPantalla {
    val factor = densidad.coerceAtLeast(0.1f)
    return calcularDimensionesPantalla(
        ancho = (anchoPx / factor).dp,
        alto = (altoPx / factor).dp,
    )
}

@Composable
fun ProveedorDimensionesPantalla(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val densidad = LocalDensity.current.density
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Al cambiar la densidad los píxeles son los mismos pero los dp no: se recalcula con
        // píxeles y densidad como claves, no con maxWidth/maxHeight.
        val anchoPx = constraints.maxWidth
        val altoPx = constraints.maxHeight
        val dimensiones = remember(anchoPx, altoPx, densidad) {
            calcularDimensionesDesdePixeles(anchoPx = anchoPx, altoPx = altoPx, densidad = densidad)
        }
        CompositionLocalProvider(
            LocalDimensionesPantalla provides dimensiones,
            content = content,
        )
    }
}
