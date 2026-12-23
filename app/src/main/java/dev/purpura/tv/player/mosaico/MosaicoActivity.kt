package dev.purpura.tv.player.mosaico

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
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
import dev.purpura.tv.R
import dev.purpura.tv.player.ClienteHttp
import dev.purpura.tv.player.MedidorRed
import dev.purpura.tv.player.extraerPistasVideo
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResolvedorTwitchGql
import dev.purpura.tv.player.stream.ResultadoStream
import dev.purpura.tv.player.stream.StreamResolver
import dev.purpura.tv.ui.mosaico.PantallaMosaico
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MosaicoActivity : ComponentActivity() {

    private val resolvedor: StreamResolver by lazy {
        ResolvedorTwitchGql(ClienteHttp.instancia)
    }

    private val preferencias: PreferenciasMosaico by lazy {
        PreferenciasMosaico(this)
    }

    private lateinit var gestor: GestorMosaico
    private lateinit var reintentosRed: EjecutorReintentosRed
    private val detectorTirones = DetectorTirones(ahoraInicialMs = SystemClock.elapsedRealtime())
    private val detectorDobleOk = DetectorDobleOk()
    private val playersPorLogin = mutableStateMapOf<String, ExoPlayer>()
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
    private var trabajoInicioPlayers: Job? = null
    private var trabajoAvisoDegradacion: Job? = null
    private var trabajoEstabilidad: Job? = null
    private var cantidadObjetivoEstabilidad: Int = 0
    private var iniciado: Boolean = false
    private var maxRecomendado by mutableIntStateOf(
        CapacidadDispositivo.estimacionEnMemoria()?.maxDirectos ?: MAX_DIRECTOS_MOSAICO,
    )
    private lateinit var etiquetas: EtiquetasMosaicoActividad
    private var trabajoObservarMenu: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gestor = crearGestor(intent, savedInstanceState)
        reintentosRed = crearEjecutorReintentosRed(gestor)
        etiquetas = EtiquetasMosaicoActividad(lifecycleScope)
        etiquetas.mostrarYReiniciar()
        observarMenuAbierto()

        setContent {
            PurpuraTvTheme {
                val estado by gestor.estado.collectAsState()
                PantallaMosaico(
                    estado = estado,
                    playersPorLogin = playersPorLogin,
                    etiquetasVisibles = { etiquetas.visibles },
                    maxRecomendado = maxRecomendado,
                    onOkCorto = ::alPulsarOk,
                    onIntercambiarConPrincipal = ::intercambiarConPrincipal,
                    onQuitar = ::quitarDirecto,
                    onReintentar = ::reintentarRecuadro,
                    onAbrirMenuOpciones = ::abrirMenuOpciones,
                    onCerrarMenuOpciones = { gestor.cerrarMenuOpciones() },
                    onAbrirPanelAgregar = ::abrirPanelAgregar,
                    onCerrarPanelAgregar = ::cerrarPanelAgregar,
                    onAgregarDirecto = ::agregarDirecto,
                    onAlternarSonido = ::alternarSonido,
                    onSiguientePosicion = ::rotarPosicionSecundarios,
                    onAlternarChat = ::alternarChat,
                    onAbrirSelectorCalidad = { login -> gestor.abrirSelectorCalidad(login) },
                    onCerrarSelectorCalidad = { gestor.cerrarSelectorCalidad() },
                    onSeleccionarCalidadPrincipal = ::seleccionarCalidadPrincipal,
                    onSeleccionarCalidadSecundario = ::seleccionarCalidadSecundario,
                    onCerrar = ::finish,
                )
            }
        }
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Una pulsación que solo despierta las etiquetas se consume entera (bajada, repeticiones y subida).
        if (::etiquetas.isInitialized && etiquetas.procesarTecla(event)) return true
        return super.dispatchKeyEvent(event)
    }

    private fun observarMenuAbierto() {
        trabajoObservarMenu?.cancel()
        trabajoObservarMenu = lifecycleScope.launch {
            gestor.estado
                .map { it.hayMenuAbierto }
                .distinctUntilChanged()
                .collect { abierto ->
                    detectorDobleOk.reiniciar()
                    etiquetas.alCambiarMenu(abierto)
                }
        }
    }

    /** Canales actuales (el principal primero) para no revivir los quitados si Android recrea la actividad. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!::gestor.isInitialized) return
        val recuadros = gestor.estado.value.todosLosRecuadros
        outState.putStringArrayList(EXTRA_LOGINS, ArrayList(recuadros.map { it.login }))
        outState.putStringArrayList(EXTRA_NOMBRES, ArrayList(recuadros.map { it.nombreVisible }))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        liberarTodosLosPlayers()
        gestor = crearGestor(intent, null)
        detectorDobleOk.reiniciar()
        reintentosRed = crearEjecutorReintentosRed(gestor)
        etiquetas.mostrarYReiniciar()
        observarMenuAbierto()
        if (iniciado) {
            iniciarTodosLosPlayers()
        }
    }

    private fun crearEjecutorReintentosRed(gestorObjetivo: GestorMosaico): EjecutorReintentosRed =
        EjecutorReintentosRed(
            scope = lifecycleScope,
            resolvedor = resolvedor,
            gestor = gestorObjetivo,
            onUrlDisponible = { login, urlMaestra ->
                val player = playersPorLogin[login] ?: return@EjecutorReintentosRed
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

    private fun crearGestor(intent: Intent?, guardado: Bundle?): GestorMosaico {
        val calidadInicial = CapacidadDispositivo.estimacionEnMemoria()?.calidadInicial
            ?: CalidadSecundario.POR_DEFECTO
        // Lo guardado (sin los quitados a mano) manda sobre el Intent original.
        val canales = if (guardado?.containsKey(EXTRA_LOGINS) == true) {
            extraerCanales(guardado.getStringArrayList(EXTRA_LOGINS), guardado.getStringArrayList(EXTRA_NOMBRES))
        } else {
            extraerCanales(
                intent?.getStringArrayListExtra(EXTRA_LOGINS),
                intent?.getStringArrayListExtra(EXTRA_NOMBRES),
            )
        }
        return GestorMosaico(
            canalesIniciales = canales,
            posicionInicial = preferencias.leerPosicion(),
            calidadInicialSecundarios = calidadInicial,
            chatVisibleInicial = preferencias.leerChatVisible(),
            posicionInicialConChat = preferencias.leerPosicionConChat(),
            mensajeAvisoDegradacion = getString(R.string.mosaico_aviso_degradacion),
            crearAvisoBajadaCalidad = { nombre ->
                getString(R.string.mosaico_aviso_bajada_calidad, nombre)
            },
            mensajeAvisoBajadaDemas = getString(R.string.mosaico_aviso_bajada_calidad_demas),
        )
    }

    override fun onStart() {
        super.onStart()
        iniciado = true
        etiquetas.mostrarYReiniciar(menuAbierto = gestor.estado.value.hayMenuAbierto)
        if (gestor.estado.value.todosLosRecuadros.isEmpty()) {
            finish()
            return
        }
        iniciarTodosLosPlayers()
    }

    override fun onStop() {
        iniciado = false
        etiquetas.cancelar()
        liberarTodosLosPlayers()
        super.onStop()
    }

    @OptIn(UnstableApi::class)
    private fun iniciarTodosLosPlayers() {
        liberarTodosLosPlayers()
        trabajoInicioPlayers = lifecycleScope.launch {
            val recomendacion = CapacidadDispositivo.obtenerRecomendacionFinal(
                context = this@MosaicoActivity,
                preferencias = preferencias,
            )
            maxRecomendado = recomendacion.maxDirectos
            gestor.aplicarCalidadInicialRecomendada(recomendacion.calidadInicial)
            detectorTirones.registrarInicio(SystemClock.elapsedRealtime())
            val recuadros = gestor.estado.value.todosLosRecuadros
            recuadros.forEach { recuadro ->
                gestor.actualizarEstadoRecuadro(recuadro.login, EstadoRecuadro.Cargando)
                crearYResolverPlayer(recuadro)
            }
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

        val trackSelector = DefaultTrackSelector(
            this,
            AdaptiveTrackSelection.Factory(
                MIN_BUFFER_SUBIR_CALIDAD_MS,
                AdaptiveTrackSelection.DEFAULT_MAX_DURATION_FOR_QUALITY_DECREASE_MS,
                AdaptiveTrackSelection.DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS,
                AdaptiveTrackSelection.DEFAULT_BANDWIDTH_FRACTION,
            ),
        )

        val player = ExoPlayer.Builder(this)
            .setBandwidthMeter(MedidorRed.obtener(this))
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .build()

        player.playWhenReady = true
        aplicarTurnoAudio(player, recuadro.turnoAudio())
        aplicarCalidadAlPuesto(login, player, recuadro, gestor.estado.value)

        val listener = crearListenerPara(login)
        val analyticsListener = crearAnalyticsListenerPara(login)
        player.addListener(listener)
        player.addAnalyticsListener(analyticsListener)
        playersPorLogin[login] = player
        listenersPorLogin[login] = listener
        analyticsListenersPorLogin[login] = analyticsListener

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

                ResultadoStream.Restringido -> {
                    cancelarTemporizadorBuffering(login)
                    gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Error)
                }

                is ResultadoStream.Error -> {
                    cancelarTemporizadorBuffering(login)
                    reintentosRed.programarReintento(login)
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
                    reintentosRed.registrarRecuperacion(login)
                    gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Reproduciendo)
                    evaluarInicioTemporizadorEstabilidad()
                }

                Player.STATE_ENDED -> {
                    cancelarTemporizadorBuffering(login)
                    gestor.marcarDesconectado(login)
                    evaluarInicioTemporizadorEstabilidad()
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
            if (!pausadoPorFoco || gestor.estado.value.tieneSonido(login)) return
            playersPorLogin[login]?.let(::reanudarEnDirecto)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            actualizarPantallaEncendida()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            gestor.actualizarAlturaRealVideo(login, videoSize.height)
        }

        override fun onTracksChanged(tracks: Tracks) {
            val pistas = extraerPistasVideo(tracks)
            if (pistas.isEmpty()) return
            gestor.actualizarPistasDisponibles(login, pistas)
            val estado = gestor.estado.value
            val recuadro = estado.buscarPorLogin(login) ?: return
            val player = playersPorLogin[login] ?: return
            val altoFijo = if (recuadro.esPrincipal) {
                estado.calidadPrincipalEfectiva.altoMaximo
            } else {
                recuadro.calidadEfectiva.altoMaximo
            }
            val faltaOverrideFijo = altoFijo != null &&
                player.trackSelectionParameters.overrides.isEmpty()
            if (calidadAplicadaPorLogin[login] != clavePuesto(recuadro, estado) || faltaOverrideFijo) {
                aplicarCalidadAlPuesto(login, player, recuadro, estado)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            cancelarTemporizadorBuffering(login)
            val recuadro = gestor.estado.value.buscarPorLogin(login) ?: return
            when (clasificarErrorPlayback(error.errorCode)) {
                CategoriaErrorReproduccion.Decodificador -> {
                    if (recuadro.esPrincipal) {
                        manejarFalloDecodificadorPrincipal(login)
                    } else {
                        ejecutarDegradacionSecundario(login, CausaDegradacion.Decodificador)
                    }
                }

                CategoriaErrorReproduccion.Red -> {
                    Log.i(TAG_RED, "Error de red/origen en $login (code=${error.errorCode}); reintentando")
                    playersPorLogin[login]?.stop()
                    actualizarPantallaEncendida()
                    reintentosRed.programarReintento(login)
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
                val player = playersPorLogin[login] ?: return
                val fps = player.videoFormat?.frameRate?.takeIf { it > 0f }
                val ahoraMs = SystemClock.elapsedRealtime()
                when (
                    val resultado = detectorTirones.registrarCuadrosPerdidos(
                        login = login,
                        cuadrosPerdidos = droppedFrames,
                        elapsedMs = elapsedMs,
                        fps = fps,
                        ahoraMs = ahoraMs,
                    )
                ) {
                    ResultadoDetectorTirones.IgnoradoEnGracia -> {
                        Log.d(
                            TAG_TIRONES,
                            "Ignorados $droppedFrames cuadros en $login (gracia/calma, elapsed=${elapsedMs}ms)",
                        )
                    }

                    is ResultadoDetectorTirones.Acumulado -> {
                        val porcentaje = (resultado.proporcionPerdida * 100f).roundToInt()
                        Log.d(
                            TAG_TIRONES,
                            "Cuadros perdidos $login: +$droppedFrames " +
                                "(ventana=${resultado.cuadrosEnVentana}/${resultado.cuadrosEsperados.roundToInt()}, " +
                                "$porcentaje%, malas=${resultado.ventanasMalasConsecutivas})",
                        )
                    }

                    is ResultadoDetectorTirones.Degradar -> {
                        val porcentaje = (resultado.proporcionPerdida * 100f).roundToInt()
                        Log.i(
                            TAG_TIRONES,
                            "Tirones sostenidos en $login " +
                                "(${resultado.cuadrosEnVentana}/${resultado.cuadrosEsperados.roundToInt()}, " +
                                "$porcentaje%); degradando secundario de mayor resolución",
                        )
                        ejecutarDegradacionPorTirones()
                    }
                }
            }
        }

    /** No toca `playWhenReady`: si otra app se quedó con el audio, un reintento no se lo quita. */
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
        player.prepare()
    }

    private fun abrirMenuOpciones(login: String) {
        detectorDobleOk.reiniciar()
        gestor.abrirMenuOpciones(login)
    }

    private fun abrirPanelAgregar() {
        detectorDobleOk.reiniciar()
        if (!gestor.abrirPanelAgregar()) return
        lifecycleScope.launch {
            val recomendacion = CapacidadDispositivo.obtenerRecomendacionFinal(
                context = this@MosaicoActivity,
                preferencias = preferencias,
            )
            maxRecomendado = recomendacion.maxDirectos
        }
    }

    private fun cerrarPanelAgregar() {
        gestor.cerrarPanelAgregar()
    }

    /** Añade un directo al mosaico creando y resolviendo solo su player; los demás no se tocan. */
    @OptIn(UnstableApi::class)
    private fun agregarDirecto(canal: CanalMosaico) {
        val loginLimpio = canal.login.trim()
        if (!gestor.agregar(canal)) return
        detectorDobleOk.reiniciar()
        val recuadroNuevo = gestor.estado.value.buscarPorLogin(loginLimpio) ?: return
        detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
        if (iniciado && playersPorLogin[recuadroNuevo.login] == null) {
            crearYResolverPlayer(recuadroNuevo)
        }
        actualizarPantallaEncendida()
        reiniciarTemporizadorEstabilidad()
    }

    /**
     * OK corto en un recuadro: actúa al instante dándole el sonido (nunca silencia), lo reanuda si
     * otra app lo había parado y, si es el segundo OK en el mismo secundario, lo hace principal.
     */
    private fun alPulsarOk(login: String) {
        val estado = gestor.estado.value
        val recuadro = estado.buscarPorLogin(login) ?: return
        if (gestor.darSonido(login)) {
            sincronizarVolumenes()
            reanudarElDelSonido()
        }
        if (recuadro.esPrincipal) {
            detectorDobleOk.reiniciar()
        } else if (detectorDobleOk.registrar(login, SystemClock.elapsedRealtime())) {
            intercambiarConPrincipal(login)
        }
    }

    private fun intercambiarConPrincipal(loginSecundario: String) {
        if (!gestor.intercambiarConPrincipal(loginSecundario)) return
        detectorDobleOk.reiniciar()
        detectorTirones.registrarIntercambio(SystemClock.elapsedRealtime())
        reaplicarPuestos()
        reanudarElDelSonido()
    }

    /** Quita un directo a mano: libera su player; no cuenta como fallo del aparato. */
    private fun quitarDirecto(login: String) {
        val eraPrincipal = gestor.estado.value.principal?.login == login
        if (!gestor.quitar(login)) return
        detectorDobleOk.reiniciar()
        liberarPlayer(login)
        if (gestor.estado.value.todosLosRecuadros.isEmpty()) {
            finish()
            return
        }
        detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
        if (eraPrincipal) {
            reaplicarPuestos()
        } else {
            sincronizarVolumenes()
        }
        actualizarPantallaEncendida()
        reiniciarTemporizadorEstabilidad()
    }

    /** «Reintentar» del menú: pide la URL otra vez y vuelve a dar todas las oportunidades. */
    private fun reintentarRecuadro(login: String) {
        gestor.cerrarMenuOpciones()
        val player = playersPorLogin[login] ?: return
        detectorDobleOk.reiniciar()
        principalesReintentados.remove(login)
        trabajosResolucion.remove(login)?.cancel()
        player.stop()
        reanudarEnDirecto(player)
        reintentosRed.reintentarAhora(login)
    }

    /**
     * El dispositivo no pudo con el video del principal: baja un escalón a los secundarios y lo
     * prepara otra vez, una sola vez. Si vuelve a fallar queda en error, sin quitar a nadie.
     */
    private fun manejarFalloDecodificadorPrincipal(login: String) {
        val url = urlsPorLogin[login]
        if (url == null || !principalesReintentados.add(login)) {
            gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Error)
            actualizarPantallaEncendida()
            evaluarInicioTemporizadorEstabilidad()
            return
        }
        gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Cargando)
        val bajados = gestor.bajarSecundariosUnEscalon(alturasActualesPorLogin())
        val estado = gestor.estado.value
        bajados.forEach { bajado ->
            val player = playersPorLogin[bajado] ?: return@forEach
            val recuadro = estado.buscarPorLogin(bajado) ?: return@forEach
            aplicarCalidadAlPuesto(bajado, player, recuadro, estado)
        }
        detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
        if (bajados.isNotEmpty()) programarOcultadoAvisoDegradacion()
        reiniciarTemporizadorEstabilidad()

        trabajosResolucion.remove(login)?.cancel()
        trabajosResolucion[login] = lifecycleScope.launch {
            // Los secundarios acaban primero lo que tenían en el búfer con la calidad anterior.
            delay(if (bajados.isEmpty()) ESPERA_REINTENTO_DECODIFICADOR_MS else BUFFER_MAX_MS.toLong())
            playersPorLogin[login]?.let { prepararUrlEnPlayer(it, url) }
        }
    }

    /** Tras cambiar quién es principal: volúmenes, calidad del puesto y vigilancia de buffering. */
    private fun reaplicarPuestos() {
        val estadoActual = gestor.estado.value
        estadoActual.principal?.let { principal ->
            cancelarTemporizadorBuffering(principal.login)
        }
        sincronizarVolumenes()
        estadoActual.todosLosRecuadros.forEach { recuadro ->
            val player = playersPorLogin[recuadro.login] ?: return@forEach
            aplicarCalidadAlPuesto(recuadro.login, player, recuadro, estadoActual)
            if (!recuadro.esPrincipal && player.playbackState == Player.STATE_BUFFERING) {
                iniciarTemporizadorBuffering(recuadro.login)
            }
        }
    }

    private fun alternarSonido(login: String) {
        if (!gestor.alternarSonido(login)) return
        sincronizarVolumenes()
        reanudarElDelSonido()
    }

    /** Lleva a cada player el volumen y el foco que dice el estado (sonido en un solo directo). */
    private fun sincronizarVolumenes() {
        ordenarTurnosAudio(gestor.estado.value.todosLosRecuadros).forEach { turno ->
            playersPorLogin[turno.login]?.let { aplicarTurnoAudio(it, turno) }
        }
    }

    /** Solo tras una acción de la persona: vuelve a pedir el audio si otra app se lo había quedado. */
    private fun reanudarElDelSonido() {
        val login = gestor.estado.value.loginConSonido ?: return
        playersPorLogin[login]?.let(::reanudarEnDirecto)
    }

    private fun clavePuesto(recuadro: RecuadroMosaico, estado: EstadoMosaico): String =
        if (recuadro.esPrincipal) {
            "principal:${estado.calidadPrincipalEfectiva.name}"
        } else {
            "secundario:${recuadro.calidadEfectiva.name}"
        }

    private fun aplicarCalidadAlPuesto(
        login: String,
        player: ExoPlayer,
        recuadro: RecuadroMosaico,
        estado: EstadoMosaico,
    ) {
        if (recuadro.esPrincipal) {
            aplicarCalidadPrincipalMosaico(player, estado.calidadPrincipalEfectiva)
        } else {
            aplicarCalidadMosaico(player, recuadro.calidadEfectiva)
        }
        calidadAplicadaPorLogin[login] = clavePuesto(recuadro, estado)
    }

    private fun rotarPosicionSecundarios() {
        val nuevaPosicion = gestor.siguientePosicion()
        if (gestor.estado.value.chatVisible) {
            preferencias.guardarPosicionConChat(nuevaPosicion)
        } else {
            preferencias.guardarPosicion(nuevaPosicion)
        }
    }

    private fun alternarChat() {
        preferencias.guardarChatVisible(gestor.alternarChat())
    }

    private fun seleccionarCalidadPrincipal(calidad: CalidadPrincipal) {
        if (!gestor.seleccionarCalidadPrincipal(calidad)) return
        detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
        val estado = gestor.estado.value
        val principal = estado.principal ?: return
        val player = playersPorLogin[principal.login] ?: return
        aplicarCalidadAlPuesto(principal.login, player, principal, estado)
    }

    private fun seleccionarCalidadSecundario(
        login: String,
        calidad: CalidadSecundario,
    ) {
        if (!gestor.seleccionarCalidadSecundario(login, calidad)) return
        detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
        reiniciarTemporizadorEstabilidad()
        val estado = gestor.estado.value
        val recuadro = estado.buscarPorLogin(login) ?: return
        val player = playersPorLogin[login] ?: return
        aplicarCalidadAlPuesto(login, player, recuadro, estado)
    }

    private fun iniciarTemporizadorBuffering(login: String) {
        if (trabajosBuffering[login]?.isActive == true) return
        trabajosBuffering[login] = lifecycleScope.launch {
            delay(UMBRAL_BUFFERING_SECUNDARIO_MS)
            val recuadro = gestor.estado.value.buscarPorLogin(login) ?: return@launch
            val player = playersPorLogin[login] ?: return@launch
            if (!recuadro.esPrincipal &&
                !reintentosRed.tieneReintentoPendiente(login) &&
                player.playbackState == Player.STATE_BUFFERING
            ) {
                ejecutarDegradacionSecundario(login, CausaDegradacion.BufferingProlongado)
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

    private fun alturasActualesPorLogin(): Map<String, Int> =
        playersPorLogin.mapNotNull { (login, player) ->
            alturaActualVideo(player)?.let { login to it }
        }.toMap()

    private fun ejecutarDegradacionSecundario(
        login: String,
        causa: CausaDegradacion,
    ) {
        cancelarTemporizadorBuffering(login)
        val cantidadAntes = gestor.estado.value.todosLosRecuadros.size
        val alturaActual = alturaActualVideo(playersPorLogin[login])
        val resultado = gestor.manejarFalloSecundario(login, alturaActual, causa = causa)
        aplicarResultadoDegradacion(resultado, cantidadAntes, causa)
    }

    private fun ejecutarDegradacionPorTirones() {
        val cantidadAntes = gestor.estado.value.todosLosRecuadros.size
        val resultado = gestor.degradarPorTirones(alturasActualesPorLogin())
        Log.i(TAG_TIRONES, "Acción de degradación por tirones: $resultado")
        aplicarResultadoDegradacion(resultado, cantidadAntes, CausaDegradacion.Tirones)
    }

    private fun aplicarResultadoDegradacion(
        resultado: ResultadoDegradacion,
        cantidadAntes: Int,
        causa: CausaDegradacion,
    ) {
        val desdeTirones = causa == CausaDegradacion.Tirones
        when (resultado) {
            ResultadoDegradacion.Ignorado -> Unit

            is ResultadoDegradacion.CalidadReducida -> {
                val player = playersPorLogin[resultado.login] ?: return
                val estado = gestor.estado.value
                estado.buscarPorLogin(resultado.login)?.let { recuadro ->
                    aplicarCalidadAlPuesto(resultado.login, player, recuadro, estado)
                }
                if (!desdeTirones) {
                    detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
                }
                if (player.playbackState == Player.STATE_IDLE) {
                    val url = urlsPorLogin[resultado.login]
                    if (url != null) {
                        prepararUrlEnPlayer(player, url)
                    } else {
                        player.prepare()
                    }
                }
                if (player.playbackState == Player.STATE_BUFFERING || !desdeTirones) {
                    iniciarTemporizadorBuffering(resultado.login)
                }
                if (resultado.aviso != null) {
                    programarOcultadoAvisoDegradacion()
                }
                reiniciarTemporizadorEstabilidad()
            }

            is ResultadoDegradacion.SinMasEscalones -> {
                Log.i(TAG_RED, "Sin red suficiente en ${resultado.login}; reintentando sin quitarlo")
                playersPorLogin[resultado.login]?.stop()
                actualizarPantallaEncendida()
                reintentosRed.programarReintento(resultado.login)
            }

            is ResultadoDegradacion.Quitado -> {
                if (debeAprenderLimitePorFallo(causa)) {
                    val nuevoMax = preferencias.registrarFalloConDirectos(cantidadAntes)
                    Log.i(
                        CapacidadDispositivo.TAG,
                        "Directo quitado por $causa con $cantidadAntes activos; maxEstable aprendido=$nuevoMax",
                    )
                } else {
                    Log.i(
                        CapacidadDispositivo.TAG,
                        "Directo quitado por $causa con $cantidadAntes activos; no se guarda maxEstable",
                    )
                }
                liberarPlayer(resultado.login)
                // Si el quitado tenía el sonido, el gestor ya se lo pasó al principal.
                sincronizarVolumenes()
                detectorTirones.eliminarPlayer(resultado.login)
                if (!desdeTirones) {
                    detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
                }
                programarOcultadoAvisoDegradacion()
                actualizarPantallaEncendida()
                reiniciarTemporizadorEstabilidad()
            }
        }
    }

    private fun evaluarInicioTemporizadorEstabilidad() {
        val recuadros = gestor.estado.value.todosLosRecuadros
        val activos = recuadros.count {
            it.estado == EstadoRecuadro.Reproduciendo || it.estado == EstadoRecuadro.Buffering
        }
        val reproduciendo = recuadros.count { it.estado == EstadoRecuadro.Reproduciendo }
        if (reproduciendo < MIN_DIRECTOS_MOSAICO) {
            if (activos < MIN_DIRECTOS_MOSAICO) {
                cancelarTemporizadorEstabilidad()
            }
            return
        }
        if (trabajoEstabilidad?.isActive == true && cantidadObjetivoEstabilidad == activos) {
            return
        }
        iniciarTemporizadorEstabilidad(activos)
    }

    private fun iniciarTemporizadorEstabilidad(cantidad: Int) {
        cancelarTemporizadorEstabilidad()
        if (cantidad < MIN_DIRECTOS_MOSAICO) return
        cantidadObjetivoEstabilidad = cantidad
        trabajoEstabilidad = lifecycleScope.launch {
            delay(DURACION_ESTABILIDAD_MOSAICO_MS)
            val activosFinales = gestor.estado.value.todosLosRecuadros.count {
                it.estado == EstadoRecuadro.Reproduciendo || it.estado == EstadoRecuadro.Buffering
            }
            if (activosFinales >= MIN_DIRECTOS_MOSAICO) {
                val nuevoMax = preferencias.registrarEstabilidadConDirectos(activosFinales)
                Log.i(
                    CapacidadDispositivo.TAG,
                    "Estabilidad confirmada tras 5 min con $activosFinales directos; maxEstable=$nuevoMax",
                )
            }
        }
    }

    private fun reiniciarTemporizadorEstabilidad() {
        cancelarTemporizadorEstabilidad()
        evaluarInicioTemporizadorEstabilidad()
    }

    private fun cancelarTemporizadorEstabilidad() {
        trabajoEstabilidad?.cancel()
        trabajoEstabilidad = null
        cantidadObjetivoEstabilidad = 0
    }

    private fun programarOcultadoAvisoDegradacion() {
        trabajoAvisoDegradacion?.cancel()
        trabajoAvisoDegradacion = lifecycleScope.launch {
            delay(DURACION_AVISO_DEGRADACION_MS)
            gestor.limpiarAvisoDegradacion()
        }
    }

    @OptIn(UnstableApi::class)
    private fun liberarPlayer(login: String) {
        trabajosResolucion.remove(login)?.cancel()
        trabajosBuffering.remove(login)?.cancel()
        if (::reintentosRed.isInitialized) {
            reintentosRed.cancelar(login)
        }
        urlsPorLogin.remove(login)
        principalesReintentados.remove(login)
        calidadAplicadaPorLogin.remove(login)
        detectorTirones.eliminarPlayer(login)
        val listener = listenersPorLogin.remove(login)
        val analyticsListener = analyticsListenersPorLogin.remove(login)
        val player = playersPorLogin.remove(login)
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

    private fun liberarTodosLosPlayers() {
        trabajoInicioPlayers?.cancel()
        trabajoInicioPlayers = null
        trabajoAvisoDegradacion?.cancel()
        trabajoAvisoDegradacion = null
        // Sin ese trabajo nadie quitaría el aviso al volver.
        gestor.limpiarAvisoDegradacion()
        if (::reintentosRed.isInitialized) {
            reintentosRed.cancelarTodos()
        }
        cancelarTemporizadorEstabilidad()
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

    private fun extraerCanales(
        loginsCrudos: List<String>?,
        nombresCrudos: List<String>?,
    ): List<CanalMosaico> {
        val logins = loginsCrudos.orEmpty()
        val nombres = nombresCrudos.orEmpty()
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
        const val TAG_TIRONES = "MosaicoTirones"
        const val TAG_RED = "MosaicoRed"

        internal const val BUFFER_MIN_MS = 2_500
        internal const val BUFFER_MAX_MS = 8_000
        private const val BUFFER_INICIO_MS = 1_500
        private const val BUFFER_REBUFFER_MS = 2_500
        // Menor que BUFFER_MAX_MS para que el adaptativo pueda subir de calidad con el búfer del mosaico.
        internal const val MIN_BUFFER_SUBIR_CALIDAD_MS = 4_000
        private const val DURACION_AVISO_DEGRADACION_MS = 5_000L
        private const val ESPERA_REINTENTO_DECODIFICADOR_MS = 1_000L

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
