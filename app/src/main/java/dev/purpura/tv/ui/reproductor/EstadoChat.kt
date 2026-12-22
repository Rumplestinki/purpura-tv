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

enum class AnchoChat(
    val valorPreferencia: String,
    val fraccionPantalla: Float,
) {
    CHICO("chico", 0.22f),
    MEDIANO("mediano", 0.28f),
    GRANDE("grande", 0.36f),
    ;

    fun siguiente(): AnchoChat = when (this) {
        CHICO -> MEDIANO
        MEDIANO -> GRANDE
        GRANDE -> CHICO
    }

    companion object {
        const val CLAVE_ANCHO = "chat_ancho"

        fun desdeValor(valor: String?): AnchoChat =
            entries.firstOrNull { it.valorPreferencia == valor } ?: MEDIANO
    }
}

enum class LetraChat(
    val valorPreferencia: String,
    val factorEscala: Float,
) {
    CHICA("chica", 0.85f),
    MEDIANA("mediana", 1f),
    GRANDE("grande", 1.3f),
    ;

    fun siguiente(): LetraChat = when (this) {
        CHICA -> MEDIANA
        MEDIANA -> GRANDE
        GRANDE -> CHICA
    }

    companion object {
        const val CLAVE_LETRA = "chat_letra"

        fun desdeValor(valor: String?): LetraChat =
            entries.firstOrNull { it.valorPreferencia == valor } ?: MEDIANA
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
