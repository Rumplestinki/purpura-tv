package dev.purpura.tv.datos.chat

import java.util.Locale

internal object ParserAvisos {

    fun parsearUserNotice(
        linea: LineaIrc,
        buscarEmote: (String) -> Segmento.Emote?,
    ): MensajeIrc.UserNotice? {
        val tags = linea.tags
        val msgId = tags["msg-id"]?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (msgId == "sharedchatnotice") return null

        val aviso = when (msgId) {
            "sub" -> construirSuscripcion(tags, esResub = false)
            "resub" -> construirSuscripcion(tags, esResub = true)
            "primepaidupgrade",
            "giftpaidupgrade",
            "anongiftpaidupgrade",
            -> construirUpgradeSuscripcion(tags)
            "subgift" -> construirRegaloIndividual(tags, anonimo = false)
            "anonsubgift" -> construirRegaloIndividual(tags, anonimo = true)
            "submysterygift" -> construirRegaloMultiple(tags, anonimo = false)
            "anonsubmysterygift" -> construirRegaloMultiple(tags, anonimo = true)
            "viewermilestone" -> construirHitoEspectador(tags)
            "raid" -> construirRaid(tags)
            "announcement" -> AvisoChat.Anuncio(parsearColorAnuncio(tags["msg-param-color"]))
            else -> construirOtro(tags)
        } ?: return null

        val canal = linea.parametros.getOrNull(0).orEmpty().removePrefix("#")
        val login = extraerLoginUserNotice(tags, esRaid = msgId == "raid")
        val usuario = extraerUsuarioUserNotice(tags, login = login, esRaid = msgId == "raid")
        val insignias = ParserIrc.parsearInsignias(tags["badges"])
        val textoUsuario = linea.parametros.getOrNull(1).orEmpty()
        val segmentos = if (textoUsuario.isBlank()) {
            emptyList()
        } else {
            ParserIrc.segmentarTexto(textoUsuario, tags["emotes"], buscarEmote)
        }

        val idRegaloMultiple = tags["msg-param-community-gift-id"]
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "0" }
        val esRegaloMultiple = msgId == "submysterygift" || msgId == "anonsubmysterygift"

        val mensaje = MensajeChat(
            id = construirIdAvisoUserNotice(tags, msgId, login),
            usuario = usuario,
            colorUsuario = ParserIrc.parsearColor(tags["color"]),
            insignias = insignias,
            segmentos = segmentos,
            esAccion = false,
            login = login,
            esBot = BotsConocidos.esBot(login = login, insignias = insignias),
            respondeA = tags["reply-parent-display-name"]?.takeIf { it.isNotBlank() },
            aviso = aviso,
            enviadoEnMs = ParserIrc.parsearHora(tags),
        )

        return MensajeIrc.UserNotice(
            canal = canal,
            mensaje = mensaje,
            idRegaloMultiple = idRegaloMultiple,
            esRegaloMultiple = esRegaloMultiple,
        )
    }

    fun parsearClearChat(linea: LineaIrc): MensajeIrc.ClearChat {
        val canal = linea.parametros.getOrNull(0).orEmpty().removePrefix("#")
        val usuario = linea.parametros.getOrNull(1)?.takeIf { it.isNotEmpty() }
        val duracionSegundos = if (usuario != null) {
            linea.tags["ban-duration"]?.trim()?.toLongOrNull()?.takeIf { it > 0L }
        } else {
            null
        }
        val idAviso = construirIdAvisoClearChat(
            tags = linea.tags,
            canal = canal,
            usuario = usuario,
            duracionSegundos = duracionSegundos,
        )
        return MensajeIrc.ClearChat(
            canal = canal,
            usuario = usuario,
            duracionSegundos = duracionSegundos,
            idAviso = idAviso,
            enviadoEnMs = ParserIrc.parsearHora(linea.tags),
        )
    }

    internal fun parsearPlan(valor: String?): PlanSuscripcion {
        val limpio = valor?.trim().orEmpty()
        return when {
            limpio.equals("Prime", ignoreCase = true) -> PlanSuscripcion.PRIME
            limpio == "2000" -> PlanSuscripcion.NIVEL_2
            limpio == "3000" -> PlanSuscripcion.NIVEL_3
            else -> PlanSuscripcion.NIVEL_1
        }
    }

    internal fun parsearColorAnuncio(valor: String?): ColorAnuncio {
        return when (valor?.trim()?.uppercase(Locale.ROOT)) {
            "BLUE" -> ColorAnuncio.AZUL
            "GREEN" -> ColorAnuncio.VERDE
            "ORANGE" -> ColorAnuncio.NARANJA
            "PURPLE" -> ColorAnuncio.MORADO
            else -> ColorAnuncio.PRINCIPAL
        }
    }

    private fun construirSuscripcion(
        tags: Map<String, String>,
        esResub: Boolean,
    ): AvisoChat.Suscripcion {
        val plan = parsearPlan(tags["msg-param-sub-plan"])
        val mesesAcumulados = enteroPositivo(tags["msg-param-cumulative-months"])
            ?: enteroPositivo(tags["msg-param-months"])
            ?: 1
        val mesesSeguidos = if (esResub && tags["msg-param-should-share-streak"]?.trim() != "0") {
            enteroPositivo(tags["msg-param-streak-months"])
        } else {
            null
        }
        return AvisoChat.Suscripcion(
            plan = plan,
            meses = mesesAcumulados,
            mesesSeguidos = mesesSeguidos,
        )
    }

    private fun construirUpgradeSuscripcion(tags: Map<String, String>): AvisoChat.Suscripcion {
        val plan = parsearPlan(tags["msg-param-sub-plan"])
        val meses = enteroPositivo(tags["msg-param-cumulative-months"]) ?: 1
        return AvisoChat.Suscripcion(
            plan = plan,
            meses = meses,
            mesesSeguidos = null,
        )
    }

    private fun construirRegaloIndividual(
        tags: Map<String, String>,
        anonimo: Boolean,
    ): AvisoChat.RegaloSuscripcion {
        val destinatario = tags["msg-param-recipient-display-name"]?.takeIf { it.isNotBlank() }
            ?: tags["msg-param-recipient-user-name"]?.takeIf { it.isNotBlank() }
        return AvisoChat.RegaloSuscripcion(
            plan = parsearPlan(tags["msg-param-sub-plan"]),
            cantidad = 1,
            destinatario = destinatario,
            anonimo = anonimo,
        )
    }

    private fun construirRegaloMultiple(
        tags: Map<String, String>,
        anonimo: Boolean,
    ): AvisoChat.RegaloSuscripcion {
        val cantidad = enteroPositivo(tags["msg-param-mass-gift-count"]) ?: 1
        return AvisoChat.RegaloSuscripcion(
            plan = parsearPlan(tags["msg-param-sub-plan"]),
            cantidad = cantidad,
            destinatario = null,
            anonimo = anonimo,
        )
    }

    private fun construirHitoEspectador(tags: Map<String, String>): AvisoChat? {
        val categoria = tags["msg-param-category"]?.trim().orEmpty()
        if (categoria.equals("watch-streak", ignoreCase = true)) {
            val directos = enteroPositivo(tags["msg-param-value"]) ?: return null
            return AvisoChat.Racha(directos = directos)
        }
        return construirOtro(tags)
    }

    private fun construirRaid(tags: Map<String, String>): AvisoChat.Raid? {
        val espectadores = enteroPositivo(tags["msg-param-viewerCount"]) ?: return null
        return AvisoChat.Raid(espectadores = espectadores)
    }

    private fun construirOtro(tags: Map<String, String>): AvisoChat.Otro? {
        val texto = tags["system-msg"]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return AvisoChat.Otro(textoTwitch = texto)
    }

    private fun extraerLoginUserNotice(tags: Map<String, String>, esRaid: Boolean): String {
        val loginDirecto = tags["login"]?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (loginDirecto.isNotEmpty()) return loginDirecto
        if (esRaid) {
            return tags["msg-param-login"]?.trim()?.lowercase(Locale.ROOT).orEmpty()
        }
        return ""
    }

    private fun extraerUsuarioUserNotice(
        tags: Map<String, String>,
        login: String,
        esRaid: Boolean,
    ): String {
        tags["display-name"]?.takeIf { it.isNotBlank() }?.let { return it }
        if (esRaid) {
            tags["msg-param-displayName"]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return login
    }

    private fun construirIdAvisoUserNotice(
        tags: Map<String, String>,
        msgId: String,
        login: String,
    ): String {
        tags["id"]?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val ts = tags["tmi-sent-ts"]?.trim().orEmpty()
        val tipo = msgId.ifEmpty { "otro" }
        val autor = login.ifEmpty { "sistema" }
        return if (ts.isNotEmpty()) {
            "usernotice-$tipo-$ts-$autor"
        } else {
            "usernotice-$tipo-$autor"
        }
    }

    private fun construirIdAvisoClearChat(
        tags: Map<String, String>,
        canal: String,
        usuario: String?,
        duracionSegundos: Long?,
    ): String {
        tags["id"]?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val ts = tags["tmi-sent-ts"]?.trim().orEmpty()
        val objetivo = usuario?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: "canal"
        return if (ts.isNotEmpty()) {
            "clearchat-$ts-$objetivo"
        } else {
            "clearchat-$canal-$objetivo-${duracionSegundos ?: "ban"}"
        }
    }

    private fun enteroPositivo(valor: String?): Int? =
        valor?.trim()?.toIntOrNull()?.takeIf { it > 0 }
}

/**
 * Suprime los `subgift`/`anonsubgift` individuales que ya fueron anunciados por un
 * `submysterygift`/`anonsubmysterygift` con el mismo `msg-param-community-gift-id`.
 */
internal class FiltroRegalosMultiples(
    private val capacidad: Int = CAPACIDAD_POR_DEFECTO,
) {
    private val idsAnunciados = LinkedHashSet<String>()

    @Synchronized
    fun debeEmitir(aviso: MensajeIrc.UserNotice): Boolean {
        val idGrupo = aviso.idRegaloMultiple ?: return true
        if (aviso.esRegaloMultiple) {
            if (idGrupo !in idsAnunciados && idsAnunciados.size >= capacidad) {
                val iterador = idsAnunciados.iterator()
                if (iterador.hasNext()) {
                    iterador.next()
                    iterador.remove()
                }
            }
            idsAnunciados.add(idGrupo)
            return true
        }
        if (aviso.mensaje.aviso is AvisoChat.RegaloSuscripcion) {
            return idGrupo !in idsAnunciados
        }
        return true
    }

    companion object {
        private const val CAPACIDAD_POR_DEFECTO = 200
    }
}
