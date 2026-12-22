package dev.purpura.tv.ui.reproductor

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.purpura.tv.R
import dev.purpura.tv.datos.chat.MensajeChat
import dev.purpura.tv.datos.chat.Segmento
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.calcularAnchoPanelChat
import dev.purpura.tv.ui.comun.calcularTamanoTextoChat
import dev.purpura.tv.ui.theme.AcentoTenue
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

private val FondoLadoALado = Color(0xFF0E0E10)
private val BordeIzquierdoChat = Color.White.copy(alpha = 0.12f)
private val ColorCabeceraChat = Color.White.copy(alpha = 0.78f)
private val ColorEstadoChat = Color.White.copy(alpha = 0.65f)
private val ColorMensajeTexto = Color(0xFFF2F2F2)

internal const val CLAVE_SEPARADOR_HISTORIAL = "separador-historial"
private const val FRACCION_ALTO_SUPERPUESTO = 0.5f
private val ALTO_DESVANECIDO_SUPERPUESTO = 48.dp
private val EstiloSombraChat = TextStyle(
    shadow = Shadow(color = Color.Black, offset = Offset(1.5f, 1.5f), blurRadius = 5f),
)
private const val TIPO_MENSAJE_CHAT = "mensaje"
private const val TIPO_SEPARADOR_CHAT = "separador"
private const val LUMINANCIA_MINIMA = 0.35f
private const val LUMINANCIA_OBJETIVO = 0.50f
private const val FACTOR_ALTO_EMOTE = 1.6f
private const val FACTOR_ANCHO_EMOTE = 1.75f

private val PALETA_USUARIOS = listOf(
    Color(0xFFFF6B6B),
    Color(0xFF4ECDC4),
    Color(0xFFFFD166),
    Color(0xFFA78BFA),
    Color(0xFF34D399),
    Color(0xFFFB923C),
    Color(0xFF38BDF8),
    Color(0xFFF472B6),
)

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

@Composable
fun PanelChat(
    estado: EstadoChat,
    modo: ModoChat,
    modifier: Modifier = Modifier,
    ancho: AnchoChat = AnchoChat.MEDIANO,
    letra: LetraChat = LetraChat.MEDIANA,
    titulo: String? = null,
) {
    if (modo == ModoChat.OCULTO) return

    val dimensiones = LocalDimensionesPantalla.current
    val anchoPanel = calcularAnchoPanelChat(dimensiones.anchoPantalla, ancho)
    val tamanoFuente = calcularTamanoTextoChat(dimensiones.tamanoTextoChat, letra)

    if (modo == ModoChat.SUPERPUESTO) {
        PanelChatSuperpuesto(
            estado = estado,
            anchoPanel = anchoPanel,
            tamanoFuente = tamanoFuente,
            margenDerecho = dimensiones.margenHorizontal,
            margenInferior = dimensiones.margenVertical,
            modifier = modifier,
        )
        return
    }

    Row(
        modifier = modifier
            .width(anchoPanel)
            .fillMaxHeight()
            .background(FondoLadoALado)
            .focusProperties { canFocus = false },
    ) {
        if (modo == ModoChat.LADO_A_LADO) {
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(BordeIzquierdoChat),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = false },
        ) {
            Text(
                text = titulo ?: stringResource(R.string.chat_titulo),
                style = MaterialTheme.typography.titleSmall,
                color = ColorCabeceraChat,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )

            if (estado is EstadoChat.Reconectando) {
                val textoReconectando = if (estado.enMs > 0L) {
                    val segundos = ceil(estado.enMs / 1_000.0).toInt().coerceAtLeast(1)
                    stringResource(R.string.chat_reconectando_segundos, segundos)
                } else {
                    stringResource(R.string.chat_reconectando)
                }
                Text(
                    text = textoReconectando,
                    fontSize = tamanoFuente * 0.85f,
                    lineHeight = tamanoFuente * 1.15f,
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AcentoTenue.copy(alpha = 0.8f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            when (estado) {
                EstadoChat.Conectando -> {
                    EstadoVacioChat(
                        texto = stringResource(R.string.chat_conectando),
                        tamanoFuente = tamanoFuente,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }

                is EstadoChat.Conectado -> {
                    if (estado.mensajes.isEmpty()) {
                        EstadoVacioChat(
                            texto = stringResource(R.string.chat_sin_mensajes),
                            tamanoFuente = tamanoFuente,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    } else {
                        ListaMensajesChat(
                            tramos = estado.tramos,
                            ultimoId = estado.mensajes.lastOrNull()?.id,
                            tamanoFuente = tamanoFuente,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    }
                }

                is EstadoChat.Reconectando -> {
                    if (estado.mensajes.isEmpty()) {
                        EstadoVacioChat(
                            texto = stringResource(R.string.chat_reconectando),
                            tamanoFuente = tamanoFuente,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    } else {
                        ListaMensajesChat(
                            tramos = estado.tramos,
                            ultimoId = estado.mensajes.lastOrNull()?.id,
                            tamanoFuente = tamanoFuente,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelChatSuperpuesto(
    estado: EstadoChat,
    anchoPanel: Dp,
    tamanoFuente: TextUnit,
    margenDerecho: Dp,
    margenInferior: Dp,
    modifier: Modifier = Modifier,
) {
    val mensajes = when (estado) {
        EstadoChat.Conectando -> emptyList()
        is EstadoChat.Conectado -> estado.mensajes
        is EstadoChat.Reconectando -> estado.mensajes
    }
    val tramos = when (estado) {
        EstadoChat.Conectando -> null
        is EstadoChat.Conectado -> estado.tramos
        is EstadoChat.Reconectando -> estado.tramos
    }
    val textoEstado = when (estado) {
        EstadoChat.Conectando -> stringResource(R.string.chat_conectando)
        is EstadoChat.Conectado -> null
        is EstadoChat.Reconectando -> if (estado.enMs > 0L) {
            val segundos = ceil(estado.enMs / 1_000.0).toInt().coerceAtLeast(1)
            stringResource(R.string.chat_reconectando_segundos, segundos)
        } else {
            stringResource(R.string.chat_reconectando)
        }
    }

    // Caja de pantalla completa (sin pintar nada) para anclar el panel abajo a la derecha.
    Box(
        modifier = modifier
            .fillMaxSize()
            .focusProperties { canFocus = false },
    ) {
        Column(
            verticalArrangement = Arrangement.Bottom,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = margenDerecho, bottom = margenInferior)
                .width(anchoPanel)
                .fillMaxHeight(FRACCION_ALTO_SUPERPUESTO)
                .focusProperties { canFocus = false },
        ) {
            if (tramos != null && mensajes.isNotEmpty()) {
                ListaMensajesChat(
                    tramos = tramos,
                    ultimoId = mensajes.lastOrNull()?.id,
                    tamanoFuente = tamanoFuente,
                    conSombra = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .desvanecerBordeSuperior(ALTO_DESVANECIDO_SUPERPUESTO),
                )
            }
            if (textoEstado != null) {
                Text(
                    text = textoEstado,
                    style = EstiloSombraChat,
                    fontSize = tamanoFuente * 0.85f,
                    lineHeight = tamanoFuente * 1.15f,
                    color = ColorEstadoChat,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/**
 * Desvanece los últimos [alto] de arriba. Usa una capa fuera de pantalla acotada al
 * panel (no a toda la pantalla) para poder borrar alfa con DstIn.
 */
private fun Modifier.desvanecerBordeSuperior(alto: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val altoPx = alto.toPx().coerceAtMost(size.height)
        if (altoPx > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startY = 0f,
                    endY = altoPx,
                ),
                size = Size(size.width, altoPx),
                blendMode = BlendMode.DstIn,
            )
        }
    }

@Composable
private fun EstadoVacioChat(
    texto: String,
    tamanoFuente: TextUnit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = texto,
            fontSize = tamanoFuente,
            lineHeight = tamanoFuente * 1.35f,
            color = ColorEstadoChat,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ListaMensajesChat(
    tramos: TramosChat,
    ultimoId: String?,
    tamanoFuente: TextUnit,
    modifier: Modifier = Modifier,
    conSombra: Boolean = false,
) {
    val listState = rememberLazyListState()
    val contexto = LocalContext.current
    val densidad = LocalDensity.current
    val (anchoEmotePx, altoEmotePx) = remember(tamanoFuente, densidad) {
        val fuentePx = with(densidad) { tamanoFuente.toPx() }
        calcularTamanoEmotePx(fuentePx)
    }

    LaunchedEffect(ultimoId) {
        if (ultimoId != null) {
            listState.scrollToItem(0)
        }
    }

    LazyColumn(
        state = listState,
        reverseLayout = true,
        userScrollEnabled = false,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
        modifier = modifier.focusProperties { canFocus = false },
    ) {
        items(
            items = tramos.directos,
            key = { it.id },
            contentType = { TIPO_MENSAJE_CHAT },
        ) { mensaje ->
            FilaMensajeChat(
                mensaje = mensaje,
                tamanoFuente = tamanoFuente,
                contexto = contexto,
                anchoEmotePx = anchoEmotePx,
                altoEmotePx = altoEmotePx,
                conSombra = conSombra,
            )
        }
        if (tramos.hayDeAmbosTipos) {
            item(key = CLAVE_SEPARADOR_HISTORIAL, contentType = TIPO_SEPARADOR_CHAT) {
                SeparadorMensajesAnteriores(tamanoFuente = tamanoFuente)
            }
        }
        items(
            items = tramos.anteriores,
            key = { it.id },
            contentType = { TIPO_MENSAJE_CHAT },
        ) { mensaje ->
            FilaMensajeChat(
                mensaje = mensaje,
                tamanoFuente = tamanoFuente,
                contexto = contexto,
                anchoEmotePx = anchoEmotePx,
                altoEmotePx = altoEmotePx,
                conSombra = conSombra,
            )
        }
    }
}

internal fun calcularTamanoEmotePx(tamanoFuentePx: Float): Pair<Int, Int> {
    val ancho = (tamanoFuentePx * FACTOR_ANCHO_EMOTE).roundToInt().coerceAtLeast(1)
    val alto = (tamanoFuentePx * FACTOR_ALTO_EMOTE).roundToInt().coerceAtLeast(1)
    return ancho to alto
}

@Composable
private fun SeparadorMensajesAnteriores(
    tamanoFuente: TextUnit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(R.string.chat_mensajes_anteriores),
        fontSize = tamanoFuente * 0.8f,
        lineHeight = tamanoFuente * 1.1f,
        color = ColorEstadoChat,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    )
}

@Composable
private fun FilaMensajeChat(
    mensaje: MensajeChat,
    tamanoFuente: TextUnit,
    contexto: Context,
    anchoEmotePx: Int,
    altoEmotePx: Int,
    modifier: Modifier = Modifier,
    conSombra: Boolean = false,
) {
    val contenido = remember(mensaje, tamanoFuente, contexto, anchoEmotePx, altoEmotePx) {
        construirContenidoMensaje(
            mensaje = mensaje,
            tamanoFuente = tamanoFuente,
            contexto = contexto,
            anchoEmotePx = anchoEmotePx,
            altoEmotePx = altoEmotePx,
        )
    }

    Text(
        text = contenido.texto,
        inlineContent = contenido.inlineContent,
        style = if (conSombra) EstiloSombraChat else LocalTextStyle.current,
        fontSize = tamanoFuente,
        lineHeight = tamanoFuente * 1.45f,
        color = ColorMensajeTexto,
        modifier = modifier.fillMaxWidth(),
    )
}

private data class ContenidoMensajeRender(
    val texto: AnnotatedString,
    val inlineContent: Map<String, InlineTextContent>,
)

private fun construirContenidoMensaje(
    mensaje: MensajeChat,
    tamanoFuente: TextUnit,
    contexto: Context,
    anchoEmotePx: Int,
    altoEmotePx: Int,
): ContenidoMensajeRender {
    val colorUsuario = colorUsuarioLegible(mensaje.colorUsuario, mensaje.usuario)
    val insignias = filtrarInsigniasSoportadas(mensaje.insignias)
    val inlineMap = LinkedHashMap<String, InlineTextContent>()

    for (insignia in insignias) {
        inlineMap[insignia.claveInline] = crearInlineInsignia(insignia, tamanoFuente)
    }

    val texto = buildAnnotatedString {
        for (insignia in insignias) {
            appendInlineContent(insignia.claveInline, "[${insignia.letra}]")
            append(" ")
        }

        if (mensaje.esAccion) {
            withStyle(
                SpanStyle(
                    color = colorUsuario,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                ),
            ) {
                append(mensaje.usuario)
            }
            append(" ")
            withStyle(
                SpanStyle(
                    color = colorUsuario,
                    fontStyle = FontStyle.Italic,
                ),
            ) {
                agregarSegmentos(
                    segmentos = mensaje.segmentos,
                    tamanoFuente = tamanoFuente,
                    contexto = contexto,
                    anchoEmotePx = anchoEmotePx,
                    altoEmotePx = altoEmotePx,
                    inlineMap = inlineMap,
                )
            }
        } else {
            withStyle(
                SpanStyle(
                    color = colorUsuario,
                    fontWeight = FontWeight.Bold,
                ),
            ) {
                append(mensaje.usuario)
            }
            withStyle(SpanStyle(color = ColorMensajeTexto)) {
                append(": ")
                agregarSegmentos(
                    segmentos = mensaje.segmentos,
                    tamanoFuente = tamanoFuente,
                    contexto = contexto,
                    anchoEmotePx = anchoEmotePx,
                    altoEmotePx = altoEmotePx,
                    inlineMap = inlineMap,
                )
            }
        }
    }

    return ContenidoMensajeRender(
        texto = texto,
        inlineContent = inlineMap,
    )
}

private fun AnnotatedString.Builder.agregarSegmentos(
    segmentos: List<Segmento>,
    tamanoFuente: TextUnit,
    contexto: Context,
    anchoEmotePx: Int,
    altoEmotePx: Int,
    inlineMap: MutableMap<String, InlineTextContent>,
) {
    for (segmento in segmentos) {
        when (segmento) {
            is Segmento.Texto -> append(segmento.texto)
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
        }
    }
}

private fun crearInlineInsignia(
    insignia: InsigniaChat,
    tamanoFuente: TextUnit,
): InlineTextContent = InlineTextContent(
    placeholder = Placeholder(
        width = 1.15.em,
        height = 1.15.em,
        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
    ),
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(insignia.colorFondo, RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = insignia.letra,
            fontSize = tamanoFuente * 0.68f,
            lineHeight = tamanoFuente * 0.72f,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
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

internal fun filtrarInsigniasSoportadas(insignias: List<String>): List<InsigniaChat> {
    if (insignias.isEmpty()) return emptyList()
    val resultado = ArrayList<InsigniaChat>(4)
    for (cruda in insignias) {
        val nombre = cruda.substringBefore('/').lowercase()
        val insignia = when (nombre) {
            "broadcaster" -> InsigniaChat.BROADCASTER
            "moderator" -> InsigniaChat.MODERADOR
            "vip" -> InsigniaChat.VIP
            "subscriber", "founder" -> InsigniaChat.SUSCRIPTOR
            else -> null
        }
        if (insignia != null && insignia !in resultado) {
            resultado.add(insignia)
        }
    }
    return resultado
}

internal fun colorUsuarioLegible(colorArgb: Int?, nombreUsuario: String): Color {
    if (colorArgb == null) {
        val indice = abs(nombreUsuario.lowercase().hashCode()) % PALETA_USUARIOS.size
        return PALETA_USUARIOS[indice]
    }
    val r = ((colorArgb shr 16) and 0xFF) / 255f
    val g = ((colorArgb shr 8) and 0xFF) / 255f
    val b = (colorArgb and 0xFF) / 255f
    val luminancia = 0.2126f * r + 0.7152f * g + 0.0722f * b
    if (luminancia >= LUMINANCIA_MINIMA) {
        return Color(red = r, green = g, blue = b, alpha = 1f)
    }
    val factor = ((LUMINANCIA_OBJETIVO - luminancia) / (1f - luminancia)).coerceIn(0f, 1f)
    return Color(
        red = r + (1f - r) * factor,
        green = g + (1f - g) * factor,
        blue = b + (1f - b) * factor,
        alpha = 1f,
    )
}
