package dev.purpura.tv.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.ui.avisos.AnfitrionAvisos
import dev.purpura.tv.ui.avisos.TarjetaAvisoDirecto
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.calcularAnchoPanelChat
import dev.purpura.tv.ui.reproductor.AnchoChat
import dev.purpura.tv.ui.reproductor.ModoChat
import dev.purpura.tv.ui.reproductor.PantallaReproductor
import dev.purpura.tv.ui.reproductor.PreferenciasModoChatSharedPrefs
import dev.purpura.tv.ui.reproductor.ViewModelChat
import dev.purpura.tv.ui.reproductor.debeMostrarPausaDirecto

/**
 * Une los controles de la actividad con [PantallaReproductor] y pone encima la tarjeta de avisos.
 *
 * @param app null solo si la aplicación no es la de Purpura: entonces no hay chat.
 * @param estadoPlayback estado del player (`Player.STATE_*`).
 * @param supresion motivo por el que el sistema retiene la reproducción.
 */
@Composable
internal fun ContenidoReproductor(
    app: PurpuraApp?,
    origen: OrigenStream,
    titulo: String,
    estado: EstadoReproductor,
    player: Player?,
    almacenandoBuffer: Boolean,
    estadoPlayback: Int,
    supresion: Int,
    opcionesCalidad: List<OpcionCalidad>,
    calidadSeleccionada: OpcionCalidad,
    capa: ControlCapaReproductor,
    mandos: MandosReproductor,
    progresoVod: ControlProgresoVod,
    controlCambioCanal: ControlCambioCanal,
    controlRecuperacion: ControladorRecuperacion,
    anfitrionAvisos: AnfitrionAvisos,
    onAbrirListaCalidad: () -> Unit,
    onAbrirListaChat: () -> Unit,
    onSeleccionarCalidad: (OpcionCalidad) -> Unit,
    onAlternarSilencio: () -> Unit,
    onPanelEscribirAbierto: (Boolean) -> Unit,
    onReintentar: () -> Unit,
    onCerrar: () -> Unit,
) {
    val canalChat = (origen as? OrigenStream.Directo)?.login.orEmpty()
    val avisoCanal by controlCambioCanal.aviso.collectAsState()
    val reconectando by controlRecuperacion.reconectando.collectAsState()
    val avisoDirecto by anfitrionAvisos.avisoVisible.collectAsState()
    val vmChat: ViewModelChat? = if (origen.soportaChat && app != null) {
        viewModel(
            factory = ViewModelChat.factory(
                clienteChat = app.clienteChatTwitch,
                preferencias = PreferenciasModoChatSharedPrefs(app),
            ),
        )
    } else {
        null
    }
    val modoChat = if (origen.soportaChat && vmChat != null) {
        vmChat.modo.collectAsState().value
    } else {
        ModoChat.OCULTO
    }
    val anchoChat = vmChat?.ancho?.collectAsState()?.value ?: AnchoChat.MEDIANO

    ProveedorDimensionesPantalla {
        val dimensiones = LocalDimensionesPantalla.current
        val paddingFinChat = if (
            origen.soportaChat &&
            vmChat != null &&
            estado is EstadoReproductor.Reproduciendo &&
            modoChat != ModoChat.OCULTO
        ) {
            calcularAnchoPanelChat(dimensiones.anchoPantalla, anchoChat)
        } else {
            0.dp
        }
        Box(modifier = Modifier.fillMaxSize()) {
            PantallaReproductor(
                canal = canalChat,
                titulo = titulo,
                mostrarChat = origen.soportaChat,
                permiteControlTiempo = origen.permiteControlTiempo,
                estado = estado,
                player = player,
                almacenandoBuffer = almacenandoBuffer,
                reconectando = reconectando,
                capaVisible = capa.capaVisible,
                listaCalidadAbierta = capa.listaCalidadAbierta,
                listaChatAbierta = capa.listaChatAbierta,
                opcionesCalidad = opcionesCalidad,
                calidadSeleccionada = calidadSeleccionada,
                posicionMs = mandos.posicionMs,
                duracionMs = mandos.duracionMs,
                reproduciendo = mandos.quiereReproducir && estadoPlayback != Player.STATE_ENDED,
                silenciado = capa.silenciado,
                avisoContinuando = progresoVod.avisoContinuando,
                avisoCanal = avisoCanal,
                onMostrarCapa = capa::mostrar,
                onAbrirListaCalidad = onAbrirListaCalidad,
                onAbrirListaChat = onAbrirListaChat,
                onSeleccionarCalidad = onSeleccionarCalidad,
                onAlternarPausa = mandos::alternarPausa,
                onAlternarSilencio = onAlternarSilencio,
                onEstablecerPausa = mandos::establecerPausa,
                onAvanzar = { mandos.desplazar(SALTO_TIEMPO_MS) },
                onRetroceder = { mandos.desplazar(-SALTO_TIEMPO_MS) },
                onSaltarA = mandos::saltarA,
                leerPosicionActual = mandos::leerPosicionActual,
                onActividadTecla = capa::registrarActividad,
                onAtrasCapa = capa::atras,
                viewModelChat = vmChat,
                onPanelEscribirAbierto = onPanelEscribirAbierto,
                onOcultarCapa = capa::ocultar,
                onReintentar = onReintentar,
                onCerrar = onCerrar,
                velocidad = mandos.velocidad,
                onCiclarVelocidad = mandos::ciclarVelocidad,
                pausaDirecto = debeMostrarPausaDirecto(
                    esDirecto = origen is OrigenStream.Directo,
                    reproduciendoEstado = estado is EstadoReproductor.Reproduciendo,
                    playbackState = estadoPlayback,
                    playWhenReady = mandos.quiereReproducir,
                    suppressionReason = supresion,
                    capaVisible = capa.capaVisible,
                    listaCalidadAbierta = capa.hayListaAbierta,
                ),
                onReanudarDirecto = mandos::reanudarDirecto,
            )
            TarjetaAvisoDirecto(
                aviso = avisoDirecto,
                modifier = Modifier.padding(end = paddingFinChat),
            )
        }
    }
}
