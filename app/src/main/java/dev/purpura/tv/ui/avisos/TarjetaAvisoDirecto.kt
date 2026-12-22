package dev.purpura.tv.ui.avisos

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.datos.avisos.AvisoDirecto
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.obtenerIniciales
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private const val DURACION_ANIMACION_MS = 250
private const val FRACCION_ANCHO_MAXIMO = 0.32f
private const val ALFA_FONDO_TARJETA = 0.94f
private val DESPLAZAMIENTO_ENTRADA = 20.dp
private val FORMA_TARJETA = RoundedCornerShape(12.dp)
private val FORMA_MINIATURA = RoundedCornerShape(8.dp)

@Composable
fun TarjetaAvisoDirecto(
    aviso: AvisoDirecto?,
    modifier: Modifier = Modifier,
) {
    val enPreview = LocalInspectionMode.current
    var avisoMostrado by remember { mutableStateOf(aviso) }
    val progreso = remember { Animatable(if (enPreview && aviso != null) 1f else 0f) }

    LaunchedEffect(aviso) {
        if (aviso != null) {
            avisoMostrado = aviso
            progreso.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = DURACION_ANIMACION_MS,
                    easing = FastOutSlowInEasing,
                ),
            )
        } else if (avisoMostrado != null) {
            progreso.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = DURACION_ANIMACION_MS,
                    easing = FastOutSlowInEasing,
                ),
            )
            avisoMostrado = null
        }
    }

    val actual = avisoMostrado ?: return
    val dimensiones = LocalDimensionesPantalla.current
    val densidad = LocalDensity.current
    val desplazamientoPx = with(densidad) { DESPLAZAMIENTO_ENTRADA.toPx() }
    val escala = dimensiones.escalaTitulos
    val anchoMaximo = dimensiones.anchoPantalla * FRACCION_ANCHO_MAXIMO
    val anchoMiniatura = (anchoMaximo * 0.28f).coerceIn(56.dp, 96.dp)
    val paddingHorizontal = (12f * escala).coerceIn(10f, 16f).dp
    val paddingVertical = (10f * escala).coerceIn(8f, 14f).dp
    val separacion = (10f * escala).coerceIn(8f, 14f).dp

    val textoEncabezado = if (actual.otros > 0) {
        pluralStringResource(
            id = R.plurals.aviso_directo_en_vivo_varios,
            count = actual.otros,
            actual.directo.nombreVisible,
            actual.otros,
        )
    } else {
        stringResource(
            id = R.string.aviso_directo_en_vivo,
            actual.directo.nombreVisible,
        )
    }

    val encabezadoConNegrita = remember(textoEncabezado, actual.directo.nombreVisible) {
        buildAnnotatedString {
            append(textoEncabezado)
            val inicio = textoEncabezado.indexOf(actual.directo.nombreVisible)
            if (inicio >= 0 && actual.directo.nombreVisible.isNotEmpty()) {
                addStyle(
                    style = SpanStyle(fontWeight = FontWeight.Bold),
                    start = inicio,
                    end = inicio + actual.directo.nombreVisible.length,
                )
            }
        }
    }

    val textoAyuda = stringResource(id = R.string.aviso_directo_ayuda_ok)
    val urlMiniatura = actual.directo.miniaturaUrl?.takeIf { it.isNotBlank() }
    val iniciales = remember(actual.directo.nombreVisible) {
        obtenerIniciales(actual.directo.nombreVisible)
    }
    val fondoTarjeta = FondoOled.copy(alpha = ALFA_FONDO_TARJETA)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(modifier)
            .focusProperties { canFocus = false }
            .padding(
                top = dimensiones.margenVertical,
                end = dimensiones.margenHorizontal,
            ),
        contentAlignment = Alignment.TopEnd,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = anchoMaximo)
                .graphicsLayer {
                    val p = progreso.value
                    alpha = p
                    translationX = (1f - p) * desplazamientoPx
                }
                .focusProperties { canFocus = false }
                .semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                }
                .clip(FORMA_TARJETA)
                .background(color = fondoTarjeta, shape = FORMA_TARJETA)
                .border(width = 1.5.dp, color = AcentoPurpura, shape = FORMA_TARJETA)
                .padding(horizontal = paddingHorizontal, vertical = paddingVertical),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(separacion),
        ) {
            Box(
                modifier = Modifier
                    .width(anchoMiniatura)
                    .aspectRatio(16f / 9f)
                    .clip(FORMA_MINIATURA)
                    .background(SuperficieOscura),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size((anchoMiniatura * 0.42f).coerceIn(22.dp, 36.dp))
                        .background(AcentoTenue, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = iniciales,
                        color = AcentoPurpuraClaro,
                        fontSize = (11f * escala).coerceIn(9f, 14f).sp,
                        lineHeight = (13f * escala).coerceIn(11f, 16f).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                if (urlMiniatura != null) {
                    AsyncImage(
                        model = urlMiniatura,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = encabezadoConNegrita,
                    color = TextoClaro,
                    fontSize = (15f * escala).coerceIn(12f, 18f).sp,
                    lineHeight = (19f * escala).coerceIn(15f, 22f).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (actual.directo.titulo.isNotBlank()) {
                    Text(
                        text = actual.directo.titulo,
                        color = TextoSecundario,
                        fontSize = (13f * escala).coerceIn(11f, 16f).sp,
                        lineHeight = (17f * escala).coerceIn(14f, 20f).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = textoAyuda,
                    color = AcentoPurpuraClaro,
                    fontSize = (12f * escala).coerceIn(10f, 15f).sp,
                    lineHeight = (15f * escala).coerceIn(13f, 18f).sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Preview(
    name = "Aviso de un canal",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF14141A,
)
@Composable
private fun PreviewTarjetaAvisoDirectoUnCanal() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            TarjetaAvisoDirecto(
                aviso = AvisoDirecto(
                    directo = Directo(
                        login = "midudev",
                        nombreVisible = "midudev",
                        titulo = "Programando en vivo novedades de Kotlin y Android TV",
                        categoria = "Desarrollo de software",
                        espectadores = 4_200,
                        miniaturaUrl = null,
                    ),
                    otros = 0,
                ),
            )
        }
    }
}

@Preview(
    name = "Aviso de varios canales",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF14141A,
)
@Composable
private fun PreviewTarjetaAvisoDirectoVariosCanales() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            TarjetaAvisoDirecto(
                aviso = AvisoDirecto(
                    directo = Directo(
                        login = "ibai",
                        nombreVisible = "Ibai",
                        titulo = "Charlando antes del evento de esta noche",
                        categoria = "Just Chatting",
                        espectadores = 48_500,
                        miniaturaUrl = null,
                    ),
                    otros = 3,
                ),
            )
        }
    }
}
