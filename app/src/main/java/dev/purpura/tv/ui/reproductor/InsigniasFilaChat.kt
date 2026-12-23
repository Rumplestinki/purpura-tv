package dev.purpura.tv.ui.reproductor

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.purpura.tv.R
import dev.purpura.tv.datos.chat.Segmento
import java.util.Locale
import kotlin.math.roundToInt

private const val UNIFICADOR_DE_PALABRAS = "\u2060"
private const val FACTOR_ALTO_EMOTE = 1.6f
private const val FACTOR_ANCHO_EMOTE = 1.75f
internal const val FACTOR_TAMANO_INSIGNIA = 1.15f
private const val FACTOR_ANCHO_BOT = 2.5f
private const val FACTOR_ALTO_BOT = 1.12f
private const val CLAVE_INLINE_BOT = "etiqueta_bot"
private val FormaInsigniaRespaldo = RoundedCornerShape(3.dp)
private val FondoEtiquetaBotLado = Color(0x2EFFFFFF)
private val FondoEtiquetaBotSuperpuesto = Color(0xBF181A20)
private val TextoEtiquetaBot = Color(0xFFE6E6EE)
private const val FACTOR_FONDO_MENCION = 0.14f

/** Barra de acento de una mención: sobre video se aclara igual que los avisos. */
internal fun colorBarraMencion(acento: Color, conSombra: Boolean): Color =
    if (conSombra) colorAvisoSobreVideo(acento) else acento

/** Fondo suave de la mención en el chat al lado, con la misma mezcla que las tarjetas de avisos. */
internal fun fondoMencion(base: Color, acento: Color): Color =
    mezclarFondoAviso(base, acento, FACTOR_FONDO_MENCION)

/** Lo que lee el lector de pantalla: el mensaje empieza por el aviso de mención. */
internal fun textoLectorMencion(prefijo: String, texto: AnnotatedString): AnnotatedString =
    AnnotatedString.Builder(prefijo.length + texto.length).apply {
        append(prefijo)
        append(texto)
    }.toAnnotatedString()

internal enum class InsigniaChat(
    val claveInline: String,
    val letra: String,
    val colorFondo: Color,
) {
    BROADCASTER("badge_broadcaster", "B", Color(0xFFE91916)),
    MODERADOR("badge_moderator", "M", Color(0xFF00AD03)),
    VIP("badge_vip", "V", Color(0xFFE005B9)),
    SUSCRIPTOR("badge_subscriber", "S", Color(0xFF9146FF)),
}

@Immutable
internal sealed interface InsigniaResuelta {
    val claveInline: String
    val textoAlternativo: String

    @Immutable
    data class Imagen(
        val clave: String,
        val url: String,
    ) : InsigniaResuelta {
        override val claveInline: String = "badge_img_$clave"
        override val textoAlternativo: String = "[$clave]"
    }

    @Immutable
    data class Respaldo(
        val insignia: InsigniaChat,
    ) : InsigniaResuelta {
        override val claveInline: String = insignia.claveInline
        override val textoAlternativo: String = "[${insignia.letra}]"
    }
}

internal fun calcularTamanoEmotePx(tamanoFuentePx: Float): Pair<Int, Int> {
    val ancho = (tamanoFuentePx * FACTOR_ANCHO_EMOTE).roundToInt().coerceAtLeast(1)
    val alto = (tamanoFuentePx * FACTOR_ALTO_EMOTE).roundToInt().coerceAtLeast(1)
    return ancho to alto
}

internal fun calcularTamanoInsigniaPx(tamanoFuentePx: Float): Int =
    (tamanoFuentePx * FACTOR_TAMANO_INSIGNIA).roundToInt().coerceAtLeast(1)

internal fun filtrarInsigniasSoportadas(insignias: List<String>): List<InsigniaChat> {
    if (insignias.isEmpty()) return emptyList()
    val resultado = ArrayList<InsigniaChat>(4)
    for (cruda in insignias) {
        val insignia = mapearInsigniaRespaldo(cruda)
        if (insignia != null && insignia !in resultado) {
            resultado.add(insignia)
        }
    }
    return resultado
}

internal fun resolverInsigniasFila(
    insignias: List<String>,
    urlsInsignias: Map<String, String>,
): List<InsigniaResuelta> {
    if (insignias.isEmpty()) return emptyList()
    val resultado = ArrayList<InsigniaResuelta>(insignias.size)
    val clavesVistas = HashSet<String>(insignias.size)

    for (cruda in insignias) {
        val clave = cruda.trim()
        if (clave.isEmpty()) continue
        val url = (urlsInsignias[clave] ?: urlsInsignias[clave.lowercase(Locale.ROOT)])
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val resuelta: InsigniaResuelta? = if (url != null) {
            InsigniaResuelta.Imagen(clave = clave, url = url)
        } else {
            mapearInsigniaRespaldo(clave)?.let(InsigniaResuelta::Respaldo)
        }
        if (resuelta != null && clavesVistas.add(resuelta.claveInline)) {
            resultado.add(resuelta)
        }
    }
    return resultado
}

internal fun tieneCuerpoVisible(segmentos: List<Segmento>): Boolean =
    segmentos.any { segmento ->
        when (segmento) {
            is Segmento.Emote, is Segmento.Bits, is Segmento.Gif -> true
            is Segmento.Texto -> segmento.texto.isNotBlank()
        }
    }

internal fun AnnotatedString.Builder.agregarInsigniasAnotadas(
    insignias: List<InsigniaResuelta>,
    tamanoFuente: TextUnit,
    contexto: Context,
    tamanoInsigniaPx: Int,
    inlineMap: MutableMap<String, InlineTextContent>,
) {
    for (insignia in insignias) {
        if (!inlineMap.containsKey(insignia.claveInline)) {
            inlineMap[insignia.claveInline] = when (insignia) {
                is InsigniaResuelta.Imagen -> crearInlineInsigniaImagen(
                    url = insignia.url,
                    tamanoFuente = tamanoFuente,
                    contexto = contexto,
                    tamanoInsigniaPx = tamanoInsigniaPx,
                )
                is InsigniaResuelta.Respaldo -> crearInlineInsigniaRespaldo(
                    insignia = insignia.insignia,
                    tamanoFuente = tamanoFuente,
                )
            }
        }
        appendInlineContent(insignia.claveInline, insignia.textoAlternativo)
        append(" ")
    }
}

internal fun AnnotatedString.Builder.agregarEtiquetaBotAnotada(
    etiquetaBot: String,
    tamanoFuente: TextUnit,
    conSombra: Boolean,
    inlineMap: MutableMap<String, InlineTextContent>,
) {
    if (!inlineMap.containsKey(CLAVE_INLINE_BOT)) {
        inlineMap[CLAVE_INLINE_BOT] = crearInlineEtiquetaBot(
            etiquetaBot = etiquetaBot,
            tamanoFuente = tamanoFuente,
            conSombra = conSombra,
        )
    }
    append(" ")
    appendInlineContent(CLAVE_INLINE_BOT, "[$etiquetaBot]")
}

internal fun AnnotatedString.Builder.agregarSegmentosAnotados(
    segmentos: List<Segmento>,
    tamanoFuente: TextUnit,
    contexto: Context,
    anchoEmotePx: Int,
    altoEmotePx: Int,
    inlineMap: MutableMap<String, InlineTextContent>,
    conSombra: Boolean = false,
) {
    for (segmento in segmentos) {
        when (segmento) {
            is Segmento.Texto -> append(segmento.texto)
            // El del mensaje se dibuja aparte, debajo; aquí solo llega si no tiene hueco propio
            is Segmento.Gif -> append(segmento.descripcion)
            is Segmento.Emote -> {
                val clave = "emote_${segmento.url}"
                if (!inlineMap.containsKey(clave)) {
                    inlineMap[clave] = crearInlineEmote(
                        emote = segmento,
                        tamanoFuente = tamanoFuente,
                        contexto = contexto,
                        anchoEmotePx = anchoEmotePx,
                        altoEmotePx = altoEmotePx,
                    )
                }
                appendInlineContent(clave, segmento.nombre)
            }
            is Segmento.Bits -> {
                val clave = "bits_${segmento.url}_${segmento.cantidad}"
                if (!inlineMap.containsKey(clave)) {
                    inlineMap[clave] = crearInlineBits(
                        bits = segmento,
                        tamanoFuente = tamanoFuente,
                        contexto = contexto,
                        anchoEmotePx = anchoEmotePx,
                        altoEmotePx = altoEmotePx,
                    )
                }
                val colorBase = Color(segmento.color)
                val colorNivel = if (conSombra) colorAvisoSobreVideo(colorBase) else colorBase
                appendInlineContent(clave, textoAlternativoBits(contexto, segmento.cantidad))
                // El unificador de palabras impide partir la línea entre la imagen y la cantidad
                append(UNIFICADOR_DE_PALABRAS)
                withStyle(SpanStyle(color = colorNivel, fontWeight = FontWeight.Bold)) {
                    append(segmento.cantidad.toString())
                }
            }
        }
    }
}

private fun mapearInsigniaRespaldo(cruda: String): InsigniaChat? {
    val nombre = cruda.substringBefore('/').trim().lowercase(Locale.ROOT)
    return when (nombre) {
        "broadcaster" -> InsigniaChat.BROADCASTER
        "moderator" -> InsigniaChat.MODERADOR
        "vip" -> InsigniaChat.VIP
        "subscriber", "founder" -> InsigniaChat.SUSCRIPTOR
        else -> null
    }
}

private fun crearInlineInsigniaImagen(
    url: String,
    tamanoFuente: TextUnit,
    contexto: Context,
    tamanoInsigniaPx: Int,
): InlineTextContent {
    val peticion = ImageRequest.Builder(contexto)
        .data(url)
        .size(tamanoInsigniaPx, tamanoInsigniaPx)
        .crossfade(false)
        .build()

    val lado = tamanoFuente * FACTOR_TAMANO_INSIGNIA
    return InlineTextContent(
        placeholder = Placeholder(
            width = lado,
            height = lado,
            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
        ),
    ) {
        AsyncImage(
            model = peticion,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun crearInlineInsigniaRespaldo(
    insignia: InsigniaChat,
    tamanoFuente: TextUnit,
): InlineTextContent {
    val lado = tamanoFuente * FACTOR_TAMANO_INSIGNIA
    return InlineTextContent(
        placeholder = Placeholder(
            width = lado,
            height = lado,
            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(insignia.colorFondo, FormaInsigniaRespaldo),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = insignia.letra,
                fontSize = tamanoFuente * 0.68f,
                lineHeight = tamanoFuente * 0.72f,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun crearInlineEtiquetaBot(
    etiquetaBot: String,
    tamanoFuente: TextUnit,
    conSombra: Boolean,
): InlineTextContent {
    val fondo = if (conSombra) FondoEtiquetaBotSuperpuesto else FondoEtiquetaBotLado
    return InlineTextContent(
        placeholder = Placeholder(
            width = tamanoFuente * FACTOR_ANCHO_BOT,
            height = tamanoFuente * FACTOR_ALTO_BOT,
            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(fondo, FormaInsigniaRespaldo),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = etiquetaBot,
                fontSize = tamanoFuente * 0.64f,
                lineHeight = tamanoFuente * 0.72f,
                fontWeight = FontWeight.Bold,
                color = TextoEtiquetaBot,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun textoAlternativoBits(contexto: Context, cantidad: Int): String =
    contexto.getString(R.string.chat_bits_descripcion, cantidad)

private fun crearInlineBits(
    bits: Segmento.Bits,
    tamanoFuente: TextUnit,
    contexto: Context,
    anchoEmotePx: Int,
    altoEmotePx: Int,
): InlineTextContent {
    val peticion = ImageRequest.Builder(contexto)
        .data(bits.url)
        .size(anchoEmotePx, altoEmotePx)
        .crossfade(false)
        .build()
    val descripcion = textoAlternativoBits(contexto, bits.cantidad)

    return InlineTextContent(
        placeholder = Placeholder(
            width = tamanoFuente * FACTOR_ANCHO_EMOTE,
            height = tamanoFuente * FACTOR_ALTO_EMOTE,
            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
        ),
    ) {
        AsyncImage(
            model = peticion,
            contentDescription = descripcion,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun crearInlineEmote(
    emote: Segmento.Emote,
    tamanoFuente: TextUnit,
    contexto: Context,
    anchoEmotePx: Int,
    altoEmotePx: Int,
): InlineTextContent {
    val peticion = ImageRequest.Builder(contexto)
        .data(emote.url)
        .size(anchoEmotePx, altoEmotePx)
        .crossfade(false)
        .build()

    return InlineTextContent(
        placeholder = Placeholder(
            width = tamanoFuente * FACTOR_ANCHO_EMOTE,
            height = tamanoFuente * FACTOR_ALTO_EMOTE,
            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
        ),
    ) {
        AsyncImage(
            model = peticion,
            contentDescription = emote.nombre,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
