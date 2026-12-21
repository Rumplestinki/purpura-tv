package dev.purpura.tv.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dev.purpura.tv.R
import dev.purpura.tv.player.stream.ResolvedorTwitchGql
import dev.purpura.tv.player.stream.StreamResolver
import dev.purpura.tv.ui.reproductor.PantallaReproductor
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ReproductorActivity : ComponentActivity() {

    private val resolvedor: StreamResolver by lazy {
        ResolvedorTwitchGql(ClienteHttp.instancia)
    }

    private val estadoCapa = EstadoCapaReproductor(ahoraMs = SystemClock::elapsedRealtime)

    private var loginCanal by mutableStateOf("")
    private var estado by mutableStateOf<EstadoReproductor>(EstadoReproductor.Cargando)
    private var almacenandoBuffer by mutableStateOf(false)
    private var reproductorActivo by mutableStateOf<ExoPlayer?>(null)
    private var capaVisible by mutableStateOf(false)
    private var listaCalidadAbierta by mutableStateOf(false)
    private var opcionesDeCalidad by mutableStateOf(opcionesCalidad(emptyList()))
    private var calidadSeleccionada by mutableStateOf<OpcionCalidad>(OpcionCalidad.Auto)
    private var trabajoResolucion: Job? = null
    private var trabajoAutoOcultado: Job? = null

    private val listenerReproductor = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            almacenandoBuffer = playbackState == Player.STATE_BUFFERING
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            actualizarPantallaEncendida(isPlaying)
        }

        override fun onTracksChanged(tracks: Tracks) {
            actualizarOpcionesCalidad(tracks)
        }

        override fun onPlayerError(error: PlaybackException) {
            almacenandoBuffer = false
            actualizarPantallaEncendida(false)
            estadoCapa.ocultar()
            sincronizarEstadoCapa()
            estado = EstadoReproductor.Error(mapearMotivoError(error))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loginCanal = extraerLogin(intent)

        setContent {
            PurpuraTvTheme {
                PantallaReproductor(
                    canal = loginCanal,
                    estado = estado,
                    player = reproductorActivo,
                    almacenandoBuffer = almacenandoBuffer,
                    capaVisible = capaVisible,
                    listaCalidadAbierta = listaCalidadAbierta,
                    opcionesCalidad = opcionesDeCalidad,
                    calidadSeleccionada = calidadSeleccionada,
                    onMostrarCapa = ::mostrarCapa,
                    onAbrirListaCalidad = ::abrirListaCalidad,
                    onSeleccionarCalidad = ::seleccionarCalidad,
                    onActividadTecla = ::registrarActividadCapa,
                    onAtrasCapa = ::manejarAtrasCapa,
                    onReintentar = ::iniciarResolucion,
                    onCerrar = ::finish,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        loginCanal = extraerLogin(intent)
        if (reproductorActivo != null) {
            iniciarResolucion()
        }
    }

    override fun onStart() {
        super.onStart()
        val player = ExoPlayer.Builder(this).build().apply {
            addListener(listenerReproductor)
        }
        reproductorActivo = player
        iniciarResolucion()
    }

    override fun onStop() {
        trabajoResolucion?.cancel()
        trabajoResolucion = null
        trabajoAutoOcultado?.cancel()
        trabajoAutoOcultado = null
        estadoCapa.ocultar()
        capaVisible = false
        listaCalidadAbierta = false
        almacenandoBuffer = false
        actualizarPantallaEncendida(false)
        val player = reproductorActivo
        reproductorActivo = null
        player?.removeListener(listenerReproductor)
        player?.release()
        super.onStop()
    }

    private fun iniciarResolucion() {
        trabajoResolucion?.cancel()
        trabajoResolucion = null
        almacenandoBuffer = false
        actualizarPantallaEncendida(false)
        estadoCapa.ocultar()
        sincronizarEstadoCapa()
        calidadSeleccionada = OpcionCalidad.Auto
        opcionesDeCalidad = opcionesCalidad(emptyList())

        val player = reproductorActivo
        player?.stop()
        player?.clearMediaItems()
        if (player != null) {
            aplicarOpcionCalidad(player, OpcionCalidad.Auto)
        }

        val login = loginCanal
        if (login.isBlank()) {
            estado = EstadoReproductor.Error(getString(R.string.reproductor_error_canal_vacio))
            return
        }

        estado = EstadoReproductor.Cargando
        trabajoResolucion = lifecycleScope.launch {
            val nuevoEstado = resolvedor.resolverDirecto(login).aEstado()
            if (nuevoEstado is EstadoReproductor.Reproduciendo) {
                almacenandoBuffer = true
                estado = nuevoEstado
                reproducirUrl(nuevoEstado.url)
            } else {
                almacenandoBuffer = false
                estado = nuevoEstado
                actualizarPantallaEncendida(false)
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun reproducirUrl(url: String) {
        val player = reproductorActivo ?: return
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()
        player.setMediaItem(mediaItem)
        player.playWhenReady = true
        player.prepare()
    }

    private fun actualizarOpcionesCalidad(tracks: Tracks) {
        val nuevasOpciones = opcionesCalidad(extraerPistasVideo(tracks))
        if (nuevasOpciones != opcionesDeCalidad) {
            opcionesDeCalidad = nuevasOpciones
        }
        val actual = calidadSeleccionada
        if (actual is OpcionCalidad.Fija) {
            val equivalente = nuevasOpciones
                .filterIsInstance<OpcionCalidad.Fija>()
                .firstOrNull { it.etiqueta == actual.etiqueta }
            if (equivalente != null && equivalente != actual) {
                calidadSeleccionada = equivalente
            }
        }
    }

    private fun mostrarCapa() {
        if (estado !is EstadoReproductor.Reproduciendo) return
        if (estadoCapa.pulsarOk()) {
            sincronizarEstadoCapa()
        }
    }

    private fun abrirListaCalidad() {
        estadoCapa.abrirListaCalidad()
        sincronizarEstadoCapa()
    }

    private fun seleccionarCalidad(opcion: OpcionCalidad) {
        val player = reproductorActivo
        if (player != null) {
            aplicarOpcionCalidad(player, opcion)
        }
        calidadSeleccionada = opcion
        estadoCapa.alElegirCalidad()
        sincronizarEstadoCapa()
    }

    private fun registrarActividadCapa() {
        if (!estadoCapa.capaVisible) return
        estadoCapa.registrarInteraccion()
        programarAutoOcultado()
    }

    private fun manejarAtrasCapa(): Boolean {
        val consumido = estadoCapa.atras()
        if (consumido) {
            sincronizarEstadoCapa()
        }
        return consumido
    }

    private fun sincronizarEstadoCapa() {
        capaVisible = estadoCapa.capaVisible
        listaCalidadAbierta = estadoCapa.listaCalidadAbierta
        programarAutoOcultado()
    }

    private fun programarAutoOcultado() {
        trabajoAutoOcultado?.cancel()
        trabajoAutoOcultado = null
        if (!estadoCapa.capaVisible) return
        trabajoAutoOcultado = lifecycleScope.launch {
            while (estadoCapa.capaVisible) {
                val esperaMs = estadoCapa.tiempoRestanteOcultadoMs()
                if (esperaMs <= 0L) {
                    if (estadoCapa.evaluarTemporizador()) {
                        sincronizarEstadoCapa()
                    }
                    break
                }
                delay(esperaMs)
            }
        }
    }

    private fun actualizarPantallaEncendida(activa: Boolean) {
        if (activa) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun mapearMotivoError(error: PlaybackException): String = when (error.errorCode) {
        in 2000..2999 -> getString(R.string.reproductor_error_red)
        in 3000..3999 -> getString(R.string.reproductor_error_formato)
        in 4000..4999 -> getString(R.string.reproductor_error_decodificador)
        else -> getString(R.string.reproductor_error_generico)
    }

    private fun extraerLogin(intent: Intent?): String =
        intent?.getStringExtra(EXTRA_LOGIN)?.trim().orEmpty()

    companion object {
        const val EXTRA_LOGIN = "login"

        fun intent(context: Context, login: String): Intent =
            Intent(context, ReproductorActivity::class.java).putExtra(EXTRA_LOGIN, login)
    }
}
