package dev.purpura.tv.ui.mosaico

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.calcularAnchoPanelChat
import dev.purpura.tv.ui.reproductor.ModoChat
import dev.purpura.tv.ui.reproductor.PanelChat
import dev.purpura.tv.ui.reproductor.PreferenciasModoChatSharedPrefs
import dev.purpura.tv.ui.reproductor.ViewModelChat
import dev.purpura.tv.ui.reproductor.mantenerChatMientrasIniciado
import dev.purpura.tv.ui.theme.SuperficieOscura

/**
 * Columna de chat a toda la altura, a la derecha del mosaico. Solo existe en la composición
 * mientras el chat está visible: al ocultarlo, salir o apagar la pantalla se desconecta.
 *
 * El estado del chat se lee aquí dentro, así los mensajes nuevos no recomponen los videos.
 * Nunca recibe foco.
 */
@Composable
internal fun ChatMosaico(
    login: String,
    nombreCanal: String,
    modifier: Modifier = Modifier,
) {
    val contexto = LocalContext.current
    val app = contexto.applicationContext as? PurpuraApp ?: return
    val fabrica = remember(app) {
        ViewModelChat.factory(
            clienteChat = app.clienteChatTwitch,
            preferencias = PreferenciasModoChatSharedPrefs(contexto.applicationContext),
        )
    }
    val viewModelChat: ViewModelChat = viewModel(factory = fabrica)
    val lifecycleOwner = LocalLifecycleOwner.current

    // Un solo canal conectado: al cambiar el login se desconecta el anterior y se conecta el nuevo.
    LaunchedEffect(viewModelChat, login, lifecycleOwner) {
        mantenerChatMientrasIniciado(
            lifecycle = lifecycleOwner.lifecycle,
            viewModelChat = viewModelChat,
            canal = login,
            debeConectar = true,
        )
    }

    val estadoChat by viewModelChat.estado.collectAsState()
    val anchoChat by viewModelChat.ancho.collectAsState()
    val letraChat by viewModelChat.letra.collectAsState()
    val anchoPanel = calcularAnchoPanelChat(LocalDimensionesPantalla.current.anchoPantalla, anchoChat)

    Column(
        modifier = modifier
            .width(anchoPanel)
            .fillMaxHeight()
            .background(SuperficieOscura)
            .focusProperties { canFocus = false },
    ) {
        Text(
            text = stringResource(R.string.mosaico_chat_encabezado, nombreCanal),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
        PanelChat(
            estado = estadoChat,
            modo = ModoChat.LADO_A_LADO,
            modifier = Modifier.weight(1f),
            ancho = anchoChat,
            letra = letraChat,
        )
    }
}
