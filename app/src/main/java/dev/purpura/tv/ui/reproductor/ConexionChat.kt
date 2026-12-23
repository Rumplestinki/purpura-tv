package dev.purpura.tv.ui.reproductor

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf

/** Margen para recorrer los modos del chat con OK sin cortar la conexión al pasar por «Oculto». */
internal const val RETRASO_DESCONEXION_CHAT_MS = 5_000L

/** El chat hace falta si se ve, o si se está escribiendo o enviando un mensaje. */
internal fun esChatNecesario(
    modoChat: ModoChat,
    panelEscribirAbierto: Boolean,
    enviandoMensaje: Boolean,
): Boolean = modoChat != ModoChat.OCULTO || panelEscribirAbierto || enviandoMensaje

/**
 * Une la conexión del chat a la pantalla iniciada. Si [chatNecesario] pasa a falso se desconecta tras
 * [RETRASO_DESCONEXION_CHAT_MS]; al detenerse la pantalla o cancelarse la llamada, en el acto.
 */
internal suspend fun mantenerChatMientrasIniciado(
    lifecycle: Lifecycle,
    viewModelChat: ViewModelChat,
    canal: String,
    debeConectar: Boolean,
    chatNecesario: Flow<Boolean> = flowOf(true),
) {
    if (!debeConectar) {
        viewModelChat.desconectar()
        return
    }
    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        try {
            chatNecesario.distinctUntilChanged().collectLatest { necesario ->
                if (necesario) {
                    viewModelChat.conectar(canal)
                } else {
                    delay(RETRASO_DESCONEXION_CHAT_MS)
                    viewModelChat.desconectar()
                }
            }
            awaitCancellation()
        } finally {
            viewModelChat.desconectar()
        }
    }
}
