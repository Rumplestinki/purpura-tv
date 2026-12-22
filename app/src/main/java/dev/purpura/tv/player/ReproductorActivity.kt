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
import androidx.compose.runtime.mutableLongStateOf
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
import dev.purpura.tv.player.stream.FormatoStream
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResolvedorTwitchGql
import dev.purpura.tv.player.stream.ResultadoStream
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

    private var origenActual by mutableStateOf<OrigenStream>(OrigenStream.Directo(""))
    private var tituloMostrado by mutableStateOf("")
    private var formatoActual: FormatoStream = FormatoStream.HLS
    private var estado by mutableStateOf<EstadoReproductor>(EstadoReproductor.Cargando)
    private var almacenandoBuffer by mutableStateOf(false)
    private var reproductorActivo by mutableStateOf<ExoPlayer?>(null)
    private var capaVisible by mutableStateOf(false)
    private var listaCalidadAbierta by mutableStateOf(false)
    private var opcionesDeCalidad by mutableStateOf(opcionesCalidad(emptyList()))
    private var calidadSeleccionada by mutableStateOf<OpcionCalidad>(OpcionCalidad.Auto)
    private var posicionActualMs by mutableLongStateOf(0L)
    private var duracionMs by mutableLongStateOf(0L)
    private var reproduciendoAhora by mutableStateOf(true)
    private var trabajoResolucion: Job? = null
    private var trabajoAutoOcultado: Job? = null
    private var trabajoProgreso: Job? = null

    private val listenerReproductor = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            almacenandoBuffer = playbackState == Player.STATE_BUFFERING
            val player = reproductorActivo
            if (player != null && origenActual.permiteControlTiempo) {
                val duracion = player.duration
                if (duracion > 0L) {
                    duracionMs = duracion
                }
                if (playbackState == Player.STATE_READY) {
                    posicionActualMs = player.currentPosition.coerceAtLeast(0L)
                } else if (playbackState == Player.STATE_ENDED) {
                    if (duracion > 0L) {
                        posicionActualMs = duracion
                    }
                    reproduciendoAhora = false
                    mostrarCapa()
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            reproduciendoAhora = isPlaying
            actualizarPantallaEncendida(isPlaying)
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (formatoActual == FormatoStream.HLS) {
                actualizarOpcionesCalidad(tracks)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            almacenandoBuffer = false
            reproduciendoAhora = false
            actualizarPantallaEncendida(false)
            estadoCapa.ocultar()
            sincronizarEstadoCapa()
            estado = EstadoReproductor.Error(mapearMotivoError(error))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        aplicarIntent(intent)

        setContent {
            PurpuraTvTheme {
                val origen = origenActual
                val canalChat = (origen as? OrigenStream.Directo)?.login.orEmpty()
                PantallaReproductor(
                    canal = canalChat,
                    titulo = tituloMostrado,
                    mostrarChat = origen.soportaChat,
                    permiteControlTiempo = origen.permiteControlTiempo,
                    estado = estado,
                    player = reproductorActivo,
                    almacenandoBuffer = almacenandoBuffer,
                    capaVisible = capaVisible,
                    listaCalidadAbierta = listaCalidadAbierta,
                    opcionesCalidad = opcionesDeCalidad,
                    calidadSeleccionada = calidadSeleccionada,
                    posicionMs = posicionActualMs,
                    duracionMs = duracionMs,
                    reproduciendo = reproduciendoAhora,
                    onMostrarCapa = ::mostrarCapa,
                    onAbrirListaCalidad = ::abrirListaCalidad,
                    onSeleccionarCalidad = ::seleccionarCalidad,
                    onAlternarPausa = ::alternarPausa,
                    onEstablecerPausa = ::establecerPausa,
                    onAvanzar = { desplazarPosicion(SALTO_TIEMPO_MS) },
                    onRetroceder = { desplazarPosicion(-SALTO_TIEMPO_MS) },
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
        aplicarIntent(intent)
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
        trabajoProgreso?.cancel()
        trabajoProgreso = null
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

    private fun aplicarIntent(intent: Intent?) {
        val origen = extraerOrigen(intent)
        origenActual = origen
        val tituloExtra = intent?.getStringExtra(EXTRA_TITULO)?.trim().orEmpty()
        tituloMostrado = tituloExtra.ifBlank {
            when (origen) {
                is OrigenStream.Directo -> origen.login
                is OrigenStream.Vod -> origen.id
                is OrigenStream.Clip -> origen.id
            }
        }
    }

    private fun iniciarResolucion() {
        trabajoResolucion?.cancel()
        trabajoResolucion = null
        trabajoProgreso?.cancel()
        trabajoProgreso = null
        almacenandoBuffer = false
        reproduciendoAhora = true
        posicionActualMs = 0L
        duracionMs = 0L
        actualizarPantallaEncendida(false)
        estadoCapa.ocultar()
        sincronizarEstadoCapa()
        formatoActual = FormatoStream.HLS
        calidadSeleccionada = OpcionCalidad.Auto
        opcionesDeCalidad = opcionesCalidad(emptyList())

        val player = reproductorActivo
        player?.stop()
        player?.clearMediaItems()
        if (player != null) {
            aplicarOpcionCalidad(player, OpcionCalidad.Auto)
        }

        val origen = origenActual
        val errorVacio = when (origen) {
            is OrigenStream.Directo -> if (origen.login.isBlank()) getString(R.string.reproductor_error_canal_vacio) else null
            is OrigenStream.Vod -> if (origen.id.isBlank()) getString(R.string.reproductor_error_vod_vacio) else null
            is OrigenStream.Clip -> if (origen.id.isBlank()) getString(R.string.reproductor_error_clip_vacio) else null
        }
        if (errorVacio != null) {
            estado = EstadoReproductor.Error(errorVacio)
            return
        }

        estado = EstadoReproductor.Cargando
        trabajoResolucion = lifecycleScope.launch {
            val resultado = resolvedor.resolver(origen)
            when (resultado) {
                is ResultadoStream.Disponible -> {
                    formatoActual = resultado.formato
                    val urlInicial = if (resultado.formato == FormatoStream.MP4) {
                        val opcionesDirectas = opcionesCalidadDesdeVariantes(resultado.variantes)
                        if (opcionesDirectas.isNotEmpty()) {
                            opcionesDeCalidad = opcionesDirectas
                            calidadSeleccionada = opcionesDirectas.first()
                            opcionesDirectas.first().url
                        } else {
                            opcionesDeCalidad = emptyList()
                            resultado.urlMaestra
                        }
                    } else {
                        resultado.urlMaestra
                    }
                    almacenandoBuffer = true
                    estado = EstadoReproductor.Reproduciendo(urlInicial)
                    reproducirUrl(urlInicial, resultado.formato)
                }

                ResultadoStream.Desconectado -> {
                    almacenandoBuffer = false
                    estado = EstadoReproductor.Desconectado
                    actualizarPantallaEncendida(false)
                }

                ResultadoStream.Restringido -> {
                    almacenandoBuffer = false
                    estado = EstadoReproductor.Error(getString(R.string.reproductor_error_vod_restringido))
                    actualizarPantallaEncendida(false)
                }

                ResultadoStream.NoEncontrado -> {
                    almacenandoBuffer = false
                    val mensaje = when (origen) {
                        is OrigenStream.Clip -> getString(R.string.reproductor_error_clip_no_encontrado)
                        is OrigenStream.Vod -> getString(R.string.reproductor_error_vod_no_encontrado)
                        is OrigenStream.Directo -> getString(R.string.reproductor_error_generico)
                    }
                    estado = EstadoReproductor.Error(mensaje)
                    actualizarPantallaEncendida(false)
                }

                is ResultadoStream.Error -> {
                    almacenandoBuffer = false
                    estado = EstadoReproductor.Error(resultado.motivo)
                    actualizarPantallaEncendida(false)
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun reproducirUrl(
        url: String,
        formato: FormatoStream,
        posicionInicialMs: Long = 0L,
        reproducirAlPreparar: Boolean = true,
    ) {
        val player = reproductorActivo ?: return
        val mimeType = when (formato) {
            FormatoStream.HLS -> MimeTypes.APPLICATION_M3U8
            FormatoStream.MP4 -> MimeTypes.VIDEO_MP4
        }
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .setMimeType(mimeType)
            .build()
        if (posicionInicialMs > 0L) {
            player.setMediaItem(mediaItem, posicionInicialMs)
        } else {
            player.setMediaItem(mediaItem)
        }
        player.playWhenReady = reproducirAlPreparar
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
        sincronizarProgresoInstantaneo()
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
        if (opcion is OpcionCalidad.Directa) {
            if (opcion != calidadSeleccionada && player != null) {
                val pos = player.currentPosition.coerceAtLeast(0L)
                val seguirReproduciendo = player.playWhenReady
                almacenandoBuffer = true
                reproducirUrl(
                    url = opcion.url,
                    formato = FormatoStream.MP4,
                    posicionInicialMs = pos,
                    reproducirAlPreparar = seguirReproduciendo,
                )
            }
        } else if (player != null) {
            aplicarOpcionCalidad(player, opcion)
        }
        calidadSeleccionada = opcion
        estadoCapa.alElegirCalidad()
        sincronizarEstadoCapa()
    }

    private fun alternarPausa() {
        if (!origenActual.permiteControlTiempo) return
        val player = reproductorActivo ?: return
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0L)
            posicionActualMs = 0L
            player.playWhenReady = true
            reproduciendoAhora = true
        } else {
            val nuevoEstado = !player.playWhenReady
            player.playWhenReady = nuevoEstado
            reproduciendoAhora = nuevoEstado
        }
        sincronizarProgresoInstantaneo()
        if (!estadoCapa.capaVisible) {
            estadoCapa.pulsarOk()
            sincronizarEstadoCapa()
        } else {
            registrarActividadCapa()
        }
    }

    private fun establecerPausa(reproducir: Boolean) {
        if (!origenActual.permiteControlTiempo) return
        val player = reproductorActivo ?: return
        if (reproducir && player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0L)
            posicionActualMs = 0L
        }
        player.playWhenReady = reproducir
        reproduciendoAhora = reproducir
        sincronizarProgresoInstantaneo()
        if (!estadoCapa.capaVisible) {
            estadoCapa.pulsarOk()
            sincronizarEstadoCapa()
        } else {
            registrarActividadCapa()
        }
    }

    private fun desplazarPosicion(deltaMs: Long) {
        if (!origenActual.permiteControlTiempo) return
        val player = reproductorActivo ?: return
        val duracion = player.duration
        val actual = player.currentPosition
        val nuevaPosicion = calcularNuevaPosicionMs(
            posicionActualMs = actual,
            duracionMs = duracion,
            deltaMs = deltaMs,
        )
        player.seekTo(nuevaPosicion)
        posicionActualMs = nuevaPosicion
        if (duracion > 0L) {
            duracionMs = duracion
        }
        registrarActividadCapa()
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
        actualizarSeguimientoProgreso()
    }

    private fun sincronizarProgresoInstantaneo() {
        if (!origenActual.permiteControlTiempo) return
        val player = reproductorActivo ?: return
        val duracion = player.duration
        if (duracion > 0L) {
            duracionMs = duracion
        }
        posicionActualMs = player.currentPosition.coerceAtLeast(0L)
    }

    private fun actualizarSeguimientoProgreso() {
        trabajoProgreso?.cancel()
        trabajoProgreso = null
        if (!estadoCapa.capaVisible || !origenActual.permiteControlTiempo) return
        trabajoProgreso = lifecycleScope.launch {
            while (estadoCapa.capaVisible && origenActual.permiteControlTiempo) {
                sincronizarProgresoInstantaneo()
                delay(INTERVALO_PROGRESO_MS)
            }
        }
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

    private fun extraerOrigen(intent: Intent?): OrigenStream {
        val tipo = intent?.getStringExtra(EXTRA_TIPO)?.trim().orEmpty()
        return when (tipo) {
            TIPO_VOD -> OrigenStream.Vod(intent?.getStringExtra(EXTRA_ID)?.trim().orEmpty())
            TIPO_CLIP -> OrigenStream.Clip(intent?.getStringExtra(EXTRA_ID)?.trim().orEmpty())
            else -> OrigenStream.Directo(intent?.getStringExtra(EXTRA_LOGIN)?.trim().orEmpty())
        }
    }

    companion object {
        const val EXTRA_LOGIN = "login"
        const val EXTRA_TIPO = "tipo"
        const val EXTRA_ID = "id"
        const val EXTRA_TITULO = "titulo"

        private const val TIPO_DIRECTO = "directo"
        private const val TIPO_VOD = "vod"
        private const val TIPO_CLIP = "clip"
        private const val INTERVALO_PROGRESO_MS = 500L

        fun intent(context: Context, login: String): Intent =
            intent(context = context, origen = OrigenStream.Directo(login))

        fun intent(
            context: Context,
            origen: OrigenStream,
            titulo: String = "",
        ): Intent = Intent(context, ReproductorActivity::class.java).apply {
            when (origen) {
                is OrigenStream.Directo -> {
                    putExtra(EXTRA_TIPO, TIPO_DIRECTO)
                    putExtra(EXTRA_LOGIN, origen.login)
                }

                is OrigenStream.Vod -> {
                    putExtra(EXTRA_TIPO, TIPO_VOD)
                    putExtra(EXTRA_ID, origen.id)
                }

                is OrigenStream.Clip -> {
                    putExtra(EXTRA_TIPO, TIPO_CLIP)
                    putExtra(EXTRA_ID, origen.id)
                }
            }
            if (titulo.isNotBlank()) {
                putExtra(EXTRA_TITULO, titulo)
            }
        }
    }
}
