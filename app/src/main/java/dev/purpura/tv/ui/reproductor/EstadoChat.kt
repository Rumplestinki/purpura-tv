package dev.purpura.tv.ui.reproductor

import androidx.compose.runtime.Immutable
import dev.purpura.tv.datos.chat.MensajeChat

enum class ModoChat(val valorPreferencia: String) {
    LADO_A_LADO("lado_a_lado"),
    SUPERPUESTO("superpuesto"),
    OCULTO("oculto"),
    ;

    fun siguiente(): ModoChat = when (this) {
        LADO_A_LADO -> SUPERPUESTO
        SUPERPUESTO -> OCULTO
        OCULTO -> LADO_A_LADO
    }

    companion object {
        const val PREFERENCIAS_NOMBRE = "purpura_chat"
        const val CLAVE_MODO = "chat_modo"

        fun desdeValor(valor: String?): ModoChat =
            entries.firstOrNull { it.valorPreferencia == valor } ?: LADO_A_LADO
    }
}

@Immutable
sealed interface EstadoChat {
    data object Conectando : EstadoChat

    @Immutable
    data class Conectado(
        val mensajes: List<MensajeChat>,
    ) : EstadoChat

    @Immutable
    data class Reconectando(
        val enMs: Long,
        val mensajes: List<MensajeChat>,
    ) : EstadoChat
}
