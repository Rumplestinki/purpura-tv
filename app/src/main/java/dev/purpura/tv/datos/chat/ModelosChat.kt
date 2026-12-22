package dev.purpura.tv.datos.chat

data class MensajeChat(
    val id: String,
    val usuario: String,
    val colorUsuario: Int?,
    val insignias: List<String>,
    val segmentos: List<Segmento>,
    val esAccion: Boolean,
    val esHistorico: Boolean = false,
)

sealed interface Segmento {
    data class Texto(val texto: String) : Segmento
    data class Emote(val nombre: String, val url: String, val origen: OrigenEmote) : Segmento
}

enum class OrigenEmote { TWITCH, SEVEN_TV, BTTV, FFZ }

sealed interface EventoChat {
    data object Conectando : EventoChat
    data object Conectado : EventoChat
    data class Mensaje(val mensaje: MensajeChat) : EventoChat
    data class Historial(val mensajes: List<MensajeChat>) : EventoChat
    data class Borrado(val idMensaje: String?, val usuario: String?) : EventoChat
    data class Desconectado(val reintentoEnMs: Long) : EventoChat
}

data class CredencialesChat(
    val login: String,
    val accessToken: String,
) {
    override fun toString(): String = "CredencialesChat(login=$login, accessToken=***)"
}
