package dev.purpura.tv.ui.avisos

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.calcularAnchoPanelChat
import dev.purpura.tv.ui.reproductor.PreferenciasModoChatSharedPrefs
import dev.purpura.tv.ui.reproductor.ViewModelChat

// Aviso de calidad del mosaico: márgenes y relleno por un lado, dos líneas de texto por otro.
private val MARGENES_AVISO_CALIDAD = 52.dp
private val TEXTO_AVISO_CALIDAD = 48.sp

/**
 * Tarjeta de aviso sobre el mosaico. Solo informa: allí OK da el sonido y hace principal, así que
 * no recibe foco ni teclas. Se aparta del chat y del aviso de bajada de calidad.
 */
@Composable
internal fun AvisoEnMosaico(
    anfitrion: AnfitrionAvisos,
    chatVisible: Boolean,
    avisoCalidadVisible: Boolean,
) {
    val aviso by anfitrion.avisoVisible.collectAsState()

    ProveedorDimensionesPantalla {
        val margenVertical = LocalDimensionesPantalla.current.margenVertical
        val altoAvisoCalidad = if (avisoCalidadVisible) {
            MARGENES_AVISO_CALIDAD + with(LocalDensity.current) { TEXTO_AVISO_CALIDAD.toDp() }
        } else {
            0.dp
        }
        TarjetaAvisoDirecto(
            aviso = aviso,
            modifier = Modifier.padding(
                top = (altoAvisoCalidad - margenVertical).coerceAtLeast(0.dp),
                end = if (chatVisible) anchoChatDelMosaico() else 0.dp,
            ),
            mostrarAyuda = false,
        )
    }
}

/** El mismo ancho que usa la columna de chat: comparte su ViewModel, que es de la actividad. */
@Composable
private fun anchoChatDelMosaico(): Dp {
    val contexto = LocalContext.current.applicationContext
    val app = contexto as? PurpuraApp ?: return 0.dp
    val fabrica = remember(app) {
        ViewModelChat.factory(
            clienteChat = app.clienteChatTwitch,
            preferencias = PreferenciasModoChatSharedPrefs(contexto),
        )
    }
    val viewModelChat: ViewModelChat = viewModel(factory = fabrica)
    val ancho by viewModelChat.ancho.collectAsState()
    return calcularAnchoPanelChat(LocalDimensionesPantalla.current.anchoPantalla, ancho)
}
