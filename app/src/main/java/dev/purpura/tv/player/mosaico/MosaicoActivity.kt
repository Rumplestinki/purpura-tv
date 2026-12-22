package dev.purpura.tv.player.mosaico

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import dev.purpura.tv.R
import dev.purpura.tv.player.ClienteHttp
import dev.purpura.tv.player.extraerPistasVideo
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResolvedorTwitchGql
import dev.purpura.tv.player.stream.ResultadoStream
import dev.purpura.tv.player.stream.StreamResolver
import dev.purpura.tv.ui.mosaico.PantallaMosaico
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MosaicoActivity : ComponentActivity() {

    private val resolvedor: StreamResolver by lazy {
        ResolvedorTwitchGql(ClienteHttp.instancia)
    }

    private val preferencias: PreferenciasMosaico by lazy {
        PreferenciasMosaico(this)
    }

    private lateinit var gestor: GestorMosaico
    private val playersPorLogin = mutableStateMapOf<String, ExoPlayer>()
    private val listenersPorLogin = mutableMapOf<String, Player.Listener>()
    private val urlsPorLogin = mutableMapOf<String, String>()
    private val calidadAplicadaPorLogin = mutableMapOf<String, CalidadSecundario>()
    private val trabajosResolucion = mutableMapOf<String, Job>()
    private val trabajosBuffering = mutableMapOf<String, Job>()
    private var trabajoAvisoDegradacion: Job? = null
    private var iniciado: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gestor = GestorMosaico(
            canalesIniciales = extraerCanales(intent),
            posicionInicial = preferencias.leerPosicion(),
            mensajeAvisoDegradacion = getString(R.string.mosaico_aviso_degradacion),
        )

        setContent {
            PurpuraTvTheme {
                val estado by gestor.estado.collectAsState()
                PantallaMosaico(
                    estado = estado,
                    playersPorLogin = playersPorLogin,
                    onIntercambiarConPrincipal = ::intercambiarConPrincipal,
                    onAbrirMenuPrincipal = { gestor.abrirMenuPrincipal() },
                    onCerrarMenuPrincipal = { gestor.cerrarMenuPrincipal() },
                    onSiguientePosicion = ::rotarPosicionSecundarios,
                    onAbrirSelectorCalidad = { login -> gestor.abrirSelectorCalidad(login) },
                    onCerrarSelectorCalidad = { gestor.cerrarSelectorCalidad() },
                    onSeleccionarCalidadSecundario = ::seleccionarCalidadSecundario,
                    onCerrar = ::finish,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        liberarTodosLosPlayers()
        gestor = GestorMosaico(
            canalesIniciales = extraerCanales(intent),
            posicionInicial = preferencias.leerPosicion(),
            mensajeAvisoDegradacion = getString(R.string.mosaico_aviso_degradacion),
        )
        if (iniciado) {
            iniciarTodosLosPlayers()
        }
    }

    override fun onStart() {
        super.onStart()
        iniciado = true
        if (gestor.estado.value.todosLosRecuadros.isEmpty()) {
            finish()
            return
        }
        iniciarTodosLosPlayers()
    }

    override fun onStop() {
        iniciado = false
        liberarTodosLosPlayers()
        super.onStop()
    }

    @OptIn(UnstableApi::class)
    private fun iniciarTodosLosPlayers() {
        liberarTodosLosPlayers()
        val recuadros = gestor.estado.value.todosLosRecuadros
        recuadros.forEach { recuadro ->
            gestor.actualizarEstadoRecuadro(recuadro.login, EstadoRecuadro.Cargando)
            crearYResolverPlayer(recuadro)
        }
    }

    @OptIn(UnstableApi::class)
    private fun crearYResolverPlayer(recuadro: RecuadroMosaico) {
        val login = recuadro.login
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                BUFFER_MIN_MS,
                BUFFER_MAX_MS,
                BUFFER_INICIO_MS,
                BUFFER_REBUFFER_MS,
            )
            .build()

        val player = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .build()

        player.volume = recuadro.volumen
        aplicarCalidadMosaico(player, recuadro.calidadEfectiva)
        calidadAplicadaPorLogin[login] = recuadro.calidadEfectiva

        val listener = crearListenerPara(login)
        player.addListener(listener)
        playersPorLogin[login] = player
        listenersPorLogin[login] = listener

        trabajosResolucion[login]?.cancel()
        trabajosResolucion[login] = lifecycleScope.launch {
            when (val resultado = resolvedor.resolver(OrigenStream.Directo(login))) {
                is ResultadoStream.Disponible -> {
                    val activo = playersPorLogin[login] ?: return@launch
                    urlsPorLogin[login] = resultado.urlMaestra
                    val estadoRecuadro = gestor.estado.value.buscarPorLogin(login) ?: return@launch
                    gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Buffering)
                    prepararUrlEnPlayer(activo, resultado.urlMaestra)
                    if (!estadoRecuadro.esPrincipal) {
                        iniciarTemporizadorBuffering(login)
                    }
                }

                ResultadoStream.Desconectado,
                ResultadoStream.NoEncontrado,
                -> {
                    cancelarTemporizadorBuffering(login)
                    gestor.marcarDesconectado(login)
                }

                ResultadoStream.Restringido,
                is ResultadoStream.Error,
                -> {
                    cancelarTemporizadorBuffering(login)
                    gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Error)
                }
            }
        }
    }

    private fun crearListenerPara(login: String): Player.Listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val recuadro = gestor.estado.value.buscarPorLogin(login) ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    if (recuadro.estado != EstadoRecuadro.Desconectado &&
                        recuadro.estado != EstadoRecuadro.Error
                    ) {
                        gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Buffering)
                    }
                    if (!recuadro.esPrincipal) {
                        iniciarTemporizadorBuffering(login)
                    } else {
                        cancelarTemporizadorBuffering(login)
                    }
                }

                Player.STATE_READY -> {
                    cancelarTemporizadorBuffering(login)
                    gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Reproduciendo)
                }

                Player.STATE_ENDED -> {
                    cancelarTemporizadorBuffering(login)
                    gestor.marcarDesconectado(login)
                }

                Player.STATE_IDLE -> {
                    cancelarTemporizadorBuffering(login)
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            actualizarPantallaEncendida()
        }

        override fun onTracksChanged(tracks: Tracks) {
            val pistas = extraerPistasVideo(tracks)
            if (pistas.isEmpty()) return
            gestor.actualizarPistasDisponibles(login, pistas)
            val recuadro = gestor.estado.value.buscarPorLogin(login) ?: return
            val player = playersPorLogin[login] ?: return
            val calidadDeseada = recuadro.calidadEfectiva
            if (!recuadro.esPrincipal) {
                val aplicada = calidadAplicadaPorLogin[login]
                val faltaOverrideFijo = calidadDeseada.altoMaximo != null &&
                    player.trackSelectionParameters.overrides.isEmpty()
                if (aplicada != calidadDeseada || faltaOverrideFijo) {
                    aplicarCalidadMosaico(player, calidadDeseada)
                    calidadAplicadaPorLogin[login] = calidadDeseada
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            cancelarTemporizadorBuffering(login)
            val recuadro = gestor.estado.value.buscarPorLogin(login) ?: return
            if (recuadro.esPrincipal) {
                gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Error)
                actualizarPantallaEncendida()
            } else {
                ejecutarDegradacionSecundario(login)
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun prepararUrlEnPlayer(
        player: ExoPlayer,
        url: String,
    ) {
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()
        player.setMediaItem(mediaItem)
        player.playWhenReady = true
        player.prepare()
    }

    private fun intercambiarConPrincipal(loginSecundario: String) {
        if (!gestor.intercambiarConPrincipal(loginSecundario)) return
        val estadoActual = gestor.estado.value

        estadoActual.principal?.let { principal ->
            cancelarTemporizadorBuffering(principal.login)
            val player = playersPorLogin[principal.login]
            if (player != null) {
                player.volume = principal.volumen
                aplicarCalidadMosaico(player, principal.calidadEfectiva)
                calidadAplicadaPorLogin[principal.login] = principal.calidadEfectiva
            }
        }

        estadoActual.secundarios.forEach { secundario ->
            val player = playersPorLogin[secundario.login]
            if (player != null) {
                player.volume = secundario.volumen
                aplicarCalidadMosaico(player, secundario.calidadEfectiva)
                calidadAplicadaPorLogin[secundario.login] = secundario.calidadEfectiva
                if (player.playbackState == Player.STATE_BUFFERING) {
                    iniciarTemporizadorBuffering(secundario.login)
                }
            }
        }
    }

    private fun rotarPosicionSecundarios() {
        val nuevaPosicion = gestor.siguientePosicion()
        preferencias.guardarPosicion(nuevaPosicion)
    }

    private fun seleccionarCalidadSecundario(
        login: String,
        calidad: CalidadSecundario,
    ) {
        if (!gestor.seleccionarCalidadSecundario(login, calidad)) return
        val recuadro = gestor.estado.value.buscarPorLogin(login) ?: return
        val player = playersPorLogin[login] ?: return
        aplicarCalidadMosaico(player, recuadro.calidadEfectiva)
        calidadAplicadaPorLogin[login] = recuadro.calidadEfectiva
    }

    private fun iniciarTemporizadorBuffering(login: String) {
        if (trabajosBuffering[login]?.isActive == true) return
        trabajosBuffering[login] = lifecycleScope.launch {
            delay(UMBRAL_BUFFERING_SECUNDARIO_MS)
            val recuadro = gestor.estado.value.buscarPorLogin(login) ?: return@launch
            val player = playersPorLogin[login] ?: return@launch
            if (!recuadro.esPrincipal && player.playbackState == Player.STATE_BUFFERING) {
                ejecutarDegradacionSecundario(login)
            }
        }
    }

    private fun cancelarTemporizadorBuffering(login: String) {
        trabajosBuffering.remove(login)?.cancel()
    }

    @OptIn(UnstableApi::class)
    private fun alturaActualVideo(player: ExoPlayer?): Int? {
        if (player == null) return null
        val alturaFormato = player.videoFormat?.height?.takeIf { it > 0 }
        if (alturaFormato != null) return alturaFormato
        return player.videoSize.height.takeIf { it > 0 }
    }

    private fun ejecutarDegradacionSecundario(login: String) {
        cancelarTemporizadorBuffering(login)
        val alturaActual = alturaActualVideo(playersPorLogin[login])
        when (val resultado = gestor.manejarFalloSecundario(login, alturaActual)) {
            ResultadoDegradacion.Ignorado -> Unit

            is ResultadoDegradacion.CalidadReducida -> {
                val player = playersPorLogin[login] ?: return
                aplicarCalidadMosaico(player, resultado.nuevaCalidad)
                calidadAplicadaPorLogin[login] = resultado.nuevaCalidad
                if (player.playbackState == Player.STATE_IDLE) {
                    val url = urlsPorLogin[login]
                    if (url != null) {
                        prepararUrlEnPlayer(player, url)
                    } else {
                        player.prepare()
                        player.playWhenReady = true
                    }
                }
                iniciarTemporizadorBuffering(login)
            }

            is ResultadoDegradacion.Quitado -> {
                liberarPlayer(login)
                programarOcultadoAvisoDegradacion()
                actualizarPantallaEncendida()
            }
        }
    }

    private fun programarOcultadoAvisoDegradacion() {
        trabajoAvisoDegradacion?.cancel()
        trabajoAvisoDegradacion = lifecycleScope.launch {
            delay(DURACION_AVISO_DEGRADACION_MS)
            gestor.limpiarAvisoDegradacion()
        }
    }

    private fun liberarPlayer(login: String) {
        trabajosResolucion.remove(login)?.cancel()
        trabajosBuffering.remove(login)?.cancel()
        urlsPorLogin.remove(login)
        calidadAplicadaPorLogin.remove(login)
        val listener = listenersPorLogin.remove(login)
        val player = playersPorLogin.remove(login)
        if (player != null) {
            if (listener != null) {
                player.removeListener(listener)
            }
            player.release()
        }
    }

    private fun liberarTodosLosPlayers() {
        trabajoAvisoDegradacion?.cancel()
        trabajoAvisoDegradacion = null
        val logins = (playersPorLogin.keys + trabajosResolucion.keys + trabajosBuffering.keys).toList()
        logins.forEach(::liberarPlayer)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun actualizarPantallaEncendida() {
        val algunoReproduciendo = playersPorLogin.values.any { it.isPlaying }
        if (algunoReproduciendo) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun extraerCanales(intent: Intent?): List<CanalMosaico> {
        val logins = intent?.getStringArrayListExtra(EXTRA_LOGINS).orEmpty()
        val nombres = intent?.getStringArrayListExtra(EXTRA_NOMBRES).orEmpty()
        return logins.mapIndexedNotNull { indice, loginRaw ->
            val login = loginRaw.trim()
            if (login.isBlank()) return@mapIndexedNotNull null
            val nombre = nombres.getOrNull(indice)?.trim().orEmpty().ifBlank { login }
            CanalMosaico(login = login, nombreVisible = nombre)
        }
    }

    companion object {
        const val EXTRA_LOGINS = "mosaico_logins"
        const val EXTRA_NOMBRES = "mosaico_nombres"

        private const val BUFFER_MIN_MS = 2_500
        private const val BUFFER_MAX_MS = 8_000
        private const val BUFFER_INICIO_MS = 1_500
        private const val BUFFER_REBUFFER_MS = 2_500
        private const val DURACION_AVISO_DEGRADACION_MS = 5_000L

        fun intent(
            context: Context,
            canales: List<CanalMosaico>,
        ): Intent = Intent(context, MosaicoActivity::class.java).apply {
            val filtrados = canales.take(MAX_DIRECTOS_MOSAICO)
            putStringArrayListExtra(EXTRA_LOGINS, ArrayList(filtrados.map { it.login }))
            putStringArrayListExtra(EXTRA_NOMBRES, ArrayList(filtrados.map { it.nombreVisible }))
        }
    }
}
