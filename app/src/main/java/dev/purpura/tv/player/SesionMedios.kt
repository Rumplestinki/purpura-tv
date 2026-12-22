package dev.purpura.tv.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import dev.purpura.tv.player.stream.OrigenStream
import java.util.concurrent.atomic.AtomicInteger

private val contadorSesiones = AtomicInteger(0)

/** Solo lectura: lo que un mando externo necesita para ver qué suena. */
private val MANDOS_LECTURA = intArrayOf(
    Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
    Player.COMMAND_GET_METADATA,
    Player.COMMAND_GET_TIMELINE,
)

private val MANDOS_REPRODUCIR_PAUSAR = intArrayOf(Player.COMMAND_PLAY_PAUSE)

private val MANDOS_BUSCAR = intArrayOf(
    Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
    Player.COMMAND_SEEK_BACK,
    Player.COMMAND_SEEK_FORWARD,
)

/**
 * Mandos que Google Home, el Asistente o un mando Bluetooth pueden usar según lo que se ve.
 * VOD y clip: reproducir, pausar, buscar y saltos. Directo: solo reproducir y pausar.
 * Nunca se deja cambiar el contenido, la lista, la velocidad, el volumen ni la superficie.
 */
internal fun codigosMandosPermitidos(origen: OrigenStream): Set<Int> = buildSet {
    MANDOS_LECTURA.forEach(::add)
    MANDOS_REPRODUCIR_PAUSAR.forEach(::add)
    if (origen.permiteControlTiempo) {
        MANDOS_BUSCAR.forEach(::add)
    }
}

@OptIn(UnstableApi::class)
internal fun mandosPermitidos(origen: OrigenStream): Player.Commands =
    Player.Commands.Builder().addAll(*codigosMandosPermitidos(origen).toIntArray()).build()

/** Título y canal para la sesión. Sin imagen y sin ninguna URL del video. */
internal fun metadatosSesion(titulo: String, canal: String): MediaMetadata =
    MediaMetadata.Builder()
        .setTitle(titulo.takeIf { it.isNotBlank() })
        .setArtist(canal.takeIf { it.isNotBlank() })
        .build()

internal class CallbackSesionMedios(
    private val origenActual: () -> OrigenStream,
) : MediaSession.Callback {
    @OptIn(UnstableApi::class)
    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult =
        MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailablePlayerCommands(mandosPermitidos(origenActual()))
            .build()
}

/**
 * Crea la sesión con un identificador distinto por llamada: al abrir otro reproductor encima,
 * su onStart llega antes que el onStop del anterior y Media3 lanza excepción si el id se repite.
 */
internal fun crearSesionMedios(
    context: Context,
    player: Player,
    origenActual: () -> OrigenStream,
): MediaSession = MediaSession.Builder(context, player)
    .setId("purpura_${contadorSesiones.incrementAndGet()}")
    .setCallback(CallbackSesionMedios(origenActual))
    .build()

/** Reaplica los mandos a los mandos ya conectados cuando cambia el origen. */
@OptIn(UnstableApi::class)
internal fun MediaSession.actualizarMandos(origen: OrigenStream) {
    val mandos = mandosPermitidos(origen)
    connectedControllers.forEach { controlador ->
        setAvailableCommands(controlador, MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS, mandos)
    }
}
