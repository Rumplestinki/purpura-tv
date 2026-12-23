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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.datos.chat.EsquinaChat
import dev.purpura.tv.datos.chat.MensajeChat
import dev.purpura.tv.datos.chat.Segmento
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.calcularAnchoPanelChat
import dev.purpura.tv.ui.comun.calcularTamanoTextoChat
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import kotlin.math.abs
import kotlin.math.ceil

internal val FondoLadoALado = Color(0xFF0E0E10)
private val BordeIzquierdoChat = Color.White.copy(alpha = 0.12f)
private val ColorCabeceraChat = Color.White.copy(alpha = 0.78f)
private val ColorEstadoChat = Color.White.copy(alpha = 0.65f)
internal val ColorMensajeTexto = Color(0xFFF2F2F2)
private val ColorRespuestaChat = Color(0xFF9E9EAB)
private val ColorRespuestaSuperpuesto = Color(0xFFD2D2DC)
private val FondoFilaBot = Color.White.copy(alpha = 0.05f)
private val FormaFilaBot = RoundedCornerShape(4.dp)
private val AnchoBarraMencion = 3.dp

internal const val CLAVE_SEPARADOR_HISTORIAL = "separador-historial"
private const val FRACCION_ALTO_SUPERPUESTO = 0.5f
private val ALTO_DESVANECIDO_SUPERPUESTO = 48.dp
internal val EstiloSombraChat = TextStyle(
    shadow = Shadow(color = Color.Black, offset = Offset(1.5f, 1.5f), blurRadius = 5f),
)
private const val LUMINANCIA_MINIMA = 0.35f
private const val LUMINANCIA_OBJETIVO = 0.50f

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

@Composable
fun PanelChat(
    estado: EstadoChat,
    modo: ModoChat,
    modifier: Modifier = Modifier,
    ancho: AnchoChat = AnchoChat.MEDIANO,
    letra: LetraChat = LetraChat.MEDIANA,
    titulo: String? = null,
    esquina: EsquinaChat = EsquinaChat.PREDETERMINADA,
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
            esquina = esquina,
            margenHorizontal = dimensiones.margenHorizontal,
            margenVertical = dimensiones.margenVertical,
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
    esquina: EsquinaChat,
    margenHorizontal: Dp,
    margenVertical: Dp,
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

    // Caja de pantalla completa (sin pintar nada) para anclar el panel en su esquina. El mensaje
    // más nuevo queda siempre abajo de la caja, también en las esquinas de arriba.
    Box(
        modifier = modifier
            .fillMaxSize()
            .focusProperties { canFocus = false },
    ) {
        Column(
            verticalArrangement = Arrangement.Bottom,
            modifier = Modifier
                .align(alineacionEsquinaChat(esquina))
                .padding(horizontal = margenHorizontal, vertical = margenVertical)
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
                    textAlign = if (esquina.esIzquierda) TextAlign.Start else TextAlign.End,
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

internal fun alineacionEsquinaChat(esquina: EsquinaChat): Alignment = when (esquina) {
    EsquinaChat.ABAJO_DERECHA -> Alignment.BottomEnd
    EsquinaChat.ABAJO_IZQUIERDA -> Alignment.BottomStart
    EsquinaChat.ARRIBA_IZQUIERDA -> Alignment.TopStart
    EsquinaChat.ARRIBA_DERECHA -> Alignment.TopEnd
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

private data class MedidasImagenesChat(
    val anchoEmotePx: Int,
    val altoEmotePx: Int,
    val tamanoInsigniaPx: Int,
)

@Composable
private fun recogerUrlsInsigniasChat(contexto: Context): Map<String, String> {
    if (LocalInspectionMode.current) return emptyMap()
    val proveedor = remember(contexto) {
        (contexto.applicationContext as? PurpuraApp)?.proveedorInsignias
    } ?: return emptyMap()
    val estado by proveedor.insignias.collectAsState()
    return estado.urls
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
    val insigniasUrls = recogerUrlsInsigniasChat(contexto)
    val recursosAviso = remember(contexto) { RecursosAvisoChat(contexto.resources) }
    val etiquetaBot = stringResource(R.string.chat_etiqueta_bot)
    val animarGif = recogerAnimarGif(contexto)
    val idsAnimados = remember(tramos, animarGif) {
        if (animarGif) idsConGifAnimado(tramos) else emptySet()
    }
    val medidas = remember(tamanoFuente, densidad) {
        val fuentePx = with(densidad) { tamanoFuente.toPx() }
        val (anchoEmote, altoEmote) = calcularTamanoEmotePx(fuentePx)
        MedidasImagenesChat(
            anchoEmotePx = anchoEmote,
            altoEmotePx = altoEmote,
            tamanoInsigniaPx = calcularTamanoInsigniaPx(fuentePx),
        )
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
            contentType = ::tipoContenidoMensaje,
        ) { mensaje ->
            ElementoListaChat(
                mensaje = mensaje,
                tamanoFuente = tamanoFuente,
                contexto = contexto,
                recursosAviso = recursosAviso,
                insigniasUrls = insigniasUrls,
                etiquetaBot = etiquetaBot,
                medidas = medidas,
                conSombra = conSombra,
                animarGif = mensaje.id in idsAnimados,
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
            contentType = ::tipoContenidoMensaje,
        ) { mensaje ->
            ElementoListaChat(
                mensaje = mensaje,
                tamanoFuente = tamanoFuente,
                contexto = contexto,
                recursosAviso = recursosAviso,
                insigniasUrls = insigniasUrls,
                etiquetaBot = etiquetaBot,
                medidas = medidas,
                conSombra = conSombra,
                animarGif = mensaje.id in idsAnimados,
            )
        }
    }
}

@Composable
private fun ElementoListaChat(
    mensaje: MensajeChat,
    tamanoFuente: TextUnit,
    contexto: Context,
    recursosAviso: ProveedorTextosAviso,
    insigniasUrls: Map<String, String>,
    etiquetaBot: String,
    medidas: MedidasImagenesChat,
    conSombra: Boolean,
    animarGif: Boolean,
) {
    val aviso = mensaje.aviso
    if (aviso != null) {
        FilaAvisoChat(
            mensaje = mensaje,
            aviso = aviso,
            tamanoFuente = tamanoFuente,
            contexto = contexto,
            recursosAviso = recursosAviso,
            insigniasUrls = insigniasUrls,
            etiquetaBot = etiquetaBot,
            anchoEmotePx = medidas.anchoEmotePx,
            altoEmotePx = medidas.altoEmotePx,
            tamanoInsigniaPx = medidas.tamanoInsigniaPx,
            conSombra = conSombra,
        )
    } else {
        FilaMensajeChat(
            mensaje = mensaje,
            tamanoFuente = tamanoFuente,
            contexto = contexto,
            insigniasUrls = insigniasUrls,
            etiquetaBot = etiquetaBot,
            anchoEmotePx = medidas.anchoEmotePx,
            altoEmotePx = medidas.altoEmotePx,
            tamanoInsigniaPx = medidas.tamanoInsigniaPx,
            conSombra = conSombra,
            animarGif = animarGif,
        )
    }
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
    insigniasUrls: Map<String, String>,
    etiquetaBot: String,
    anchoEmotePx: Int,
    altoEmotePx: Int,
    tamanoInsigniaPx: Int,
    modifier: Modifier = Modifier,
    conSombra: Boolean = false,
    animarGif: Boolean = false,
) {
    val gif = remember(mensaje) { gifDelMensaje(mensaje) }
    val insigniasResueltas = remember(mensaje.insignias, insigniasUrls) {
        resolverInsigniasFila(mensaje.insignias, insigniasUrls)
    }
    val contenido = remember(
        mensaje,
        insigniasResueltas,
        tamanoFuente,
        contexto,
        etiquetaBot,
        anchoEmotePx,
        altoEmotePx,
        tamanoInsigniaPx,
        conSombra,
    ) {
        construirContenidoMensaje(
            mensaje = mensaje,
            segmentos = if (gif == null) mensaje.segmentos else mensaje.segmentos - gif,
            insigniasResueltas = insigniasResueltas,
            tamanoFuente = tamanoFuente,
            contexto = contexto,
            etiquetaBot = etiquetaBot,
            anchoEmotePx = anchoEmotePx,
            altoEmotePx = altoEmotePx,
            tamanoInsigniaPx = tamanoInsigniaPx,
            conSombra = conSombra,
        )
    }

    val respondeA = mensaje.respondeA?.trim()?.takeIf { it.isNotEmpty() }
    val estiloTexto = if (conSombra) EstiloSombraChat else LocalTextStyle.current
    val teMenciona = mensaje.teMenciona
    val acento = AcentoPurpura
    val modificadorFila = when {
        // La mención gana al fondo del bot; la etiqueta BOT sigue dentro del texto
        teMenciona && conSombra -> modifier
            .fillMaxWidth()
            .barraMencion(colorBarraMencion(acento, conSombra = true))
            .padding(start = 11.dp)
        teMenciona -> modifier
            .fillMaxWidth()
            .clip(FormaFilaBot)
            .background(fondoMencion(FondoLadoALado, acento))
            .barraMencion(colorBarraMencion(acento, conSombra = false))
            .padding(start = 11.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
        mensaje.esBot && !conSombra -> modifier
            .fillMaxWidth()
            .background(FondoFilaBot, FormaFilaBot)
            .padding(horizontal = 6.dp, vertical = 3.dp)
        else -> modifier.fillMaxWidth()
    }
    val modificadorTexto = if (teMenciona) {
        val prefijo = stringResource(R.string.chat_te_mencionan)
        Modifier.semantics { text = textoLectorMencion(prefijo, contenido.texto) }
    } else {
        Modifier
    }

    if (respondeA == null && gif == null) {
        Text(
            text = contenido.texto,
            inlineContent = contenido.inlineContent,
            style = estiloTexto,
            fontSize = tamanoFuente,
            lineHeight = tamanoFuente * 1.45f,
            color = ColorMensajeTexto,
            modifier = modificadorFila.then(modificadorTexto),
        )
    } else {
        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = modificadorFila,
        ) {
            if (respondeA != null) {
                Text(
                    text = stringResource(R.string.chat_respuesta_a, respondeA),
                    style = estiloTexto,
                    fontSize = tamanoFuente * 0.82f,
                    lineHeight = tamanoFuente * 1.12f,
                    color = if (conSombra) ColorRespuestaSuperpuesto else ColorRespuestaChat,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                text = contenido.texto,
                inlineContent = contenido.inlineContent,
                style = estiloTexto,
                fontSize = tamanoFuente,
                lineHeight = tamanoFuente * 1.45f,
                color = ColorMensajeTexto,
                modifier = Modifier.fillMaxWidth().then(modificadorTexto),
            )
            if (gif != null) {
                GifChat(
                    gif = gif,
                    animar = animarGif,
                    tamanoFuente = tamanoFuente,
                    contexto = contexto,
                    conSombra = conSombra,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}

private fun Modifier.barraMencion(color: Color): Modifier = drawBehind {
    if (size.width <= 0f || size.height <= 0f) return@drawBehind
    drawRect(color = color, topLeft = Offset.Zero, size = Size(AnchoBarraMencion.toPx(), size.height))
}

private data class ContenidoMensajeRender(
    val texto: AnnotatedString,
    val inlineContent: Map<String, InlineTextContent>,
)

private fun construirContenidoMensaje(
    mensaje: MensajeChat,
    segmentos: List<Segmento>,
    insigniasResueltas: List<InsigniaResuelta>,
    tamanoFuente: TextUnit,
    contexto: Context,
    etiquetaBot: String,
    anchoEmotePx: Int,
    altoEmotePx: Int,
    tamanoInsigniaPx: Int,
    conSombra: Boolean,
): ContenidoMensajeRender {
    val colorUsuario = colorUsuarioLegible(mensaje.colorUsuario, mensaje.usuario)
    val inlineMap = LinkedHashMap<String, InlineTextContent>()

    val texto = buildAnnotatedString {
        agregarInsigniasAnotadas(
            insignias = insigniasResueltas,
            tamanoFuente = tamanoFuente,
            contexto = contexto,
            tamanoInsigniaPx = tamanoInsigniaPx,
            inlineMap = inlineMap,
        )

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
            if (mensaje.esBot) {
                agregarEtiquetaBotAnotada(
                    etiquetaBot = etiquetaBot,
                    tamanoFuente = tamanoFuente,
                    conSombra = conSombra,
                    inlineMap = inlineMap,
                )
            }
            append(" ")
            withStyle(
                SpanStyle(
                    color = colorUsuario,
                    fontStyle = FontStyle.Italic,
                ),
            ) {
                agregarSegmentosAnotados(
                    segmentos = segmentos,
                    tamanoFuente = tamanoFuente,
                    contexto = contexto,
                    anchoEmotePx = anchoEmotePx,
                    altoEmotePx = altoEmotePx,
                    inlineMap = inlineMap,
                    conSombra = conSombra,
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
            if (mensaje.esBot) {
                agregarEtiquetaBotAnotada(
                    etiquetaBot = etiquetaBot,
                    tamanoFuente = tamanoFuente,
                    conSombra = conSombra,
                    inlineMap = inlineMap,
                )
            }
            withStyle(SpanStyle(color = ColorMensajeTexto)) {
                append(": ")
                agregarSegmentosAnotados(
                    segmentos = segmentos,
                    tamanoFuente = tamanoFuente,
                    contexto = contexto,
                    anchoEmotePx = anchoEmotePx,
                    altoEmotePx = altoEmotePx,
                    inlineMap = inlineMap,
                    conSombra = conSombra,
                )
            }
        }
    }

    return ContenidoMensajeRender(
        texto = texto,
        inlineContent = inlineMap,
    )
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

private fun mensajesEjemploEsquina(): List<MensajeChat> = listOf(
    MensajeChat(
        id = "e-1",
        usuario = "Ana",
        colorUsuario = 0xFFFF6B6B.toInt(),
        insignias = emptyList(),
        segmentos = listOf(Segmento.Texto("Qué buena jugada")),
        esAccion = false,
    ),
    MensajeChat(
        id = "e-2",
        usuario = "Luis",
        colorUsuario = 0xFF4ECDC4.toInt(),
        insignias = emptyList(),
        segmentos = listOf(Segmento.Texto("Saludos desde México, llevo todo el directo")),
        esAccion = false,
    ),
    MensajeChat(
        id = "e-3",
        usuario = "Marta",
        colorUsuario = 0xFFA78BFA.toInt(),
        insignias = emptyList(),
        segmentos = listOf(Segmento.Texto("El mensaje más nuevo queda siempre abajo")),
        esAccion = false,
    ),
)

@Composable
private fun PreviewChatEsquina(esquina: EsquinaChat) {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            PanelChat(
                estado = EstadoChat.Conectado(mensajes = mensajesEjemploEsquina()),
                modo = ModoChat.SUPERPUESTO,
                ancho = AnchoChat.MEDIANO,
                letra = LetraChat.MEDIANA,
                esquina = esquina,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Preview(
    name = "Chat superpuesto · abajo a la derecha",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF1F2937,
)
@Composable
private fun PreviewChatEsquinaAbajoDerecha() = PreviewChatEsquina(EsquinaChat.ABAJO_DERECHA)

@Preview(
    name = "Chat superpuesto · abajo a la izquierda",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF1F2937,
)
@Composable
private fun PreviewChatEsquinaAbajoIzquierda() = PreviewChatEsquina(EsquinaChat.ABAJO_IZQUIERDA)

@Preview(
    name = "Chat superpuesto · arriba a la izquierda",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF1F2937,
)
@Composable
private fun PreviewChatEsquinaArribaIzquierda() = PreviewChatEsquina(EsquinaChat.ARRIBA_IZQUIERDA)

@Preview(
    name = "Chat superpuesto · arriba a la derecha",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF1F2937,
)
@Composable
private fun PreviewChatEsquinaArribaDerecha() = PreviewChatEsquina(EsquinaChat.ARRIBA_DERECHA)
