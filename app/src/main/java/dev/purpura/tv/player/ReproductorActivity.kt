package dev.purpura.tv.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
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
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dev.purpura.tv.R
import dev.purpura.tv.player.stream.ResolvedorTwitchGql
import dev.purpura.tv.player.stream.StreamResolver
import dev.purpura.tv.ui.reproductor.PantallaReproductor
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ReproductorActivity : ComponentActivity() {

    private val resolvedor: StreamResolver by lazy {
        ResolvedorTwitchGql(ClienteHttp.instancia)
    }

    private var loginCanal by mutableStateOf("")
    private var estado by mutableStateOf<EstadoReproductor>(EstadoReproductor.Cargando)
    private var almacenandoBuffer by mutableStateOf(false)
    private var reproductorActivo by mutableStateOf<ExoPlayer?>(null)
    private var trabajoResolucion: Job? = null

    private val listenerReproductor = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            almacenandoBuffer = playbackState == Player.STATE_BUFFERING
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            actualizarPantallaEncendida(isPlaying)
        }

        override fun onPlayerError(error: PlaybackException) {
            almacenandoBuffer = false
            actualizarPantallaEncendida(false)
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

        val player = reproductorActivo
        player?.stop()
        player?.clearMediaItems()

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
