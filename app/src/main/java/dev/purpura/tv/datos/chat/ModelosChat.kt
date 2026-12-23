package dev.purpura.tv.datos.chat

data class MensajeChat(
    val id: String,
    val usuario: String,
    val colorUsuario: Int?,
    val insignias: List<String>,
    val segmentos: List<Segmento>,
    val esAccion: Boolean,
    val esHistorico: Boolean = false,
    val login: String = "",
    val esBot: Boolean = false,
    val respondeA: String? = null,
    val aviso: AvisoChat? = null,
    /** Decidido una sola vez al llegar el mensaje: lo menciona la cuenta conectada o responde a ella. */
    val teMenciona: Boolean = false,
    /** Hora de Twitch (`tmi-sent-ts`), la misma en directo y en el historial. */
    val enviadoEnMs: Long? = null,
)

enum class PlanSuscripcion { PRIME, NIVEL_1, NIVEL_2, NIVEL_3 }

enum class ColorAnuncio { PRINCIPAL, AZUL, VERDE, NARANJA, MORADO }

sealed interface AvisoChat {
    data class Suscripcion(
        val plan: PlanSuscripcion,
        val meses: Int,
        val mesesSeguidos: Int?,
    ) : AvisoChat

    data class RegaloSuscripcion(
        val plan: PlanSuscripcion,
        val cantidad: Int,
        val destinatario: String?,
        val anonimo: Boolean,
    ) : AvisoChat

    data class Racha(val directos: Int) : AvisoChat
    data class Raid(val espectadores: Int) : AvisoChat
    data class Anuncio(val color: ColorAnuncio) : AvisoChat

    /** Sin [segundos] es un ban. [otros]: cuántas personas más junta la fila, sin contar la que nombra. */
    data class Sancion(val segundos: Long?, val otros: Int = 0) : AvisoChat

    data object ChatBorrado : AvisoChat
    data class Otro(val textoTwitch: String) : AvisoChat
}

sealed interface Segmento {
    data class Texto(val texto: String) : Segmento
    data class Emote(val nombre: String, val url: String, val origen: OrigenEmote) : Segmento
    /** Cheer de bits: la imagen de su nivel y la cantidad en negrita con [color] (ARGB). */
    data class Bits(val cantidad: Int, val url: String, val color: Int) : Segmento
    /** GIF de Giphy; [descripcion] es el texto que manda Twitch, sin los corchetes. */
    data class Gif(val id: String, val descripcion: String) : Segmento
}

enum class OrigenEmote { TWITCH, SEVEN_TV, BTTV, FFZ }

sealed interface EventoChat {
    data object Conectando : EventoChat
    data object Conectado : EventoChat
    data class Mensaje(val mensaje: MensajeChat) : EventoChat
    data class Historial(val mensajes: List<MensajeChat>) : EventoChat

    /**
     * Lo que dice el historial tras una reconexión. [idsBorrados] son los mensajes que el servicio
     * marca como retirados por la moderación.
     */
    data class Recuperados(
        val mensajes: List<MensajeChat>,
        val idsBorrados: Set<String> = emptySet(),
    ) : EventoChat

    data class Borrado(
        val idMensaje: String?,
        val usuario: String?,
        val enviadoEnMs: Long? = null,
    ) : EventoChat

    data class Desconectado(val reintentoEnMs: Long) : EventoChat
}

data class CredencialesChat(
    val login: String,
    val accessToken: String,
) {
    override fun toString(): String = "CredencialesChat(login=$login, accessToken=***)"
}
