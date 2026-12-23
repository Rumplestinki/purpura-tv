package dev.purpura.tv.player.mosaico

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.mutableStateMapOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import dev.purpura.tv.player.MedidorRed
import dev.purpura.tv.player.extraerPistasVideo
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResultadoStream
import dev.purpura.tv.player.stream.StreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Única dueña de los players del mosaico: los crea, les pone la URL, los escucha y los libera.
 * [gestor] es una función porque la actividad estrena gestor cuando recibe otro Intent.
 */
class PlayersMosaico(
    private val context: Context,
    private val scope: CoroutineScope,
    private val resolvedor: StreamResolver,
    private val gestor: () -> GestorMosaico,
    private val detectorTirones: DetectorTirones,
    private val estabilidad: EstabilidadMosaico,
    private val alCambiarReproduccion: () -> Unit,
    private val alPerderCuadros: (login: String, cuadros: Int, elapsedMs: Long, fps: Float?) -> Unit,
    private val alFallarSecundario: (login: String, causa: CausaDegradacion) -> Unit,
    private val alFallarDecodificadorPrincipal: (login: String) -> Unit,
) {
    private val players = mutableStateMapOf<String, ExoPlayer>()
    private val listenersPorLogin = mutableMapOf<String, Player.Listener>()
    @OptIn(UnstableApi::class)
    private val analyticsListenersPorLogin = mutableMapOf<String, AnalyticsListener>()
    private val urlsPorLogin = mutableMapOf<String, String>()
    // Clave "principal:<calidad>" o "secundario:<calidad>": la calidad es del puesto, no del canal.
    private val calidadAplicadaPorLogin = mutableMapOf<String, String>()
    private val trabajosResolucion = mutableMapOf<String, Job>()
    private val trabajosBuffering = mutableMapOf<String, Job>()
    // Principales que ya gastaron su único reintento automático por fallo del decodificador.
    private val principalesReintentados = mutableSetOf<String>()
    private lateinit var reintentosRed: EjecutorReintentosRed
    private val cambiosCalidad = CambiosEscalonados(
        scope = scope,
        siguientePendiente = ::secundarioConCalidadPendiente,
        aplicar = { login ->
            aplicarCalidad(login)
            detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
        },
    )

    /** Estado observable de Compose: la pantalla se redibuja al entrar o salir un player. */
    val playersPorLogin: Map<String, ExoPlayer> get() = players

    val algunoReproduciendo: Boolean get() = players.values.any { it.isPlaying }

    /** Hay que llamarla cada vez que la actividad estrena gestor. */
    fun estrenarReintentosRed() {
        val gestorObjetivo = gestor()
        reintentosRed = EjecutorReintentosRed(
            scope = scope,
            resolvedor = resolvedor,
            gestor = gestorObjetivo,
            onUrlDisponible = { login, urlMaestra ->
                val player = players[login] ?: return@EjecutorReintentosRed
                val recuadro = gestorObjetivo.estado.value.buscarPorLogin(login)
                    ?: return@EjecutorReintentosRed
                urlsPorLogin[login] = urlMaestra
                gestorObjetivo.actualizarEstadoRecuadro(login, EstadoRecuadro.Cargando)
                prepararUrlEnPlayer(player, urlMaestra)
                if (!recuadro.esPrincipal) {
                    iniciarTemporizadorBuffering(login)
                }
            },
            onEvento = { mensaje -> Log.i(TAG_RED, mensaje) },
        )
    }

    /** Cada canal tiene como mucho un player: si [recuadro] ya tiene el suyo, no hace nada. */
    @OptIn(UnstableApi::class)
    fun crearYResolver(recuadro: RecuadroMosaico) {
        val login = recuadro.login
        if (login in players) return
        val player = construirPlayer()

        player.playWhenReady = true
        aplicarTurnoAudio(player, recuadro.turnoAudio())
        aplicarCalidadAlPuesto(player, recuadro, gestor().estado.value)

        val listener = crearListenerPara(login)
        val analyticsListener = crearAnalyticsListenerPara(login)
        player.addListener(listener)
        player.addAnalyticsListener(analyticsListener)
        players[login] = player
        listenersPorLogin[login] = listener
        analyticsListenersPorLogin[login] = analyticsListener

        trabajosResolucion[login]?.cancel()
        trabajosResolucion[login] = scope.launch {
            aplicarResolucion(login, resolvedor.resolver(OrigenStream.Directo(login)))
        }
    }

    @OptIn(UnstableApi::class)
    private fun construirPlayer(): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                MosaicoActivity.BUFFER_MIN_MS,
                MosaicoActivity.BUFFER_MAX_MS,
                BUFFER_INICIO_MS,
                BUFFER_REBUFFER_MS,
            )
            .build()

        val trackSelector = DefaultTrackSelector(
            context,
            AdaptiveTrackSelection.Factory(
                MosaicoActivity.MIN_BUFFER_SUBIR_CALIDAD_MS,
                AdaptiveTrackSelection.DEFAULT_MAX_DURATION_FOR_QUALITY_DECREASE_MS,
                AdaptiveTrackSelection.DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS,
                AdaptiveTrackSelection.DEFAULT_BANDWIDTH_FRACTION,
            ),
        )

        return ExoPlayer.Builder(context)
            .setBandwidthMeter(MedidorRed.obtener(context))
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .build()
    }

    private fun aplicarResolucion(login: String, resultado: ResultadoStream) {
        when (resultado) {
            is ResultadoStream.Disponible -> {
                val activo = players[login] ?: return
                urlsPorLogin[login] = resultado.urlMaestra
                val recuadro = gestor().estado.value.buscarPorLogin(login) ?: return
                gestor().actualizarEstadoRecuadro(login, EstadoRecuadro.Buffering)
                prepararUrlEnPlayer(activo, resultado.urlMaestra)
                if (!recuadro.esPrincipal) {
                    iniciarTemporizadorBuffering(login)
                }
            }

            ResultadoStream.Desconectado,
            ResultadoStream.NoEncontrado,
            -> {
                cancelarTemporizadorBuffering(login)
                gestor().marcarDesconectado(login)
            }

            ResultadoStream.Restringido -> {
                cancelarTemporizadorBuffering(login)
                gestor().actualizarEstadoRecuadro(login, EstadoRecuadro.Error)
            }

            is ResultadoStream.Error -> {
                cancelarTemporizadorBuffering(login)
                reintentosRed.programarReintento(login)
            }
        }
    }

    private fun crearListenerPara(login: String): Player.Listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val recuadro = gestor().estado.value.buscarPorLogin(login) ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    if (recuadro.estado != EstadoRecuadro.Desconectado &&
                        recuadro.estado != EstadoRecuadro.Error
                    ) {
                        gestor().actualizarEstadoRecuadro(login, EstadoRecuadro.Buffering)
                    }
                    if (!recuadro.esPrincipal) {
                        iniciarTemporizadorBuffering(login)
                    } else {
                        cancelarTemporizadorBuffering(login)
                    }
                }

                Player.STATE_READY -> {
                    cancelarTemporizadorBuffering(login)
                    reintentosRed.registrarRecuperacion(login)
                    gestor().actualizarEstadoRecuadro(login, EstadoRecuadro.Reproduciendo)
                    estabilidad.evaluar()
                }

                Player.STATE_ENDED -> {
                    cancelarTemporizadorBuffering(login)
                    gestor().marcarDesconectado(login)
                    estabilidad.evaluar()
                }

                Player.STATE_IDLE -> {
                    cancelarTemporizadorBuffering(login)
                }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // Al pasar el sonido, el aviso de foco perdido puede llegarle tarde al que ya está mudo.
            val pausadoPorFoco = !playWhenReady &&
                reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
            if (!pausadoPorFoco || gestor().estado.value.tieneSonido(login)) return
            players[login]?.let(::reanudarEnDirecto)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            alCambiarReproduccion()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            gestor().actualizarAlturaRealVideo(login, videoSize.height)
        }

        override fun onTracksChanged(tracks: Tracks) {
            val pistas = extraerPistasVideo(tracks)
            if (pistas.isEmpty()) return
            gestor().actualizarPistasDisponibles(login, pistas)
            val estado = gestor().estado.value
            val recuadro = estado.buscarPorLogin(login) ?: return
            val player = players[login] ?: return
            val altoFijo = if (recuadro.esPrincipal) {
                estado.calidadPrincipalEfectiva.altoMaximo
            } else {
                recuadro.calidadEfectiva.altoMaximo
            }
            val faltaOverrideFijo = altoFijo != null &&
                player.trackSelectionParameters.overrides.isEmpty()
            if (calidadAplicadaPorLogin[login] != clavePuesto(recuadro, estado) || faltaOverrideFijo) {
                aplicarCalidadAlPuesto(player, recuadro, estado)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            cancelarTemporizadorBuffering(login)
            val recuadro = gestor().estado.value.buscarPorLogin(login) ?: return
            when (clasificarErrorPlayback(error.errorCode)) {
                CategoriaErrorReproduccion.Decodificador -> {
                    if (recuadro.esPrincipal) {
                        alFallarDecodificadorPrincipal(login)
                    } else {
                        alFallarSecundario(login, CausaDegradacion.Decodificador)
                    }
                }

                CategoriaErrorReproduccion.Red -> {
                    Log.i(TAG_RED, "Error de red/origen en $login (code=${error.errorCode}); reintentando")
                    pararYReintentarPorRed(login)
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun crearAnalyticsListenerPara(login: String): AnalyticsListener =
        object : AnalyticsListener {
            override fun onDroppedVideoFrames(
                eventTime: AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long,
            ) {
                val player = players[login] ?: return
                val fps = player.videoFormat?.frameRate?.takeIf { it > 0f }
                alPerderCuadros(login, droppedFrames, elapsedMs, fps)
            }
        }

    /** No toca `playWhenReady`: si otra app se quedó con el audio, un reintento no se lo quita. */
    @OptIn(UnstableApi::class)
    private fun prepararUrlEnPlayer(player: ExoPlayer, url: String) {
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()
        player.setMediaItem(mediaItem)
        player.prepare()
    }

    /** Vuelve a preparar un player parado, con su URL si ya se conocía. */
    fun prepararSiEstaParado(login: String) {
        val player = players[login] ?: return
        if (player.playbackState != Player.STATE_IDLE) return
        val url = urlsPorLogin[login]
        if (url != null) prepararUrlEnPlayer(player, url) else player.prepare()
    }

    /** URL para el único reintento por decodificador, o `null` si no hay URL o ya se gastó. */
    fun gastarReintentoDecodificador(login: String): String? {
        val url = urlsPorLogin[login] ?: return null
        return url.takeIf { principalesReintentados.add(login) }
    }

    fun prepararTrasEspera(login: String, url: String, esperaMs: Long) {
        trabajosResolucion.remove(login)?.cancel()
        trabajosResolucion[login] = scope.launch {
            delay(esperaMs)
            players[login]?.let { prepararUrlEnPlayer(it, url) }
        }
    }

    fun pararYReintentarPorRed(login: String) {
        players[login]?.stop()
        alCambiarReproduccion()
        reintentosRed.programarReintento(login)
    }

    /** Reintento pedido por la persona: vuelve a dar todas las oportunidades. */
    fun reintentarAhora(login: String) {
        val player = players[login] ?: return
        principalesReintentados.remove(login)
        trabajosResolucion.remove(login)?.cancel()
        player.stop()
        reanudarEnDirecto(player)
        reintentosRed.reintentarAhora(login)
    }

    /** Tras cambiar quién es principal: volúmenes, calidad del puesto y vigilancia de buffering. */
    fun reaplicarPuestos() {
        val estadoActual = gestor().estado.value
        estadoActual.principal?.let { principal ->
            cancelarTemporizadorBuffering(principal.login)
        }
        sincronizarVolumenes()
        estadoActual.todosLosRecuadros.forEach { recuadro ->
            val player = players[recuadro.login] ?: return@forEach
            aplicarCalidadAlPuesto(player, recuadro, estadoActual)
            if (!recuadro.esPrincipal && player.playbackState == Player.STATE_BUFFERING) {
                iniciarTemporizadorBuffering(recuadro.login)
            }
        }
    }

    /** Lleva a cada player el volumen y el foco que dice el estado (sonido en un solo directo). */
    fun sincronizarVolumenes() {
        ordenarTurnosAudio(gestor().estado.value.todosLosRecuadros).forEach { turno ->
            players[turno.login]?.let { aplicarTurnoAudio(it, turno) }
        }
    }

    /** Solo tras una acción de la persona: vuelve a pedir el audio si otra app se lo había quedado. */
    fun reanudarElDelSonido() {
        val login = gestor().estado.value.loginConSonido ?: return
        players[login]?.let(::reanudarEnDirecto)
    }

    /** Aplica al player de [login] la calidad que el estado da ahora a su puesto. */
    fun aplicarCalidad(login: String) {
        val estado = gestor().estado.value
        val recuadro = estado.buscarPorLogin(login) ?: return
        val player = players[login] ?: return
        aplicarCalidadAlPuesto(player, recuadro, estado)
    }

    /** Lleva a los secundarios la calidad del estado, de uno en uno y sin tocar los que ya la tienen. */
    fun aplicarCalidadesPendientes() {
        cambiosCalidad.iniciar()
    }

    private fun secundarioConCalidadPendiente(): String? {
        val estado = gestor().estado.value
        return estado.secundarios.firstOrNull {
            it.login in players && calidadAplicadaPorLogin[it.login] != clavePuesto(it, estado)
        }?.login
    }

    private fun aplicarCalidadAlPuesto(player: ExoPlayer, recuadro: RecuadroMosaico, estado: EstadoMosaico) {
        if (recuadro.esPrincipal) {
            aplicarCalidadPrincipalMosaico(player, estado.calidadPrincipalEfectiva)
        } else {
            aplicarCalidadMosaico(player, recuadro.calidadEfectiva)
        }
        calidadAplicadaPorLogin[recuadro.login] = clavePuesto(recuadro, estado)
    }

    private fun clavePuesto(recuadro: RecuadroMosaico, estado: EstadoMosaico): String =
        if (recuadro.esPrincipal) {
            "principal:${estado.calidadPrincipalEfectiva.name}"
        } else {
            "secundario:${recuadro.calidadEfectiva.name}"
        }

    fun iniciarTemporizadorBuffering(login: String) {
        if (trabajosBuffering[login]?.isActive == true) return
        trabajosBuffering[login] = scope.launch {
            delay(UMBRAL_BUFFERING_SECUNDARIO_MS)
            val recuadro = gestor().estado.value.buscarPorLogin(login) ?: return@launch
            val player = players[login] ?: return@launch
            if (!recuadro.esPrincipal &&
                !reintentosRed.tieneReintentoPendiente(login) &&
                player.playbackState == Player.STATE_BUFFERING
            ) {
                alFallarSecundario(login, CausaDegradacion.BufferingProlongado)
            }
        }
    }

    fun cancelarTemporizadorBuffering(login: String) {
        trabajosBuffering.remove(login)?.cancel()
    }

    @OptIn(UnstableApi::class)
    fun alturaActualVideo(login: String): Int? {
        val player = players[login] ?: return null
        val alturaFormato = player.videoFormat?.height?.takeIf { it > 0 }
        if (alturaFormato != null) return alturaFormato
        return player.videoSize.height.takeIf { it > 0 }
    }

    fun alturasActualesPorLogin(): Map<String, Int> =
        players.keys.mapNotNull { login ->
            alturaActualVideo(login)?.let { login to it }
        }.toMap()

    @OptIn(UnstableApi::class)
    fun liberar(login: String) {
        trabajosResolucion.remove(login)?.cancel()
        trabajosBuffering.remove(login)?.cancel()
        reintentosRed.cancelar(login)
        urlsPorLogin.remove(login)
        principalesReintentados.remove(login)
        calidadAplicadaPorLogin.remove(login)
        detectorTirones.eliminarPlayer(login)
        val listener = listenersPorLogin.remove(login)
        val analyticsListener = analyticsListenersPorLogin.remove(login)
        val player = players.remove(login)
        if (player != null) {
            if (listener != null) {
                player.removeListener(listener)
            }
            if (analyticsListener != null) {
                player.removeAnalyticsListener(analyticsListener)
            }
            player.release()
        }
    }

    fun cancelarReintentosRed() {
        reintentosRed.cancelarTodos()
    }

    fun liberarTodos() {
        cambiosCalidad.cancelar()
        val logins = (players.keys + trabajosResolucion.keys + trabajosBuffering.keys).toList()
        logins.forEach(::liberar)
    }

    companion object {
        const val TAG_RED = "MosaicoRed"

        private const val BUFFER_INICIO_MS = 1_500
        private const val BUFFER_REBUFFER_MS = 2_500
    }
}
