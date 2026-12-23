package dev.purpura.tv.datos.chat

import java.util.Locale

data class LineaIrc(
    val tags: Map<String, String>,
    val prefijo: String?,
    val comando: String,
    val parametros: List<String>,
)

sealed interface MensajeIrc {
    data class PrivMsg(val canal: String, val mensaje: MensajeChat) : MensajeIrc
    data class UserNotice(
        val canal: String,
        val mensaje: MensajeChat,
        val idRegaloMultiple: String? = null,
        val esRegaloMultiple: Boolean = false,
    ) : MensajeIrc
    data class RoomState(val canal: String, val roomId: String?) : MensajeIrc
    data class ClearMsg(val canal: String, val idMensaje: String?, val usuario: String?) : MensajeIrc
    data class ClearChat(
        val canal: String,
        val usuario: String?,
        val duracionSegundos: Long? = null,
        val idAviso: String = "",
        val enviadoEnMs: Long? = null,
    ) : MensajeIrc {
        fun aMensajeAviso(): MensajeChat {
            val aviso = if (usuario != null) {
                AvisoChat.Sancion(segundos = duracionSegundos)
            } else {
                AvisoChat.ChatBorrado
            }
            return MensajeChat(
                id = idAviso,
                usuario = usuario.orEmpty(),
                colorUsuario = null,
                insignias = emptyList(),
                segmentos = emptyList(),
                esAccion = false,
                login = usuario?.lowercase(Locale.ROOT).orEmpty(),
                aviso = aviso,
                enviadoEnMs = enviadoEnMs,
            )
        }
    }
    data object Reconnect : MensajeIrc
    data class Ping(val payload: String?) : MensajeIrc
    data class Notice(val canal: String?, val idMensaje: String?, val texto: String) : MensajeIrc
    data class Otro(val linea: LineaIrc) : MensajeIrc
}

object ParserIrc {

    private const val PREFIJO_ACCION = "\u0001ACTION "
    private const val SUFIJO_CTCP = '\u0001'
    private const val PARTES_ETIQUETA_GIF = 3
    private val ID_GIF_VALIDO = Regex("[A-Za-z0-9]{1,64}")

    fun parsearLinea(lineaCruda: String): LineaIrc? {
        val linea = lineaCruda.trimEnd('\r', '\n')
        if (linea.isBlank()) return null

        var pos = 0
        val longitud = linea.length

        // 1. Tags IRCv3 opcionales
        val tags: Map<String, String> = if (linea[pos] == '@') {
            val finTags = linea.indexOf(' ', startIndex = 1)
            if (finTags == -1) return null
            val mapa = parsearTags(linea.substring(1, finTags))
            pos = finTags + 1
            mapa
        } else {
            emptyMap()
        }

        while (pos < longitud && linea[pos] == ' ') pos++
        if (pos >= longitud) return null

        // 2. Prefijo opcional
        val prefijo: String? = if (linea[pos] == ':') {
            val finPrefijo = linea.indexOf(' ', startIndex = pos + 1)
            if (finPrefijo == -1) return null
            val extraido = linea.substring(pos + 1, finPrefijo)
            pos = finPrefijo + 1
            extraido
        } else {
            null
        }

        while (pos < longitud && linea[pos] == ' ') pos++
        if (pos >= longitud) return null

        // 3. Comando
        val finComando = linea.indexOf(' ', startIndex = pos)
        val comando = if (finComando == -1) {
            val cmd = linea.substring(pos)
            pos = longitud
            cmd
        } else {
            val cmd = linea.substring(pos, finComando)
            pos = finComando + 1
            cmd
        }
        if (comando.isEmpty()) return null

        // 4. Parámetros
        val parametros = mutableListOf<String>()
        while (pos < longitud) {
            while (pos < longitud && linea[pos] == ' ') pos++
            if (pos >= longitud) break
            if (linea[pos] == ':') {
                parametros.add(linea.substring(pos + 1))
                break
            }
            val finParam = linea.indexOf(' ', startIndex = pos)
            if (finParam == -1) {
                parametros.add(linea.substring(pos))
                break
            } else {
                parametros.add(linea.substring(pos, finParam))
                pos = finParam + 1
            }
        }

        return LineaIrc(
            tags = tags,
            prefijo = prefijo,
            comando = comando,
            parametros = parametros,
        )
    }

    fun parsear(
        lineaCruda: String,
        buscarEmote: (String) -> Segmento.Emote? = { null },
        buscarBits: (String) -> Segmento.Bits? = { null },
        miLogin: String? = null,
    ): MensajeIrc? {
        val linea = parsearLinea(lineaCruda) ?: return null
        return when (linea.comando.uppercase()) {
            "PRIVMSG" -> construirPrivMsg(linea, buscarEmote, buscarBits, miLogin)
            "USERNOTICE" -> ParserAvisos.parsearUserNotice(linea, buscarEmote)
            "ROOMSTATE" -> MensajeIrc.RoomState(
                canal = linea.parametros.getOrNull(0).orEmpty().removePrefix("#"),
                roomId = linea.tags["room-id"]?.takeIf { it.isNotEmpty() },
            )
            "CLEARMSG" -> MensajeIrc.ClearMsg(
                canal = linea.parametros.getOrNull(0).orEmpty().removePrefix("#"),
                idMensaje = linea.tags["target-msg-id"]?.takeIf { it.isNotEmpty() },
                usuario = linea.tags["login"]?.takeIf { it.isNotEmpty() },
            )
            "CLEARCHAT" -> ParserAvisos.parsearClearChat(linea)
            "RECONNECT" -> MensajeIrc.Reconnect
            "PING" -> MensajeIrc.Ping(
                payload = linea.parametros.firstOrNull()?.takeIf { it.isNotEmpty() },
            )
            "NOTICE" -> MensajeIrc.Notice(
                canal = linea.parametros.getOrNull(0)?.removePrefix("#")?.takeIf { it.isNotEmpty() && it != "*" },
                idMensaje = linea.tags["msg-id"]?.takeIf { it.isNotEmpty() },
                texto = linea.parametros.getOrNull(1).orEmpty(),
            )
            else -> MensajeIrc.Otro(linea)
        }
    }

    fun parsear(lineaCruda: String, proveedorEmotes: ProveedorEmotes): MensajeIrc? =
        parsear(lineaCruda, proveedorEmotes::buscar)

    fun desescaparTag(valor: String): String {
        if ('\\' !in valor) return valor
        val resultado = StringBuilder(valor.length)
        var i = 0
        while (i < valor.length) {
            val c = valor[i]
            if (c == '\\') {
                if (i + 1 < valor.length) {
                    i++
                    when (val siguiente = valor[i]) {
                        ':' -> resultado.append(';')
                        's' -> resultado.append(' ')
                        '\\' -> resultado.append('\\')
                        'r' -> resultado.append('\r')
                        'n' -> resultado.append('\n')
                        else -> resultado.append(siguiente)
                    }
                }
            } else {
                resultado.append(c)
            }
            i++
        }
        return resultado.toString()
    }

    fun parsearColor(valor: String?): Int? {
        if (valor.isNullOrEmpty() || valor.length != 7 || valor[0] != '#') return null
        for (i in 1..6) {
            val c = valor[i]
            val esHex = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
            if (!esHex) return null
        }
        val rgb = valor.substring(1).toInt(16)
        return (0xFF shl 24) or rgb
    }

    internal fun parsearHora(tags: Map<String, String>): Long? =
        tags["tmi-sent-ts"]?.trim()?.toLongOrNull()?.takeIf { it > 0L }

    fun parsearInsignias(valor: String?): List<String> {
        if (valor.isNullOrBlank()) return emptyList()
        return valor.split(',').filter { it.isNotBlank() }
    }

    fun segmentarTexto(
        texto: String,
        tagEmotes: String?,
        buscarEmote: (String) -> Segmento.Emote? = { null },
        buscarBits: (String) -> Segmento.Bits? = { null },
        tagGifs: String? = null,
    ): List<Segmento> {
        if (texto.isEmpty()) return emptyList()

        val totalCodePoints = texto.codePointCount(0, texto.length)
        val offsets = IntArray(totalCodePoints + 1)
        var charIdx = 0
        var cpIdx = 0
        while (charIdx < texto.length) {
            offsets[cpIdx] = charIdx
            charIdx += Character.charCount(texto.codePointAt(charIdx))
            cpIdx++
        }
        offsets[totalCodePoints] = texto.length

        val rangoGif = parsearRangoGif(tagGifs, texto, offsets)
        val rangos = (listOfNotNull(rangoGif) + parsearRangosTwitch(tagEmotes, totalCodePoints))
            .sortedBy { it.inicioCp }
        val segmentos = mutableListOf<Segmento>()

        var cursorCp = 0
        for (rango in rangos) {
            if (rango.inicioCp < cursorCp) continue
            if (rango.inicioCp > cursorCp) {
                val textoIntermedio = texto.substring(offsets[cursorCp], offsets[rango.inicioCp])
                agregarSegmentosTerceros(textoIntermedio, buscarEmote, buscarBits, segmentos)
            }
            segmentos.add(rango.segmento(texto.substring(offsets[rango.inicioCp], offsets[rango.finCp + 1])))
            cursorCp = rango.finCp + 1
        }

        if (cursorCp < totalCodePoints) {
            val textoRestante = texto.substring(offsets[cursorCp], offsets[totalCodePoints])
            agregarSegmentosTerceros(textoRestante, buscarEmote, buscarBits, segmentos)
        }

        return segmentos
    }

    internal fun urlEmoteTwitch(id: String): String =
        "https://static-cdn.jtvnw.net/emoticons/v2/$id/default/dark/2.0"

    private fun construirPrivMsg(
        linea: LineaIrc,
        buscarEmote: (String) -> Segmento.Emote?,
        buscarBits: (String) -> Segmento.Bits?,
        miLogin: String?,
    ): MensajeIrc.PrivMsg {
        val canal = linea.parametros.getOrNull(0).orEmpty().removePrefix("#")
        val cuerpoCrudo = linea.parametros.getOrNull(1).orEmpty()

        val esAccion = cuerpoCrudo.startsWith(PREFIJO_ACCION)
        val cuerpoLimpio = if (esAccion) {
            cuerpoCrudo.removePrefix(PREFIJO_ACCION).let { interior ->
                if (interior.endsWith(SUFIJO_CTCP)) interior.dropLast(1) else interior
            }
        } else {
            cuerpoCrudo
        }

        val loginPrefijo = extraerLogin(linea.prefijo)
        val login = loginPrefijo.ifEmpty { linea.tags["login"].orEmpty() }.trim().lowercase(Locale.ROOT)
        val usuario = linea.tags["display-name"]?.takeIf { it.isNotBlank() } ?: loginPrefijo.ifEmpty { login }
        val insignias = parsearInsignias(linea.tags["badges"])
        val respondeA = linea.tags["reply-parent-display-name"]?.takeIf { it.isNotBlank() }
        // Sin la etiqueta `bits` nadie ha pagado: «Cheer200» escrito a mano sigue siendo texto
        val trajoBits = (linea.tags["bits"]?.trim()?.toIntOrNull() ?: 0) > 0

        val mensaje = MensajeChat(
            id = linea.tags["id"].orEmpty(),
            usuario = usuario,
            colorUsuario = parsearColor(linea.tags["color"]),
            insignias = insignias,
            segmentos = segmentarTexto(
                cuerpoLimpio,
                linea.tags["emotes"],
                buscarEmote,
                if (trajoBits) buscarBits else { _ -> null },
                linea.tags["gifs"],
            ),
            esAccion = esAccion,
            login = login,
            esBot = BotsConocidos.esBot(login = login, insignias = insignias),
            respondeA = respondeA,
            teMenciona = Menciones.teMenciona(
                miLogin = miLogin,
                loginAutor = login,
                texto = cuerpoLimpio,
                loginRespondido = linea.tags["reply-parent-user-login"],
            ),
            enviadoEnMs = parsearHora(linea.tags),
        )
        return MensajeIrc.PrivMsg(canal = canal, mensaje = mensaje)
    }

    private fun extraerLogin(prefijo: String?): String {
        if (prefijo.isNullOrEmpty()) return ""
        val fin = prefijo.indexOf('!')
        return if (fin == -1) prefijo else prefijo.substring(0, fin)
    }

    private fun parsearTags(bloqueTags: String): Map<String, String> {
        if (bloqueTags.isEmpty()) return emptyMap()
        val mapa = LinkedHashMap<String, String>()
        var inicio = 0
        while (inicio <= bloqueTags.length) {
            val fin = bloqueTags.indexOf(';', startIndex = inicio).let {
                if (it == -1) bloqueTags.length else it
            }
            if (fin > inicio) {
                val separador = bloqueTags.indexOf('=', startIndex = inicio)
                if (separador != -1 && separador < fin) {
                    val clave = bloqueTags.substring(inicio, separador)
                    val valor = desescaparTag(bloqueTags.substring(separador + 1, fin))
                    mapa[clave] = valor
                } else {
                    mapa[bloqueTags.substring(inicio, fin)] = ""
                }
            }
            inicio = fin + 1
        }
        return mapa
    }

    /** Trozo del mensaje, en puntos de código, que Twitch marca para cambiarlo por una imagen. */
    private class RangoTwitch(
        val inicioCp: Int,
        val finCp: Int,
        val segmento: (texto: String) -> Segmento,
    )

    /**
     * Etiqueta `gifs`: `inicio-fin|idGiphy|url`. No está documentada: ante cualquier cosa rara
     * devuelve null y el mensaje se queda como texto. La URL no se usa: pesa mucho y rastrea.
     */
    private fun parsearRangoGif(tagGifs: String?, texto: String, offsets: IntArray): RangoTwitch? {
        if (tagGifs.isNullOrBlank()) return null
        val partes = tagGifs.split('|', limit = PARTES_ETIQUETA_GIF)
        if (partes.size != PARTES_ETIQUETA_GIF) return null
        val (posiciones, id) = partes
        if (!ID_GIF_VALIDO.matches(id)) return null
        val (inicio, fin) = parsearPosiciones(posiciones, totalCodePoints = offsets.size - 1) ?: return null

        val marcado = texto.substring(offsets[inicio], offsets[fin + 1])
        if (!marcado.startsWith('[') || !marcado.endsWith(']')) return null
        val descripcion = marcado.removeSurrounding("[", "]").trim()
        if (descripcion.isEmpty()) return null
        return RangoTwitch(inicio, fin) { Segmento.Gif(id = id, descripcion = descripcion) }
    }

    /** `inicio-fin`, ambos incluidos; null si no es un rango o se sale del texto. */
    private fun parsearPosiciones(rango: String, totalCodePoints: Int): Pair<Int, Int>? {
        val sepGuion = rango.indexOf('-')
        if (sepGuion <= 0) return null
        val inicio = rango.substring(0, sepGuion).toIntOrNull() ?: return null
        val fin = rango.substring(sepGuion + 1).toIntOrNull() ?: return null
        return if (inicio >= 0 && fin >= inicio && fin < totalCodePoints) inicio to fin else null
    }

    private fun parsearRangosTwitch(
        tagEmotes: String?,
        totalCodePoints: Int,
    ): List<RangoTwitch> {
        if (tagEmotes.isNullOrBlank()) return emptyList()
        val rangos = mutableListOf<RangoTwitch>()
        for (entrada in tagEmotes.split('/')) {
            val sepId = entrada.indexOf(':')
            if (sepId <= 0) continue
            val id = entrada.substring(0, sepId)
            val posiciones = entrada.substring(sepId + 1)
            for (rangoStr in posiciones.split(',')) {
                val (inicio, fin) = parsearPosiciones(rangoStr, totalCodePoints) ?: continue
                rangos.add(
                    RangoTwitch(inicio, fin) { nombre ->
                        Segmento.Emote(nombre = nombre, url = urlEmoteTwitch(id), origen = OrigenEmote.TWITCH)
                    },
                )
            }
        }
        return rangos
    }

    private fun agregarSegmentosTerceros(
        texto: String,
        buscarEmote: (String) -> Segmento.Emote?,
        buscarBits: (String) -> Segmento.Bits?,
        destino: MutableList<Segmento>,
    ) {
        var i = 0
        while (i < texto.length) {
            if (texto[i].isWhitespace()) {
                val inicio = i
                while (i < texto.length && texto[i].isWhitespace()) i++
                agregarTextoContiguo(destino, texto.substring(inicio, i))
            } else {
                val inicio = i
                while (i < texto.length && !texto[i].isWhitespace()) i++
                val palabra = texto.substring(inicio, i)
                val emote = buscarEmote(palabra)
                val bits = if (emote == null) buscarBits(palabra) else null
                if (emote != null) {
                    destino.add(emote)
                } else if (bits != null) {
                    destino.add(bits)
                } else {
                    agregarTextoContiguo(destino, palabra)
                }
            }
        }
    }

    private fun agregarTextoContiguo(destino: MutableList<Segmento>, fragmento: String) {
        if (fragmento.isEmpty()) return
        val ultimo = destino.lastOrNull()
        if (ultimo is Segmento.Texto) {
            destino[destino.lastIndex] = Segmento.Texto(ultimo.texto + fragmento)
        } else {
            destino.add(Segmento.Texto(fragmento))
        }
    }
}
