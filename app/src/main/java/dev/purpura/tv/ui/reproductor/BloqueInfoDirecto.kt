package dev.purpura.tv.ui.reproductor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.obtenerIniciales
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import kotlinx.coroutines.delay
import java.time.Instant
import java.util.Locale

private val RojoDirecto = Color(0xFFE91916)
private val BordeInsigniaDirecto = Color(0xCC0E0E10)
private val ColorTituloDirecto = Color(0xFFEAEAF0)
private val ColorMetadatoDirecto = Color(0xFFD4D4DC)
private val ColorSeparadorDirecto = Color(0x99FFFFFF)
private val ColorEspectadoresDirecto = Color(0xFFFF8280)

internal const val SEPARADOR_METADATOS_DIRECTO = " | "
private const val INTERVALO_SEGUNDERO_MS = 1_000L
private const val ESPERA_MIN_SEGUNDERO_MS = 50L

/**
 * Formatea el tiempo transcurrido de un directo sin truncar en 24 h (p. ej. `26:03:04`).
 * Si el reloj del dispositivo va por detrás de [iniciadoEn] devuelve `0:00`.
 */
fun formatearTiempoDirecto(
    iniciadoEn: Instant,
    ahora: Instant,
): String = formatearTiempoDirecto(
    iniciadoEnMs = iniciadoEn.toEpochMilli(),
    ahoraMs = ahora.toEpochMilli(),
)

internal fun formatearTiempoDirecto(
    iniciadoEnMs: Long,
    ahoraMs: Long,
): String {
    val totalSegundos = if (ahoraMs <= iniciadoEnMs) {
        0L
    } else {
        (ahoraMs - iniciadoEnMs) / INTERVALO_SEGUNDERO_MS
    }
    val horas = totalSegundos / 3_600L
    val minutos = (totalSegundos % 3_600L) / 60L
    val segundos = totalSegundos % 60L
    return if (horas > 0L) {
        "%d:%02d:%02d".format(Locale.US, horas, minutos, segundos)
    } else {
        "%d:%02d".format(Locale.US, minutos, segundos)
    }
}

internal fun formatearEspectadoresCompletos(espectadores: Int): String =
    "%,d".format(Locale.US, espectadores.coerceAtLeast(0))

internal fun resolverNombreVisibleDirecto(
    nombreVisible: String?,
    fallback: String?,
): String = nombreVisible?.trim()?.takeIf { it.isNotEmpty() }
    ?: fallback?.trim()?.takeIf { it.isNotEmpty() }
    ?: ""

internal fun limpiarTextoOpcionalDirecto(texto: String?): String? =
    texto?.trim()?.takeIf { it.isNotEmpty() }

internal fun construirPartesMetadatosDirecto(
    categoria: String?,
    tiempoTexto: String?,
    espectadoresTexto: String?,
): List<String> = buildList {
    limpiarTextoOpcionalDirecto(categoria)?.let(::add)
    limpiarTextoOpcionalDirecto(tiempoTexto)?.let(::add)
    limpiarTextoOpcionalDirecto(espectadoresTexto)?.let(::add)
}

internal fun formatearLineaMetadatosDirecto(
    categoria: String?,
    tiempoTexto: String?,
    espectadoresTexto: String?,
): String? {
    val partes = construirPartesMetadatosDirecto(
        categoria = categoria,
        tiempoTexto = tiempoTexto,
        espectadoresTexto = espectadoresTexto,
    )
    return if (partes.isEmpty()) null else partes.joinToString(SEPARADOR_METADATOS_DIRECTO)
}

internal fun calcularEsperaSiguienteSegundoMs(
    iniciadoEnMs: Long,
    ahoraMs: Long,
): Long {
    if (ahoraMs < iniciadoEnMs) return INTERVALO_SEGUNDERO_MS
    val resto = (ahoraMs - iniciadoEnMs) % INTERVALO_SEGUNDERO_MS
    return (INTERVALO_SEGUNDERO_MS - resto).coerceIn(ESPERA_MIN_SEGUNDERO_MS, INTERVALO_SEGUNDERO_MS)
}

@Composable
fun BloqueInfoDirecto(
    info: EstadoInfoDirecto,
    nombreFallback: String,
    modifier: Modifier = Modifier,
    relojMs: () -> Long = System::currentTimeMillis,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val nombre = resolverNombreVisibleDirecto(info.nombreVisible, nombreFallback)
    val titulo = limpiarTextoOpcionalDirecto(info.titulo)
    val categoria = limpiarTextoOpcionalDirecto(info.categoria)
    val mostrarTiempo = info.iniciadoEn != null
    val espectadores = info.espectadores
    val mostrarEspectadores = espectadores != null
    val mostrarMetadatos = categoria != null || mostrarTiempo || mostrarEspectadores

    val estiloNombre = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos)
    val estiloTitulo = MaterialTheme.typography.bodyLarge.escalar(dimensiones.escalaTitulos)
    val estiloMeta = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .focusProperties { canFocus = false },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarDirectoConInsignia(
            avatarUrl = info.avatarUrl,
            nombre = nombre,
            tamanoAvatar = dimensiones.tamanoAvatarInfoDirecto,
            escalaTexto = dimensiones.escalaTitulos,
        )

        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (nombre.isNotEmpty()) {
                Text(
                    text = nombre,
                    style = estiloNombre,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (titulo != null) {
                Text(
                    text = titulo,
                    style = estiloTitulo,
                    color = ColorTituloDirecto,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (mostrarMetadatos) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (categoria != null) {
                        Text(
                            text = categoria,
                            style = estiloMeta,
                            color = ColorMetadatoDirecto,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }

                    if (categoria != null && (mostrarTiempo || mostrarEspectadores)) {
                        Text(
                            text = SEPARADOR_METADATOS_DIRECTO,
                            style = estiloMeta,
                            color = ColorSeparadorDirecto,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    if (info.iniciadoEn != null) {
                        TextoTiempoDirecto(
                            iniciadoEn = info.iniciadoEn,
                            style = estiloMeta,
                            color = ColorMetadatoDirecto,
                            relojMs = relojMs,
                        )
                    }

                    if (mostrarTiempo && mostrarEspectadores) {
                        Text(
                            text = SEPARADOR_METADATOS_DIRECTO,
                            style = estiloMeta,
                            color = ColorSeparadorDirecto,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    if (espectadores != null) {
                        val textoEspectadores = pluralStringResource(
                            R.plurals.info_directo_espectadores,
                            espectadores.coerceAtLeast(0),
                            formatearEspectadoresCompletos(espectadores),
                        )
                        Text(
                            text = textoEspectadores,
                            style = estiloMeta,
                            fontWeight = FontWeight.SemiBold,
                            color = ColorEspectadoresDirecto,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AvatarDirectoConInsignia(
    avatarUrl: String?,
    nombre: String,
    tamanoAvatar: Dp,
    escalaTexto: Float,
) {
    val urlLimpia = limpiarTextoOpcionalDirecto(avatarUrl)
    val iniciales = remember(nombre) { obtenerIniciales(nombre) }
    var imagenCargada by remember(urlLimpia) { mutableStateOf(false) }
    val tamanoInsigniaSp = (10f * escalaTexto).coerceIn(9f, 12f).sp
    val tamanoInicialesSp = (tamanoAvatar.value * 0.36f).coerceIn(16f, 24f).sp
    val formaInsignia = RoundedCornerShape(4.dp)

    Box(
        modifier = Modifier.height(tamanoAvatar + 6.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .size(tamanoAvatar)
                .clip(CircleShape)
                .background(AcentoTenue),
            contentAlignment = Alignment.Center,
        ) {
            if (!imagenCargada && iniciales.isNotEmpty()) {
                Text(
                    text = iniciales,
                    fontSize = tamanoInicialesSp,
                    lineHeight = tamanoInicialesSp,
                    fontWeight = FontWeight.Bold,
                    color = AcentoPurpuraClaro,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            if (urlLimpia != null) {
                AsyncImage(
                    model = urlLimpia,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = { imagenCargada = true },
                    onError = { imagenCargada = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Text(
            text = stringResource(R.string.info_directo_insignia),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .background(RojoDirecto, formaInsignia)
                .border(1.dp, BordeInsigniaDirecto, formaInsignia)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color.White,
            fontSize = tamanoInsigniaSp,
            lineHeight = tamanoInsigniaSp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Hoja aislada del árbol Compose: únicamente este texto lee el reloj y se recompone cada segundo,
 * y solo existe en composición mientras el bloque de información está visible.
 */
@Composable
private fun TextoTiempoDirecto(
    iniciadoEn: Instant,
    style: TextStyle,
    color: Color,
    relojMs: () -> Long,
) {
    val iniciadoEnMs = iniciadoEn.toEpochMilli()
    var ahoraMs by remember(iniciadoEnMs) { mutableLongStateOf(relojMs()) }

    LaunchedEffect(iniciadoEnMs) {
        ahoraMs = relojMs()
        while (true) {
            val esperaMs = calcularEsperaSiguienteSegundoMs(
                iniciadoEnMs = iniciadoEnMs,
                ahoraMs = ahoraMs,
            )
            delay(esperaMs)
            ahoraMs = relojMs()
        }
    }

    Text(
        text = formatearTiempoDirecto(iniciadoEnMs = iniciadoEnMs, ahoraMs = ahoraMs),
        style = style.copy(fontFeatureSettings = "tnum"),
        color = color,
        maxLines = 1,
        softWrap = false,
    )
}
