package dev.purpura.tv.ui.reproductor

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.chat.AvisoChat
import dev.purpura.tv.datos.chat.ColorAnuncio
import dev.purpura.tv.datos.chat.MensajeChat
import dev.purpura.tv.datos.chat.PlanSuscripcion
import dev.purpura.tv.datos.chat.Segmento
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.PurpuraTvTheme

internal const val TIPO_MENSAJE_CHAT = "mensaje"
internal const val TIPO_SEPARADOR_CHAT = "separador"
internal const val TIPO_AVISO_TARJETA_CHAT = "aviso_tarjeta"
internal const val TIPO_AVISO_DISCRETO_CHAT = "aviso_discreto"

private const val CLAVE_INLINE_ICONO_AVISO = "icono_aviso"
private const val FACTOR_ICONO_AVISO = 1.12f
private const val FACTOR_TINTE_TARJETA = 0.14f
private const val FACTOR_ACLARADO_SUPERPUESTO = 0.45f
private val ANCHO_BARRA_IZQUIERDA = 3.dp
private val FormaTarjetaAviso = RoundedCornerShape(4.dp)

internal val ColorAvisoRacha = Color(0xFFF97316)
internal val ColorAvisoAnuncioAzul = Color(0xFF3B82F6)
internal val ColorAvisoAnuncioVerde = Color(0xFF22C55E)
internal val ColorAvisoAnuncioNaranja = Color(0xFFF97316)
internal val ColorAvisoAnuncioMorado = Color(0xFF8B5CF6)
internal val ColorAvisoModeracion = Color(0xFFE57373)

@Immutable
internal data class AspectoAvisoChat(
    @param:DrawableRes val iconoRes: Int,
    val color: Color,
    val esDiscreto: Boolean,
)

internal fun tipoContenidoMensaje(mensaje: MensajeChat): String = when (mensaje.aviso) {
    null -> TIPO_MENSAJE_CHAT
    is AvisoChat.Sancion,
    AvisoChat.ChatBorrado,
    -> TIPO_AVISO_DISCRETO_CHAT
    else -> TIPO_AVISO_TARJETA_CHAT
}

internal fun aspectoAvisoChat(
    aviso: AvisoChat,
    colorAcentoApp: Color,
): AspectoAvisoChat = when (aviso) {
    is AvisoChat.Suscripcion -> AspectoAvisoChat(
        iconoRes = R.drawable.ic_aviso_suscripcion,
        color = colorAcentoApp,
        esDiscreto = false,
    )
    is AvisoChat.RegaloSuscripcion -> AspectoAvisoChat(
        iconoRes = R.drawable.ic_aviso_regalo,
        color = colorAcentoApp,
        esDiscreto = false,
    )
    is AvisoChat.Racha -> AspectoAvisoChat(
        iconoRes = R.drawable.ic_aviso_racha,
        color = ColorAvisoRacha,
        esDiscreto = false,
    )
    is AvisoChat.Raid -> AspectoAvisoChat(
        iconoRes = R.drawable.ic_aviso_raid,
        color = colorAcentoApp,
        esDiscreto = false,
    )
    is AvisoChat.Anuncio -> AspectoAvisoChat(
        iconoRes = R.drawable.ic_aviso_anuncio,
        color = when (aviso.color) {
            ColorAnuncio.PRINCIPAL -> colorAcentoApp
            ColorAnuncio.AZUL -> ColorAvisoAnuncioAzul
            ColorAnuncio.VERDE -> ColorAvisoAnuncioVerde
            ColorAnuncio.NARANJA -> ColorAvisoAnuncioNaranja
            ColorAnuncio.MORADO -> ColorAvisoAnuncioMorado
        },
        esDiscreto = false,
    )
    is AvisoChat.Sancion,
    AvisoChat.ChatBorrado,
    -> AspectoAvisoChat(
        iconoRes = R.drawable.ic_aviso_moderacion,
        color = ColorAvisoModeracion,
        esDiscreto = true,
    )
    is AvisoChat.Otro -> AspectoAvisoChat(
        iconoRes = R.drawable.ic_aviso_info,
        color = colorAcentoApp,
        esDiscreto = false,
    )
}

internal fun mezclarFondoAviso(
    base: Color,
    acento: Color,
    factor: Float = FACTOR_TINTE_TARJETA,
): Color {
    val t = factor.coerceIn(0f, 1f)
    return Color(
        red = base.red + (acento.red - base.red) * t,
        green = base.green + (acento.green - base.green) * t,
        blue = base.blue + (acento.blue - base.blue) * t,
        alpha = 1f,
    )
}

internal fun colorAvisoSobreVideo(color: Color): Color =
    mezclarFondoAviso(
        base = color,
        acento = Color.White,
        factor = FACTOR_ACLARADO_SUPERPUESTO,
    )

@Composable
internal fun FilaAvisoChat(
    mensaje: MensajeChat,
    aviso: AvisoChat,
    tamanoFuente: TextUnit,
    contexto: Context,
    recursosAviso: ProveedorTextosAviso,
    insigniasUrls: Map<String, String>,
    etiquetaBot: String,
    anchoEmotePx: Int,
    altoEmotePx: Int,
    tamanoInsigniaPx: Int,
    conSombra: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorAcento = AcentoPurpura
    val aspecto = remember(aviso, colorAcento) {
        aspectoAvisoChat(aviso = aviso, colorAcentoApp = colorAcento)
    }

    if (aspecto.esDiscreto) {
        FilaAvisoDiscreto(
            mensaje = mensaje,
            aviso = aviso,
            aspecto = aspecto,
            tamanoFuente = tamanoFuente,
            recursosAviso = recursosAviso,
            conSombra = conSombra,
            modifier = modifier,
        )
        return
    }

    val esAnuncio = aviso is AvisoChat.Anuncio
    val insigniasResueltas = remember(esAnuncio, mensaje.insignias, insigniasUrls) {
        if (esAnuncio) {
            resolverInsigniasFila(mensaje.insignias, insigniasUrls)
        } else {
            emptyList()
        }
    }

    val contenido = remember(
        mensaje,
        aviso,
        aspecto,
        tamanoFuente,
        contexto,
        recursosAviso,
        insigniasResueltas,
        etiquetaBot,
        anchoEmotePx,
        altoEmotePx,
        tamanoInsigniaPx,
        conSombra,
    ) {
        construirContenidoAviso(
            mensaje = mensaje,
            aviso = aviso,
            aspecto = aspecto,
            tamanoFuente = tamanoFuente,
            contexto = contexto,
            recursosAviso = recursosAviso,
            insigniasAnuncio = insigniasResueltas,
            etiquetaBot = etiquetaBot,
            anchoEmotePx = anchoEmotePx,
            altoEmotePx = altoEmotePx,
            tamanoInsigniaPx = tamanoInsigniaPx,
            conSombra = conSombra,
        )
    }

    val estiloTexto = if (conSombra) EstiloSombraChat else LocalTextStyle.current

    if (conSombra) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = modifier.fillMaxWidth(),
        ) {
            Text(
                text = contenido.encabezado,
                inlineContent = contenido.inlineEncabezado,
                style = estiloTexto,
                fontSize = tamanoFuente,
                lineHeight = tamanoFuente * 1.4f,
                color = ColorMensajeTexto,
                modifier = Modifier.fillMaxWidth(),
            )
            if (contenido.cuerpo != null) {
                Text(
                    text = contenido.cuerpo,
                    inlineContent = contenido.inlineCuerpo,
                    style = estiloTexto,
                    fontSize = tamanoFuente,
                    lineHeight = tamanoFuente * 1.45f,
                    color = ColorMensajeTexto,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        return
    }

    val fondoSuave = remember(aspecto.color) {
        mezclarFondoAviso(FondoLadoALado, aspecto.color)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(FormaTarjetaAviso)
            .background(fondoSuave)
            .drawBehind {
                if (size.width <= 0f || size.height <= 0f) return@drawBehind
                drawRect(
                    color = aspecto.color,
                    topLeft = Offset.Zero,
                    size = Size(ANCHO_BARRA_IZQUIERDA.toPx(), size.height),
                )
            }
            .padding(start = 11.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = contenido.encabezado,
                inlineContent = contenido.inlineEncabezado,
                style = estiloTexto,
                fontSize = if (esAnuncio) tamanoFuente * 0.92f else tamanoFuente,
                lineHeight = tamanoFuente * 1.38f,
                color = if (esAnuncio) aspecto.color else ColorMensajeTexto,
                modifier = Modifier.fillMaxWidth(),
            )
            if (contenido.cuerpo != null) {
                Text(
                    text = contenido.cuerpo,
                    inlineContent = contenido.inlineCuerpo,
                    style = estiloTexto,
                    fontSize = tamanoFuente,
                    lineHeight = tamanoFuente * 1.42f,
                    color = ColorMensajeTexto,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun FilaAvisoDiscreto(
    mensaje: MensajeChat,
    aviso: AvisoChat,
    aspecto: AspectoAvisoChat,
    tamanoFuente: TextUnit,
    recursosAviso: ProveedorTextosAviso,
    conSombra: Boolean,
    modifier: Modifier = Modifier,
) {
    val tamanoDiscreto = tamanoFuente * 0.88f
    val contenido = remember(mensaje, aviso, aspecto, tamanoDiscreto, recursosAviso) {
        val encabezado = resolverEncabezadoAviso(mensaje, aviso, recursosAviso)
        val inlineMap = mapOf(
            CLAVE_INLINE_ICONO_AVISO to crearInlineIconoAviso(
                iconoRes = aspecto.iconoRes,
                color = aspecto.color,
                tamanoFuente = tamanoDiscreto,
            ),
        )
        val texto = buildAnnotatedString {
            appendInlineContent(CLAVE_INLINE_ICONO_AVISO, "[!]")
            append(" ")
            append(encabezado.texto)
        }
        texto to inlineMap
    }

    Text(
        text = contenido.first,
        inlineContent = contenido.second,
        style = if (conSombra) EstiloSombraChat else LocalTextStyle.current,
        fontSize = tamanoDiscreto,
        lineHeight = tamanoFuente * 1.25f,
        color = aspecto.color,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
    )
}

private data class ContenidoAvisoRender(
    val encabezado: AnnotatedString,
    val inlineEncabezado: Map<String, InlineTextContent>,
    val cuerpo: AnnotatedString?,
    val inlineCuerpo: Map<String, InlineTextContent>,
)

private fun construirContenidoAviso(
    mensaje: MensajeChat,
    aviso: AvisoChat,
    aspecto: AspectoAvisoChat,
    tamanoFuente: TextUnit,
    contexto: Context,
    recursosAviso: ProveedorTextosAviso,
    insigniasAnuncio: List<InsigniaResuelta>,
    etiquetaBot: String,
    anchoEmotePx: Int,
    altoEmotePx: Int,
    tamanoInsigniaPx: Int,
    conSombra: Boolean,
): ContenidoAvisoRender {
    val encabezadoDatos = resolverEncabezadoAviso(mensaje, aviso, recursosAviso)
    val esAnuncio = aviso is AvisoChat.Anuncio
    val tamanoEncabezado = if (esAnuncio && !conSombra) tamanoFuente * 0.92f else tamanoFuente
    val colorDestacado = if (conSombra) colorAvisoSobreVideo(aspecto.color) else aspecto.color

    val inlineEncabezado = mapOf(
        CLAVE_INLINE_ICONO_AVISO to crearInlineIconoAviso(
            iconoRes = aspecto.iconoRes,
            color = colorDestacado,
            tamanoFuente = tamanoEncabezado,
        ),
    )

    val textoEncabezado = buildAnnotatedString {
        appendInlineContent(CLAVE_INLINE_ICONO_AVISO, "[*]")
        append(" ")
        if (encabezadoDatos.autorNegrita != null) {
            val colorAutor = when {
                conSombra -> colorDestacado
                encabezadoDatos.esAutorAnonimo -> ColorMensajeTexto
                else -> colorUsuarioLegible(mensaje.colorUsuario, mensaje.usuario)
            }
            withStyle(SpanStyle(color = colorAutor, fontWeight = FontWeight.Bold)) {
                append(encabezadoDatos.autorNegrita)
            }
            append(" ")
        }
        val estiloTexto = if (esAnuncio) {
            SpanStyle(color = colorDestacado, fontWeight = FontWeight.Bold)
        } else {
            SpanStyle(color = ColorMensajeTexto)
        }
        withStyle(estiloTexto) {
            append(encabezadoDatos.texto)
        }
    }

    val haySegmentos = tieneCuerpoVisible(mensaje.segmentos)
    val mostrarCuerpo = haySegmentos || (esAnuncio && mensaje.usuario.isNotBlank())
    if (!mostrarCuerpo) {
        return ContenidoAvisoRender(
            encabezado = textoEncabezado,
            inlineEncabezado = inlineEncabezado,
            cuerpo = null,
            inlineCuerpo = emptyMap(),
        )
    }

    val inlineCuerpo = LinkedHashMap<String, InlineTextContent>()
    val textoCuerpo = buildAnnotatedString {
        if (esAnuncio) {
            agregarInsigniasAnotadas(
                insignias = insigniasAnuncio,
                tamanoFuente = tamanoFuente,
                contexto = contexto,
                tamanoInsigniaPx = tamanoInsigniaPx,
                inlineMap = inlineCuerpo,
            )
            if (mensaje.usuario.isNotBlank()) {
                val colorAutor = colorUsuarioLegible(mensaje.colorUsuario, mensaje.usuario)
                withStyle(SpanStyle(color = colorAutor, fontWeight = FontWeight.Bold)) {
                    append(mensaje.usuario)
                }
                if (mensaje.esBot) {
                    agregarEtiquetaBotAnotada(
                        etiquetaBot = etiquetaBot,
                        tamanoFuente = tamanoFuente,
                        conSombra = conSombra,
                        inlineMap = inlineCuerpo,
                    )
                }
                if (haySegmentos) {
                    withStyle(SpanStyle(color = ColorMensajeTexto)) {
                        append(": ")
                    }
                }
            }
        }
        if (haySegmentos) {
            withStyle(SpanStyle(color = ColorMensajeTexto)) {
                agregarSegmentosAnotados(
                    segmentos = mensaje.segmentos,
                    tamanoFuente = tamanoFuente,
                    contexto = contexto,
                    anchoEmotePx = anchoEmotePx,
                    altoEmotePx = altoEmotePx,
                    inlineMap = inlineCuerpo,
                    conSombra = conSombra,
                )
            }
        }
    }

    return ContenidoAvisoRender(
        encabezado = textoEncabezado,
        inlineEncabezado = inlineEncabezado,
        cuerpo = textoCuerpo,
        inlineCuerpo = inlineCuerpo,
    )
}

private fun crearInlineIconoAviso(
    @DrawableRes iconoRes: Int,
    color: Color,
    tamanoFuente: TextUnit,
): InlineTextContent {
    val lado = tamanoFuente * FACTOR_ICONO_AVISO
    return InlineTextContent(
        placeholder = Placeholder(
            width = lado,
            height = lado,
            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
        ),
    ) {
        Icon(
            painter = painterResource(id = iconoRes),
            contentDescription = null,
            tint = color,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun mensajesEjemploAvisos(): List<MensajeChat> = listOf(
    MensajeChat(
        id = "p-sub-prime",
        usuario = "Ana",
        colorUsuario = 0xFF38BDF8.toInt(),
        insignias = emptyList(),
        segmentos = emptyList(),
        esAccion = false,
        aviso = AvisoChat.Suscripcion(
            plan = PlanSuscripcion.PRIME,
            meses = 1,
            mesesSeguidos = null,
        ),
    ),
    MensajeChat(
        id = "p-resub",
        usuario = "Carlos",
        colorUsuario = 0xFF34D399.toInt(),
        insignias = emptyList(),
        segmentos = listOf(Segmento.Texto("¡Gran directo hoy, seguimos sumando meses!")),
        esAccion = false,
        aviso = AvisoChat.Suscripcion(
            plan = PlanSuscripcion.NIVEL_1,
            meses = 14,
            mesesSeguidos = 3,
        ),
    ),
    MensajeChat(
        id = "p-regalo-uno",
        usuario = "Sofía",
        colorUsuario = 0xFFF472B6.toInt(),
        insignias = emptyList(),
        segmentos = emptyList(),
        esAccion = false,
        aviso = AvisoChat.RegaloSuscripcion(
            plan = PlanSuscripcion.NIVEL_1,
            cantidad = 1,
            destinatario = "Luis",
            anonimo = false,
        ),
    ),
    MensajeChat(
        id = "p-regalo-masivo",
        usuario = "AnAnonymousGifter",
        login = LOGIN_REGALADOR_ANONIMO,
        colorUsuario = null,
        insignias = emptyList(),
        segmentos = emptyList(),
        esAccion = false,
        aviso = AvisoChat.RegaloSuscripcion(
            plan = PlanSuscripcion.NIVEL_1,
            cantidad = 50,
            destinatario = null,
            anonimo = true,
        ),
    ),
    MensajeChat(
        id = "p-racha",
        usuario = "Mateo",
        colorUsuario = 0xFFFFD166.toInt(),
        insignias = emptyList(),
        segmentos = listOf(Segmento.Texto("Aquí desde temprano sin faltar ni uno")),
        esAccion = false,
        aviso = AvisoChat.Racha(directos = 5),
    ),
    MensajeChat(
        id = "p-raid",
        usuario = "CanalAmigo",
        colorUsuario = 0xFFA78BFA.toInt(),
        insignias = emptyList(),
        segmentos = emptyList(),
        esAccion = false,
        aviso = AvisoChat.Raid(espectadores = 1_234),
    ),
    MensajeChat(
        id = "p-anuncio-principal",
        usuario = "ModCentral",
        colorUsuario = 0xFF34D399.toInt(),
        insignias = listOf("moderator/1"),
        segmentos = listOf(Segmento.Texto("Recuerden seguir las reglas del chat y disfrutar el directo.")),
        esAccion = false,
        aviso = AvisoChat.Anuncio(color = ColorAnuncio.PRINCIPAL),
    ),
    MensajeChat(
        id = "p-anuncio-azul",
        usuario = "ModAzul",
        colorUsuario = 0xFF38BDF8.toInt(),
        insignias = listOf("moderator/1", "subscriber/12"),
        segmentos = listOf(Segmento.Texto("Sorteo activo con el comando !sorteo")),
        esAccion = false,
        aviso = AvisoChat.Anuncio(color = ColorAnuncio.AZUL),
    ),
    MensajeChat(
        id = "p-timeout",
        usuario = "Ana",
        login = "ana",
        colorUsuario = null,
        insignias = emptyList(),
        segmentos = emptyList(),
        esAccion = false,
        aviso = AvisoChat.Sancion(segundos = 600L),
    ),
    MensajeChat(
        id = "p-ban",
        usuario = "SpamBot99",
        login = "spambot99",
        colorUsuario = null,
        insignias = emptyList(),
        segmentos = emptyList(),
        esAccion = false,
        aviso = AvisoChat.Sancion(segundos = null),
    ),
    MensajeChat(
        id = "p-chat-borrado",
        usuario = "",
        colorUsuario = null,
        insignias = emptyList(),
        segmentos = emptyList(),
        esAccion = false,
        aviso = AvisoChat.ChatBorrado,
    ),
    MensajeChat(
        id = "p-otro",
        usuario = "Elena",
        colorUsuario = null,
        insignias = emptyList(),
        segmentos = emptyList(),
        esAccion = false,
        aviso = AvisoChat.Otro(textoTwitch = "Elena compartió un logro especial de la comunidad"),
    ),
    MensajeChat(
        id = "p-bot",
        usuario = "Nightbot",
        login = "nightbot",
        colorUsuario = 0xFF4ECDC4.toInt(),
        insignias = listOf("moderator/1"),
        segmentos = listOf(Segmento.Texto("Horario de directos: lunes a viernes a las 19:00.")),
        esAccion = false,
        esBot = true,
    ),
    MensajeChat(
        id = "p-respuesta",
        usuario = "Diego",
        colorUsuario = 0xFFFB923C.toInt(),
        insignias = listOf("vip/1", "subscriber/6"),
        segmentos = listOf(Segmento.Texto("Totalmente de acuerdo, esa jugada fue increíble")),
        esAccion = false,
        respondeA = "Ana",
    ),
)

@Preview(
    name = "Chat lado a lado · avisos, bot y respuesta",
    widthDp = 420,
    heightDp = 960,
    showBackground = true,
    backgroundColor = 0xFF0E0E10,
)
@Composable
private fun PreviewChatAvisosLadoALado() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            PanelChat(
                estado = EstadoChat.Conectado(mensajes = mensajesEjemploAvisos()),
                modo = ModoChat.LADO_A_LADO,
                ancho = AnchoChat.GRANDE,
                letra = LetraChat.MEDIANA,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Preview(
    name = "Chat superpuesto · avisos sin fondo",
    widthDp = 960,
    heightDp = 720,
    showBackground = true,
    backgroundColor = 0xFF1F2937,
)
@Composable
private fun PreviewChatAvisosSuperpuesto() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            PanelChat(
                estado = EstadoChat.Conectado(mensajes = mensajesEjemploAvisos()),
                modo = ModoChat.SUPERPUESTO,
                ancho = AnchoChat.MEDIANO,
                letra = LetraChat.MEDIANA,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Preview(
    name = "Chat chico + letra grande · ajuste de líneas",
    widthDp = 320,
    heightDp = 720,
    showBackground = true,
    backgroundColor = 0xFF0E0E10,
)
@Composable
private fun PreviewChatChicoLetraGrande() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            PanelChat(
                estado = EstadoChat.Conectado(mensajes = mensajesEjemploAvisos()),
                modo = ModoChat.LADO_A_LADO,
                ancho = AnchoChat.CHICO,
                letra = LetraChat.GRANDE,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
