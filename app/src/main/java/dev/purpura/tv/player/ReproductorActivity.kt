package dev.purpura.tv.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaSession
import dev.purpura.tv.BuildConfig
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.datos.avisos.AvisoDirecto
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.progreso.AlmacenProgreso
import dev.purpura.tv.datos.progreso.formatearPosicionContinuar
import dev.purpura.tv.player.latencia.ControlLatencia
import dev.purpura.tv.player.stream.FormatoStream
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResolvedorTwitchGql
import dev.purpura.tv.player.stream.ResultadoStream
import dev.purpura.tv.player.stream.StreamResolver
import dev.purpura.tv.ui.ajustes.PreferenciaMenosRetraso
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
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReproductorActivity : ComponentActivity() {

    private val resolvedor: StreamResolver by lazy {
        ResolvedorTwitchGql(ClienteHttp.instancia)
    }

    private val almacenProgreso: AlmacenProgreso by lazy {
        AlmacenProgreso.obtener(applicationContext)
    }

    private val estadoCapa = EstadoCapaReproductor(ahoraMs = SystemClock::elapsedRealtime)

    private val controlCambioCanal: ControlCambioCanal by lazy {
        val app = applicationContext as? PurpuraApp
        ControlCambioCanal(
            scope = lifecycleScope,
            cargarLista = {
                val repo = app?.repositorioDirectos ?: return@ControlCambioCanal EstadoSiguiendo.SinSesion
                withContext(Dispatchers.IO) { repo.cargar() }
            },
            onCambiarCanal = ::cambiarADirecto,
            ahoraMs = SystemClock::elapsedRealtime,
        )
    }

    private val controlRecuperacion: ControladorRecuperacion by lazy {
        ControladorRecuperacion(
            scope = lifecycleScope,
            resolvedor = resolvedor,
            origenActual = { origenActual },
            onReintentarMismaUrl = ::aplicarRecuperacionMismaUrl,
            onNuevaUrlDisponible = ::aplicarRecuperacionNuevaUrl,
            onErrorTerminal = ::aplicarErrorTerminalRecuperacion,
            politica = PoliticaRecuperacion(ahoraMs = SystemClock::elapsedRealtime),
        )
    }

    private val controlLatencia: ControlLatencia by lazy {
        ControlLatencia(
            activado = PreferenciaMenosRetraso(applicationContext)::activado,
            registrarParada = controlRecuperacion::registrarParada,
        )
    }
    private var trabajoRegistroRetraso: Job? = null

    private var pendienteReaplicarCalidad: Boolean = false

    /** Si la lista cargada llegó a estar en vivo; una que llega ya cerrada no se reproduce. */
    private var listaVistaEnVivo: Boolean = false
    private var ultimoMotivoErrorRecuperacion: String = ""

    private var origenActual by mutableStateOf<OrigenStream>(OrigenStream.Directo(""))
    private var tituloMostrado by mutableStateOf("")
    private var canalVodMostrado: String = ""
    private var miniaturaVodUrl: String? = null
    private var posicionReanudacionVodMs: Long = 0L
    private var reproduccionVodIniciada: Boolean = false
    private var pendienteAvisoContinuar: Boolean = false
    private var posicionAvisoContinuarMs: Long = 0L
    private var avisoContinuando by mutableStateOf<String?>(null)
    private var formatoActual: FormatoStream = FormatoStream.HLS
    private var estado by mutableStateOf<EstadoReproductor>(EstadoReproductor.Cargando)
    private var almacenandoBuffer by mutableStateOf(false)
    private var reproductorActivo by mutableStateOf<ExoPlayer?>(null)
    private var capaVisible by mutableStateOf(false)
    private var sesionMedios: MediaSession? = null

    // Reflejo del player para decidir si se muestra «En pausa» en un directo.
    private var estadoPlayback by mutableIntStateOf(Player.STATE_IDLE)
    private var playWhenReadyActual by mutableStateOf(true)
    private var supresionActual by mutableIntStateOf(Player.PLAYBACK_SUPPRESSION_REASON_NONE)

    // Lo escribe la UI; lo lee dispatchKeyEvent para que el panel de escribir no cambie de canal.
    @Volatile
    private var panelEscribirAbierto = false
    private var listaCalidadAbierta by mutableStateOf(false)
    private var listaChatAbierta by mutableStateOf(false)
    private var silenciado by mutableStateOf(false)
    private var opcionesDeCalidad by mutableStateOf(opcionesCalidad(emptyList()))
    private var calidadSeleccionada by mutableStateOf<OpcionCalidad>(OpcionCalidad.Auto)

    // Vive en la actividad (no en el player) para sobrevivir al ExoPlayer nuevo de onStart.
    private var velocidadVideo by mutableStateOf(VelocidadVideo.X1)
    private var posicionActualMs by mutableLongStateOf(0L)
    private var duracionMs by mutableLongStateOf(0L)
    private var reproduciendoAhora by mutableStateOf(true)
    private var trabajoResolucion: Job? = null
    private var trabajoAutoOcultado: Job? = null
    private var trabajoProgreso: Job? = null
    private var trabajoGuardadoProgreso: Job? = null
    private var trabajoAvisoContinuar: Job? = null
    private lateinit var anfitrionAvisos: AnfitrionAvisos

    /** Última estimación medida de verdad en esta sesión (0 = ninguna todavía). */
    private var medicionRedReal = 0L
    private var bytesCargadosSesion = 0L

    private val listenerAnchoBanda = object : AnalyticsListener {
        @OptIn(UnstableApi::class)
        override fun onBandwidthEstimate(
            eventTime: AnalyticsListener.EventTime,
            totalLoadTimeMs: Int,
            totalBytesLoaded: Long,
            bitrateEstimate: Long,
        ) {
            bytesCargadosSesion += totalBytesLoaded.coerceAtLeast(0L)
            if (MedidorRed.esMedicionReal(bytesCargadosSesion) && bitrateEstimate > 0L) {
                medicionRedReal = bitrateEstimate
            }
        }
    }

    private val listenerReproductor = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            playWhenReadyActual = playWhenReady
            // Reanudar por voz tras una pausa: el directo vuelve al punto actual, no al de la pausa.
            val player = reproductorActivo
            if (
                playWhenReady &&
                origenActual is OrigenStream.Directo &&
                player != null &&
                player.playbackState != Player.STATE_IDLE
            ) {
                player.seekToDefaultPosition()
            }
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            supresionActual = playbackSuppressionReason
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            estadoPlayback = playbackState
            almacenandoBuffer = playbackState == Player.STATE_BUFFERING
            if (playbackState == Player.STATE_READY) {
                controlRecuperacion.alEstadoListo()
                actualizarPantallaEncendida(reproduciendoAhora || controlRecuperacion.reconectando.value)
            } else if (playbackState == Player.STATE_ENDED) {
                alTerminarDirecto()
            }
            val player = reproductorActivo
            if (player != null && origenActual.permiteControlTiempo) {
                val duracion = player.duration
                if (duracion > 0L) {
                    duracionMs = duracion
                }
                if (playbackState == Player.STATE_READY) {
                    val posicion = player.currentPosition.coerceAtLeast(0L)
                    posicionActualMs = posicion
                    if (origenActual is OrigenStream.Vod) {
                        reproduccionVodIniciada = true
                        posicionReanudacionVodMs = posicion
                        if (pendienteAvisoContinuar && posicionAvisoContinuarMs > 0L) {
                            pendienteAvisoContinuar = false
                            mostrarAvisoContinuar(posicionAvisoContinuarMs)
                        }
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    if (duracion > 0L) {
                        posicionActualMs = duracion
                    }
                    reproduciendoAhora = false
                    val origenVod = origenActual as? OrigenStream.Vod
                    if (origenVod != null) {
                        cancelarGuardadoPeriodicoVod()
                        almacenProgreso.quitar(origenVod.id)
                        posicionReanudacionVodMs = 0L
                        reproduccionVodIniciada = false
                    }
                    mostrarCapa()
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            reproduciendoAhora = isPlaying
            controlRecuperacion.alCambiarReproduciendo(isPlaying)
            actualizarPantallaEncendida(isPlaying || controlRecuperacion.reconectando.value)
            if (origenActual is OrigenStream.Vod) {
                actualizarGuardadoPeriodicoVod(isPlaying)
                if (!isPlaying) {
                    val player = reproductorActivo
                    if (
                        player != null &&
                        reproduccionVodIniciada &&
                        player.playbackState != Player.STATE_ENDED &&
                        !player.playWhenReady
                    ) {
                        capturarYGuardarProgresoVod(player)
                    }
                }
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            reproductorActivo?.let(controlLatencia::alCambiarLinea)
            revisarSiYaTermino(timeline)
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (formatoActual == FormatoStream.HLS) {
                actualizarOpcionesCalidad(tracks)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val player = reproductorActivo
            if (origenActual is OrigenStream.Vod && player != null && reproduccionVodIniciada) {
                capturarYGuardarProgresoVod(player)
            }
            cancelarGuardadoPeriodicoVod()
            almacenandoBuffer = false
            reproduciendoAhora = false

            val motivo = mapearMotivoError(error)
            ultimoMotivoErrorRecuperacion = motivo
            if (controlRecuperacion.manejarError(error.errorCode, extraerCodigoHttp(error))) {
                actualizarPantallaEncendida(true)
                return
            }
            mostrarEstadoTerminal(EstadoReproductor.Error(motivo))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        aplicarIntent(intent)

        // Android 14 no dibuja a pantalla completa por su cuenta: sin esto no llegan los insets del
        // teclado (se usan para que Atrás cierre primero el teclado). El video no cambia de tamaño.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val app = application as? PurpuraApp
        anfitrionAvisos = AnfitrionAvisos(
            avisos = app?.vigilanteDirectos?.avisos ?: emptyFlow(),
            puedeMostrar = { aviso ->
                puedeMostrarAvisoEnReproductor(
                    aviso = aviso,
                    origenActual = origenActual,
                    panelEscribirAbierto = panelEscribirAbierto,
                    listaCalidadAbierta = listaCalidadAbierta,
                    listaChatAbierta = listaChatAbierta,
                )
            },
            onAbrir = { directo ->
                abrirNuevoIntent(
                    intent(
                        context = this,
                        origen = OrigenStream.Directo(directo.login),
                        titulo = directo.nombreVisible.ifBlank { directo.login },
                    ),
                )
            },
            alcance = lifecycleScope,
        )
        lifecycle.addObserver(anfitrionAvisos)

        setContent {
            PurpuraTvTheme {
                val origen = origenActual
                val canalChat = (origen as? OrigenStream.Directo)?.login.orEmpty()
                val avisoCanal by controlCambioCanal.aviso.collectAsState()
                val reconectando by controlRecuperacion.reconectando.collectAsState()
                val avisoDirecto by anfitrionAvisos.avisoVisible.collectAsState()
                val vmChat: ViewModelChat? = if (origen.soportaChat && app != null) {
                    viewModel(
                        factory = ViewModelChat.factory(
                            clienteChat = app.clienteChatTwitch,
                            preferencias = PreferenciasModoChatSharedPrefs(applicationContext),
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
                            titulo = tituloMostrado,
                            mostrarChat = origen.soportaChat,
                            permiteControlTiempo = origen.permiteControlTiempo,
                            estado = estado,
                            player = reproductorActivo,
                            almacenandoBuffer = almacenandoBuffer,
                            reconectando = reconectando,
                            capaVisible = capaVisible,
                            listaCalidadAbierta = listaCalidadAbierta,
                            listaChatAbierta = listaChatAbierta,
                            opcionesCalidad = opcionesDeCalidad,
                            calidadSeleccionada = calidadSeleccionada,
                            posicionMs = posicionActualMs,
                            duracionMs = duracionMs,
                            reproduciendo = playWhenReadyActual && estadoPlayback != Player.STATE_ENDED,
                            silenciado = silenciado,
                            avisoContinuando = avisoContinuando,
                            avisoCanal = avisoCanal,
                            onMostrarCapa = ::mostrarCapa,
                            onAbrirListaCalidad = ::abrirListaCalidad,
                            onAbrirListaChat = ::abrirListaChat,
                            onSeleccionarCalidad = ::seleccionarCalidad,
                            onAlternarPausa = ::alternarPausa,
                            onAlternarSilencio = ::alternarSilencio,
                            onEstablecerPausa = ::establecerPausa,
                            onAvanzar = { desplazarPosicion(SALTO_TIEMPO_MS) },
                            onRetroceder = { desplazarPosicion(-SALTO_TIEMPO_MS) },
                            onActividadTecla = ::registrarActividadCapa,
                            onAtrasCapa = ::manejarAtrasCapa,
                            viewModelChat = vmChat,
                            onPanelEscribirAbierto = { abierto ->
                                panelEscribirAbierto = abierto
                                if (abierto) {
                                    anfitrionAvisos.ocultar()
                                }
                            },
                            onOcultarCapa = ::ocultarCapa,
                            onReintentar = ::iniciarResolucion,
                            onCerrar = {
                                controlRecuperacion.cancelar()
                                finish()
                            },
                            velocidad = velocidadVideo,
                            onCiclarVelocidad = ::ciclarVelocidad,
                            pausaDirecto = debeMostrarPausaDirecto(
                                esDirecto = origen is OrigenStream.Directo,
                                reproduciendoEstado = estado is EstadoReproductor.Reproduciendo,
                                playbackState = estadoPlayback,
                                playWhenReady = playWhenReadyActual,
                                suppressionReason = supresionActual,
                                capaVisible = capaVisible,
                                listaCalidadAbierta = listaCalidadAbierta || listaChatAbierta,
                            ),
                            onReanudarDirecto = ::reanudarDirecto,
                        )
                        TarjetaAvisoDirecto(
                            aviso = avisoDirecto,
                            modifier = Modifier.padding(end = paddingFinChat),
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        abrirNuevoIntent(intent)
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (panelEscribirAbierto) {
            return when (event.keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> true
                else -> super.dispatchKeyEvent(event)
            }
        }
        if (::anfitrionAvisos.isInitialized) {
            return anfitrionAvisos.despacharTecla(event, ::despacharTeclaReproductor)
        }
        return despacharTeclaReproductor(event)
    }

    @SuppressLint("RestrictedApi")
    private fun despacharTeclaReproductor(event: KeyEvent): Boolean {
        val tecla = when (event.keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP -> TeclaCambioCanal.CANAL_ARRIBA
            KeyEvent.KEYCODE_CHANNEL_DOWN -> TeclaCambioCanal.CANAL_ABAJO
            KeyEvent.KEYCODE_DPAD_UP -> TeclaCambioCanal.DPAD_ARRIBA
            KeyEvent.KEYCODE_DPAD_DOWN -> TeclaCambioCanal.DPAD_ABAJO
            else -> TeclaCambioCanal.OTRA
        }
        val decision = decidirTeclaCanal(
            tecla = tecla,
            esAccionDown = event.action == KeyEvent.ACTION_DOWN,
            esAccionUp = event.action == KeyEvent.ACTION_UP,
            repeatCount = event.repeatCount,
            origen = origenActual,
            estadoReproductor = estado,
            capaVisible = capaVisible,
            listaCalidadAbierta = listaCalidadAbierta || listaChatAbierta,
        )
        return when (decision) {
            DecisionTeclaCanal.Ignorar -> super.dispatchKeyEvent(event)
            DecisionTeclaCanal.ConsumirSinAccion -> true
            is DecisionTeclaCanal.Cambiar -> {
                controlCambioCanal.solicitarCambio(decision.direccion)
                true
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onStart() {
        super.onStart()
        medicionRedReal = 0L
        bytesCargadosSesion = 0L
        val player = ExoPlayer.Builder(this)
            .setBandwidthMeter(MedidorRed.obtener(this))
            .setLivePlaybackSpeedControl(controlLatencia.crearControlVelocidad())
            .build().apply {
            // Pide el foco de audio: si otra app suena, esta se pausa (y una interrupción corta vuelve sola).
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            addListener(listenerReproductor)
            addAnalyticsListener(listenerAnchoBanda)
            setPlaybackSpeed(velocidadVideo.factor)
            volume = estadoCapa.volumenReproductor()
        }
        estadoPlayback = player.playbackState
        playWhenReadyActual = player.playWhenReady
        supresionActual = player.playbackSuppressionReason
        sesionMedios = crearSesionMedios(this, player) { origenActual }
        reproductorActivo = player
        if (BuildConfig.DEBUG) {
            trabajoRegistroRetraso = lifecycleScope.launch { controlLatencia.registrarRetraso(player) }
        }
        iniciarResolucion()
        sincronizarControlCambioCanal()
    }

    override fun onPause() {
        val player = reproductorActivo
        if (
            origenActual is OrigenStream.Vod &&
            player != null &&
            reproduccionVodIniciada &&
            player.playbackState != Player.STATE_ENDED
        ) {
            capturarYGuardarProgresoVod(player)
        }
        super.onPause()
    }

    @OptIn(UnstableApi::class)
    override fun onStop() {
        val player = reproductorActivo
        if (
            origenActual is OrigenStream.Vod &&
            player != null &&
            reproduccionVodIniciada &&
            player.playbackState != Player.STATE_ENDED
        ) {
            capturarYGuardarProgresoVod(player)
        }
        trabajoResolucion?.cancel()
        trabajoResolucion = null
        controlRecuperacion.cancelar()
        pendienteReaplicarCalidad = false
        controlCambioCanal.cancelar()
        trabajoAutoOcultado?.cancel()
        trabajoAutoOcultado = null
        trabajoProgreso?.cancel()
        trabajoProgreso = null
        cancelarGuardadoPeriodicoVod()
        ocultarAvisoContinuar()
        reproduccionVodIniciada = false
        estadoCapa.ocultar()
        capaVisible = false
        listaCalidadAbierta = false
        listaChatAbierta = false
        almacenandoBuffer = false
        actualizarPantallaEncendida(false)
        reproductorActivo = null
        trabajoRegistroRetraso?.cancel()
        trabajoRegistroRetraso = null
        player?.removeListener(listenerReproductor)
        player?.removeAnalyticsListener(listenerAnchoBanda)
        if (medicionRedReal > 0L) MedidorRed.guardar(this, medicionRedReal)
        medicionRedReal = 0L
        bytesCargadosSesion = 0L
        // La sesión se libera antes que el player al que está ligada.
        sesionMedios?.release()
        sesionMedios = null
        player?.release()
        super.onStop()
    }

    private fun abrirNuevoIntent(nuevoIntent: Intent) {
        controlCambioCanal.cancelar()
        abrirIntent(nuevoIntent)
        sincronizarControlCambioCanal()
    }

    private fun abrirIntent(nuevoIntent: Intent) {
        controlRecuperacion.cancelar()
        pendienteReaplicarCalidad = false
        val playerAnterior = reproductorActivo
        if (
            origenActual is OrigenStream.Vod &&
            playerAnterior != null &&
            reproduccionVodIniciada &&
            playerAnterior.playbackState != Player.STATE_ENDED
        ) {
            capturarYGuardarProgresoVod(playerAnterior)
        }
        cancelarGuardadoPeriodicoVod()
        setIntent(nuevoIntent)
        aplicarIntent(nuevoIntent)
        if (reproductorActivo != null) {
            iniciarResolucion()
        }
    }

    private fun cambiarADirecto(directo: Directo) {
        abrirIntent(
            intent(
                context = this,
                origen = OrigenStream.Directo(directo.login),
                titulo = directo.nombreVisible.ifBlank { directo.login },
            ),
        )
    }

    private fun sincronizarControlCambioCanal() {
        val directo = origenActual as? OrigenStream.Directo
        if (directo != null) {
            controlCambioCanal.iniciarParaDirecto(directo.login)
        } else {
            controlCambioCanal.limpiarOrigen()
        }
    }

    private fun aplicarIntent(intent: Intent?) {
        val origen = extraerOrigen(intent)
        if (origen != origenActual) {
            velocidadVideo = VelocidadVideo.X1
            reproductorActivo?.setPlaybackSpeed(VelocidadVideo.X1.factor)
        }
        origenActual = origen
        reproduccionVodIniciada = false
        ocultarAvisoContinuar()

        val tituloExtra = intent?.getStringExtra(EXTRA_TITULO)?.trim().orEmpty()
        val canalExtra = intent?.getStringExtra(EXTRA_CANAL)?.trim().orEmpty()
        val miniaturaExtra = intent?.getStringExtra(EXTRA_MINIATURA_URL)?.trim()?.takeIf { it.isNotBlank() }

        if (origen is OrigenStream.Vod) {
            val progresoGuardado = almacenProgreso.obtenerPorId(origen.id)
            posicionReanudacionVodMs = progresoGuardado?.posicionMs ?: 0L
            pendienteAvisoContinuar = posicionReanudacionVodMs > 0L
            posicionAvisoContinuarMs = posicionReanudacionVodMs
            canalVodMostrado = canalExtra.ifBlank { progresoGuardado?.canal.orEmpty() }
            miniaturaVodUrl = miniaturaExtra ?: progresoGuardado?.miniaturaUrl
            tituloMostrado = tituloExtra
                .ifBlank { progresoGuardado?.titulo.orEmpty() }
                .ifBlank { origen.id }
        } else {
            posicionReanudacionVodMs = 0L
            pendienteAvisoContinuar = false
            posicionAvisoContinuarMs = 0L
            canalVodMostrado = ""
            miniaturaVodUrl = null
            tituloMostrado = tituloExtra.ifBlank {
                when (origen) {
                    is OrigenStream.Directo -> origen.login
                    is OrigenStream.Vod -> origen.id
                    is OrigenStream.Clip -> origen.id
                }
            }
        }
        sesionMedios?.actualizarMandos(origen)
    }

    private fun iniciarResolucion() {
        controlRecuperacion.cancelar()
        pendienteReaplicarCalidad = false
        ultimoMotivoErrorRecuperacion = ""
        trabajoResolucion?.cancel()
        trabajoResolucion = null
        trabajoProgreso?.cancel()
        trabajoProgreso = null
        cancelarGuardadoPeriodicoVod()
        ocultarAvisoContinuar()
        reproduccionVodIniciada = false
        almacenandoBuffer = false
        reproduciendoAhora = true
        playWhenReadyActual = true
        estadoPlayback = Player.STATE_IDLE
        posicionActualMs = if (origenActual is OrigenStream.Vod) posicionReanudacionVodMs else 0L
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
            val resultado = resolvedor.resolverConReintentos(origen, SystemClock::elapsedRealtime)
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
                    val posicionInicial = if (origen is OrigenStream.Vod) posicionReanudacionVodMs else 0L
                    almacenandoBuffer = true
                    estado = EstadoReproductor.Reproduciendo(urlInicial)
                    reproducirUrl(
                        url = urlInicial,
                        formato = resultado.formato,
                        posicionInicialMs = posicionInicial,
                    )
                }

                ResultadoStream.Desconectado -> {
                    almacenandoBuffer = false
                    estado = EstadoReproductor.Desconectado
                    actualizarPantallaEncendida(false)
                }

                ResultadoStream.Restringido -> {
                    almacenandoBuffer = false
                    estado = EstadoReproductor.Error(mensajeRestringido(origen))
                    actualizarPantallaEncendida(false)
                }

                ResultadoStream.NoEncontrado -> {
                    almacenandoBuffer = false
                    estado = EstadoReproductor.Error(mensajeNoEncontrado(origen))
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
            .setMediaMetadata(metadatosSesion(tituloMostrado, canalParaSesion()))
            .build()
        listaVistaEnVivo = false
        val fuenteCercana = controlLatencia.crearFuente(this, mediaItem, origenActual)
        if (fuenteCercana != null) {
            player.setMediaSource(fuenteCercana)
        } else if (posicionInicialMs > 0L) {
            player.setMediaItem(mediaItem, posicionInicialMs)
        } else {
            player.setMediaItem(mediaItem)
        }
        player.volume = estadoCapa.volumenReproductor()
        player.playWhenReady = reproducirAlPreparar
        playWhenReadyActual = reproducirAlPreparar
        player.prepare()
    }

    private fun alTerminarDirecto() {
        if (origenActual !is OrigenStream.Directo) return
        controlRecuperacion.alTerminarDirecto()
        actualizarPantallaEncendida(controlRecuperacion.reconectando.value)
    }

    /**
     * Twitch puede seguir dando un rato la lista de un directo que ya terminó. Reproducirla repetiría
     * sus últimos segundos una y otra vez, así que se vuelve a preguntar sin mostrarla.
     */
    @OptIn(UnstableApi::class)
    private fun revisarSiYaTermino(timeline: Timeline) {
        if (origenActual !is OrigenStream.Directo || timeline.isEmpty) return
        val ventana = timeline.getWindow(0, Timeline.Window())
        when {
            ventana.isPlaceholder -> Unit
            ventana.isDynamic -> listaVistaEnVivo = true
            !listaVistaEnVivo -> {
                reproductorActivo?.stop()
                alTerminarDirecto()
            }
        }
    }

    private fun canalParaSesion(): String = when (val origen = origenActual) {
        is OrigenStream.Directo -> origen.login
        is OrigenStream.Vod -> canalVodMostrado
        is OrigenStream.Clip -> intent?.getStringExtra(EXTRA_CANAL)?.trim().orEmpty()
    }

    /**
     * OK sobre un directo en pausa. Solo llama a play(): el salto al punto actual del directo lo
     * hace [listenerReproductor] en onPlayWhenReadyChanged, que también cubre la voz. Saltar aquí
     * además vaciaría el búfer dos veces seguidas.
     */
    private fun reanudarDirecto() {
        val player = reproductorActivo ?: return
        if (origenActual !is OrigenStream.Directo) return
        player.play()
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
            if (equivalente != null) {
                if (equivalente != actual) {
                    calidadSeleccionada = equivalente
                }
                if (pendienteReaplicarCalidad) {
                    reproductorActivo?.let { aplicarOpcionCalidad(it, equivalente) }
                    pendienteReaplicarCalidad = false
                }
            }
        } else {
            pendienteReaplicarCalidad = false
        }
    }

    private fun aplicarRecuperacionMismaUrl(origen: OrigenStream, volverAlDirecto: Boolean) {
        if (origen != origenActual) return
        val player = reproductorActivo ?: return
        val seguirReproduciendo = player.playWhenReady
        if (volverAlDirecto) {
            player.seekToDefaultPosition()
        }
        player.volume = estadoCapa.volumenReproductor()
        player.playWhenReady = seguirReproduciendo
        player.prepare()
    }

    private fun aplicarRecuperacionNuevaUrl(
        origen: OrigenStream,
        resultado: ResultadoStream.Disponible,
    ) {
        if (origen != origenActual) return
        val player = reproductorActivo ?: return
        val seguirReproduciendo = player.playWhenReady
        val posicionVod = if (origen is OrigenStream.Vod) {
            val actual = player.currentPosition.coerceAtLeast(0L)
            if (reproduccionVodIniciada && actual > 0L) actual else posicionReanudacionVodMs
        } else {
            0L
        }
        formatoActual = resultado.formato
        pendienteReaplicarCalidad = calidadSeleccionada is OpcionCalidad.Fija
        estado = EstadoReproductor.Reproduciendo(resultado.urlMaestra)
        reproducirUrl(
            url = resultado.urlMaestra,
            formato = resultado.formato,
            posicionInicialMs = posicionVod,
            reproducirAlPreparar = seguirReproduciendo,
        )
        player.setPlaybackSpeed(velocidadVideo.factor)
    }

    private fun aplicarErrorTerminalRecuperacion(
        origen: OrigenStream,
        resultado: ResultadoTerminalRecuperacion,
    ) {
        if (origen != origenActual) return
        val nuevoEstado = when (resultado) {
            ResultadoTerminalRecuperacion.Desconectado -> EstadoReproductor.Desconectado
            ResultadoTerminalRecuperacion.Restringido ->
                EstadoReproductor.Error(mensajeRestringido(origen))

            ResultadoTerminalRecuperacion.NoEncontrado ->
                EstadoReproductor.Error(mensajeNoEncontrado(origen))

            ResultadoTerminalRecuperacion.Error -> EstadoReproductor.Error(
                ultimoMotivoErrorRecuperacion.ifBlank { getString(R.string.reproductor_error_red) },
            )
        }
        mostrarEstadoTerminal(nuevoEstado)
    }

    private fun mensajeRestringido(origen: OrigenStream): String = getString(
        if (origen is OrigenStream.Directo) {
            R.string.reproductor_error_directo_restringido
        } else {
            R.string.reproductor_error_vod_restringido
        },
    )

    private fun mensajeNoEncontrado(origen: OrigenStream): String = when (origen) {
        is OrigenStream.Clip -> getString(R.string.reproductor_error_clip_no_encontrado)
        is OrigenStream.Vod -> getString(R.string.reproductor_error_vod_no_encontrado)
        is OrigenStream.Directo -> getString(R.string.reproductor_error_generico)
    }

    private fun mostrarEstadoTerminal(nuevoEstado: EstadoReproductor) {
        cancelarGuardadoPeriodicoVod()
        ocultarAvisoContinuar()
        pendienteReaplicarCalidad = false
        almacenandoBuffer = false
        reproduciendoAhora = false
        actualizarPantallaEncendida(false)
        estadoCapa.ocultar()
        sincronizarEstadoCapa()
        estado = nuevoEstado
    }

    private fun mostrarCapa() {
        if (estado !is EstadoReproductor.Reproduciendo) return
        sincronizarProgresoInstantaneo()
        if (estadoCapa.pulsarOk()) {
            sincronizarEstadoCapa()
        }
    }

    private fun abrirListaCalidad() {
        if (opcionesDeCalidad.isEmpty()) return
        estadoCapa.abrirListaCalidad()
        sincronizarEstadoCapa()
        if (listaCalidadAbierta && ::anfitrionAvisos.isInitialized) {
            anfitrionAvisos.ocultar()
        }
    }

    private fun abrirListaChat() {
        if (!origenActual.soportaChat) return
        estadoCapa.abrirListaChat()
        sincronizarEstadoCapa()
        if (listaChatAbierta && ::anfitrionAvisos.isInitialized) {
            anfitrionAvisos.ocultar()
        }
    }

    private fun alternarSilencio() {
        silenciado = estadoCapa.alternarSilencio()
        reproductorActivo?.volume = estadoCapa.volumenReproductor()
        programarAutoOcultado()
    }

    private fun seleccionarCalidad(opcion: OpcionCalidad) {
        pendienteReaplicarCalidad = false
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

    private fun ciclarVelocidad() {
        if (!origenActual.permiteControlTiempo) return
        velocidadVideo = velocidadVideo.siguiente()
        reproductorActivo?.setPlaybackSpeed(velocidadVideo.factor)
    }

    private fun alternarPausa() {
        val player = reproductorActivo ?: return
        if (origenActual is OrigenStream.Directo) {
            if (player.playWhenReady) {
                player.pause()
                playWhenReadyActual = false
            } else {
                reanudarDirecto()
                playWhenReadyActual = true
            }
            if (!estadoCapa.capaVisible) {
                estadoCapa.pulsarOk()
                sincronizarEstadoCapa()
            } else {
                registrarActividadCapa()
            }
            return
        }
        if (!origenActual.permiteControlTiempo) return
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0L)
            posicionActualMs = 0L
            if (origenActual is OrigenStream.Vod) {
                posicionReanudacionVodMs = 0L
            }
            player.playWhenReady = true
            playWhenReadyActual = true
            reproduciendoAhora = true
        } else {
            val nuevoEstado = !player.playWhenReady
            player.playWhenReady = nuevoEstado
            playWhenReadyActual = nuevoEstado
            reproduciendoAhora = nuevoEstado
            if (!nuevoEstado && origenActual is OrigenStream.Vod && reproduccionVodIniciada) {
                capturarYGuardarProgresoVod(player)
            }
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
            if (origenActual is OrigenStream.Vod) {
                posicionReanudacionVodMs = 0L
            }
        }
        player.playWhenReady = reproducir
        playWhenReadyActual = reproducir
        reproduciendoAhora = reproducir
        if (!reproducir && origenActual is OrigenStream.Vod && reproduccionVodIniciada) {
            capturarYGuardarProgresoVod(player)
        }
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
        if (origenActual is OrigenStream.Vod) {
            posicionReanudacionVodMs = nuevaPosicion
        }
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

    private fun ocultarCapa() {
        estadoCapa.ocultar()
        sincronizarEstadoCapa()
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
        listaChatAbierta = estadoCapa.listaChatAbierta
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
        if (!estadoCapa.capaVisible || estadoCapa.hayListaAbierta) return
        trabajoAutoOcultado = lifecycleScope.launch {
            while (estadoCapa.capaVisible && !estadoCapa.hayListaAbierta) {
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

    private fun actualizarGuardadoPeriodicoVod(reproduciendo: Boolean) {
        cancelarGuardadoPeriodicoVod()
        if (!reproduciendo || origenActual !is OrigenStream.Vod) return
        trabajoGuardadoProgreso = lifecycleScope.launch {
            while (reproduciendoAhora && origenActual is OrigenStream.Vod) {
                delay(INTERVALO_GUARDADO_PROGRESO_MS)
                val player = reproductorActivo ?: break
                if (reproduccionVodIniciada && player.isPlaying) {
                    capturarYGuardarProgresoVod(player)
                }
            }
        }
    }

    private fun cancelarGuardadoPeriodicoVod() {
        trabajoGuardadoProgreso?.cancel()
        trabajoGuardadoProgreso = null
    }

    private fun capturarYGuardarProgresoVod(player: ExoPlayer) {
        val origenVod = origenActual as? OrigenStream.Vod ?: return
        if (origenVod.id.isBlank()) return
        val posicion = player.currentPosition.coerceAtLeast(0L)
        posicionReanudacionVodMs = posicion
        val duracion = player.duration.takeIf { it > 0L } ?: duracionMs
        if (duracion <= 0L) return
        almacenProgreso.guardar(
            idVod = origenVod.id,
            titulo = tituloMostrado,
            canal = canalVodMostrado,
            miniaturaUrl = miniaturaVodUrl,
            posicionMs = posicion,
            duracionMs = duracion,
        )
    }

    private fun mostrarAvisoContinuar(posicionMs: Long) {
        trabajoAvisoContinuar?.cancel()
        avisoContinuando = getString(
            R.string.inicio_continuando_desde,
            formatearPosicionContinuar(posicionMs),
        )
        trabajoAvisoContinuar = lifecycleScope.launch {
            delay(DURACION_AVISO_CONTINUAR_MS)
            avisoContinuando = null
        }
    }

    private fun ocultarAvisoContinuar() {
        trabajoAvisoContinuar?.cancel()
        trabajoAvisoContinuar = null
        avisoContinuando = null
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

    @OptIn(UnstableApi::class)
    private fun extraerCodigoHttp(error: Throwable?): Int? {
        var causa: Throwable? = error
        var profundidad = 0
        while (causa != null && profundidad < 16) {
            if (causa is HttpDataSource.InvalidResponseCodeException) {
                return causa.responseCode
            }
            val siguiente = causa.cause
            if (siguiente === causa) break
            causa = siguiente
            profundidad += 1
        }
        return null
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
        const val EXTRA_CANAL = "canal"
        const val EXTRA_MINIATURA_URL = "miniatura_url"

        private const val TIPO_DIRECTO = "directo"
        private const val TIPO_VOD = "vod"
        private const val TIPO_CLIP = "clip"
        private const val INTERVALO_PROGRESO_MS = 500L
        private const val INTERVALO_GUARDADO_PROGRESO_MS = 10_000L
        private const val DURACION_AVISO_CONTINUAR_MS = 3_500L

        fun intent(context: Context, login: String): Intent =
            intent(context = context, origen = OrigenStream.Directo(login))

        fun intent(
            context: Context,
            origen: OrigenStream,
            titulo: String = "",
            canal: String = "",
            miniaturaUrl: String? = null,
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
            if (canal.isNotBlank()) {
                putExtra(EXTRA_CANAL, canal)
            }
            val miniaturaLimpia = miniaturaUrl?.trim().orEmpty()
            if (miniaturaLimpia.isNotEmpty()) {
                putExtra(EXTRA_MINIATURA_URL, miniaturaLimpia)
            }
        }
    }
}

internal fun puedeMostrarAvisoEnReproductor(
    aviso: AvisoDirecto,
    origenActual: OrigenStream,
    panelEscribirAbierto: Boolean,
    listaCalidadAbierta: Boolean,
    listaChatAbierta: Boolean = false,
): Boolean {
    if (panelEscribirAbierto || listaCalidadAbierta || listaChatAbierta) {
        return false
    }
    if (origenActual is OrigenStream.Directo) {
        val canalActual = origenActual.login.trim()
        val canalAviso = aviso.directo.login.trim()
        if (canalActual.isNotEmpty() && canalActual.equals(canalAviso, ignoreCase = true)) {
            return false
        }
    }
    return true
}
