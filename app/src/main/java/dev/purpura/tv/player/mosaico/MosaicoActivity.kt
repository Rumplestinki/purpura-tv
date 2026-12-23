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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.player.ClienteHttp
import dev.purpura.tv.player.stream.ResolvedorTwitchGql
import dev.purpura.tv.player.stream.StreamResolver
import dev.purpura.tv.ui.avisos.AnfitrionAvisos
import dev.purpura.tv.ui.avisos.AvisoEnMosaico
import dev.purpura.tv.ui.mosaico.PantallaMosaico
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MosaicoActivity : ComponentActivity() {

    private val resolvedor: StreamResolver by lazy {
        ResolvedorTwitchGql(ClienteHttp.instancia)
    }

    private val preferencias: PreferenciasMosaico by lazy {
        PreferenciasMosaico(this)
    }

    // Estado de Compose: al llegar otro Intent la pantalla tiene que pasar a pintar el gestor nuevo.
    private var gestorActual by mutableStateOf<GestorMosaico?>(null)
    private var gestor: GestorMosaico
        get() = checkNotNull(gestorActual) { "El gestor se crea en onCreate" }
        set(nuevo) {
            gestorActual = nuevo
        }
    private val detectorTirones = DetectorTirones(ahoraInicialMs = SystemClock.elapsedRealtime())
    private val detectorDobleOk = DetectorDobleOk()
    private val estabilidad: EstabilidadMosaico by lazy {
        EstabilidadMosaico(
            scope = lifecycleScope,
            gestor = { gestor },
            preferencias = preferencias,
            onEvento = { mensaje -> Log.i(CapacidadDispositivo.TAG, mensaje) },
        )
    }
    private val players: PlayersMosaico by lazy {
        PlayersMosaico(
            context = this,
            scope = lifecycleScope,
            resolvedor = resolvedor,
            gestor = { gestor },
            detectorTirones = detectorTirones,
            estabilidad = estabilidad,
            alCambiarReproduccion = ::actualizarPantallaEncendida,
            alPerderCuadros = { login, cuadros, elapsedMs, fps ->
                degradacion.alPerderCuadros(login, cuadros, elapsedMs, fps)
            },
            alFallarSecundario = { login, causa -> degradacion.degradarSecundario(login, causa) },
            alFallarDecodificadorPrincipal = { login ->
                degradacion.manejarFalloDecodificadorPrincipal(login)
            },
        )
    }
    private val degradacion: DegradacionMosaico by lazy {
        DegradacionMosaico(
            scope = lifecycleScope,
            gestor = { gestor },
            players = players,
            detectorTirones = detectorTirones,
            estabilidad = estabilidad,
            preferencias = preferencias,
            alCambiarReproduccion = ::actualizarPantallaEncendida,
        )
    }
    private var trabajoInicioPlayers: Job? = null
    private var iniciado: Boolean = false
    private var maxRecomendado by mutableIntStateOf(
        CapacidadDispositivo.estimacionEnMemoria()?.maxDirectos ?: MAX_DIRECTOS_MOSAICO,
    )
    private lateinit var anfitrionAvisos: AnfitrionAvisos
    private lateinit var etiquetas: EtiquetasMosaicoActividad
    private var trabajoObservarMenu: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gestor = crearGestor(intent, savedInstanceState)
        players.estrenarReintentosRed()
        etiquetas = EtiquetasMosaicoActividad(lifecycleScope)
        etiquetas.mostrarYReiniciar()
        anfitrionAvisos = AnfitrionAvisos(
            avisos = (application as? PurpuraApp)?.vigilanteDirectos?.avisos ?: emptyFlow(),
            alcance = lifecycleScope,
            canalesEnPantalla = { gestor.estado.value.todosLosRecuadros.map { it.login } },
            panelAbierto = { gestor.estado.value.hayMenuAbierto },
        )
        lifecycle.addObserver(anfitrionAvisos)
        observarMenuAbierto()

        setContent {
            PurpuraTvTheme {
                // Con otro gestor la pantalla empieza de cero, también el foco.
                key(gestor) {
                    val estado by gestor.estado.collectAsState()
                    PantallaMosaico(
                        estado = estado,
                        playersPorLogin = players.playersPorLogin,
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
                        onAbrirSelectorCalidad = { login, paraLosDemas ->
                            gestor.abrirSelectorCalidad(login, paraLosDemas)
                        },
                        onCerrarSelectorCalidad = { gestor.cerrarSelectorCalidad() },
                        onSeleccionarCalidadPrincipal = ::seleccionarCalidadPrincipal,
                        onSeleccionarCalidadSecundario = ::seleccionarCalidadSecundario,
                        onSeleccionarCalidadDemas = ::seleccionarCalidadDemas,
                        onCerrar = ::finish,
                    )
                    AvisoEnMosaico(
                        anfitrion = anfitrionAvisos,
                        chatVisible = estado.chatVisible && estado.canalChat != null,
                        avisoCalidadVisible = estado.avisoDegradacion != null,
                    )
                }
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
                    anfitrionAvisos.alCambiarPanel()
                }
        }
    }

    /** Canales actuales (el principal primero) para no revivir los quitados si Android recrea la actividad. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val recuadros = (gestorActual ?: return).estado.value.todosLosRecuadros
        outState.putStringArrayList(EXTRA_LOGINS, ArrayList(recuadros.map { it.login }))
        outState.putStringArrayList(EXTRA_NOMBRES, ArrayList(recuadros.map { it.nombreVisible }))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        liberarTodosLosPlayers()
        gestor = crearGestor(intent, null)
        detectorDobleOk.reiniciar()
        players.estrenarReintentosRed()
        etiquetas.mostrarYReiniciar()
        observarMenuAbierto()
        if (iniciado) {
            iniciarTodosLosPlayers()
        }
    }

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

    private fun iniciarTodosLosPlayers() {
        liberarTodosLosPlayers()
        // Si llega otro Intent este trabajo se cancela; aun así, solo toca el gestor con el que empezó.
        val gestor = gestor
        trabajoInicioPlayers = lifecycleScope.launch {
            val recomendacion = CapacidadDispositivo.obtenerRecomendacionFinal(
                context = this@MosaicoActivity,
                preferencias = preferencias,
            )
            maxRecomendado = recomendacion.maxDirectos
            gestor.aplicarCalidadInicialRecomendada(recomendacion.calidadInicial)
            detectorTirones.registrarInicio(SystemClock.elapsedRealtime())
            // Los añadidos durante la espera ya tienen player: solo reciben la calidad recomendada.
            players.reaplicarPuestos()
            val recuadros = gestor.estado.value.todosLosRecuadros
            recuadrosSinPlayer(recuadros, players.playersPorLogin.keys).forEach { recuadro ->
                gestor.actualizarEstadoRecuadro(recuadro.login, EstadoRecuadro.Cargando)
                players.crearYResolver(recuadro)
            }
        }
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
    private fun agregarDirecto(canal: CanalMosaico) {
        val loginLimpio = canal.login.trim()
        if (!gestor.agregar(canal)) return
        detectorDobleOk.reiniciar()
        val recuadroNuevo = gestor.estado.value.buscarPorLogin(loginLimpio) ?: return
        detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
        if (iniciado) {
            players.crearYResolver(recuadroNuevo)
        }
        actualizarPantallaEncendida()
        estabilidad.reiniciar()
    }

    /**
     * OK corto en un recuadro: actúa al instante dándole el sonido (nunca silencia), lo reanuda si
     * otra app lo había parado y, si es el segundo OK en el mismo secundario, lo hace principal.
     */
    private fun alPulsarOk(login: String) {
        val estado = gestor.estado.value
        val recuadro = estado.buscarPorLogin(login) ?: return
        if (gestor.darSonido(login)) {
            players.sincronizarVolumenes()
            players.reanudarElDelSonido()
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
        players.reaplicarPuestos()
        players.reanudarElDelSonido()
    }

    /** Quita un directo a mano: libera su player; no cuenta como fallo del aparato. */
    private fun quitarDirecto(login: String) {
        val eraPrincipal = gestor.estado.value.principal?.login == login
        if (!gestor.quitar(login)) return
        detectorDobleOk.reiniciar()
        players.liberar(login)
        if (gestor.estado.value.todosLosRecuadros.isEmpty()) {
            finish()
            return
        }
        detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
        if (eraPrincipal) {
            players.reaplicarPuestos()
        } else {
            players.sincronizarVolumenes()
        }
        actualizarPantallaEncendida()
        estabilidad.reiniciar()
    }

    /** «Reintentar» del menú: pide la URL otra vez y vuelve a dar todas las oportunidades. */
    private fun reintentarRecuadro(login: String) {
        gestor.cerrarMenuOpciones()
        if (login !in players.playersPorLogin) return
        detectorDobleOk.reiniciar()
        players.reintentarAhora(login)
    }

    private fun alternarSonido(login: String) {
        if (!gestor.alternarSonido(login)) return
        players.sincronizarVolumenes()
        players.reanudarElDelSonido()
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
        val principal = gestor.estado.value.principal ?: return
        players.aplicarCalidad(principal.login)
    }

    private fun seleccionarCalidadSecundario(
        login: String,
        calidad: CalidadSecundario,
    ) {
        if (!gestor.seleccionarCalidadSecundario(login, calidad)) return
        detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
        estabilidad.reiniciar()
        players.aplicarCalidad(login)
    }

    /** Misma calidad para todos los demás. No cierra el menú ni la tira: eso lo decide la pantalla. */
    private fun seleccionarCalidadDemas(calidad: CalidadSecundario) {
        val cambiados = gestor.seleccionarCalidadDemas(calidad)
        players.aplicarCalidadesPendientes()
        if (cambiados.isNotEmpty()) estabilidad.reiniciar()
    }

    private fun liberarTodosLosPlayers() {
        trabajoInicioPlayers?.cancel()
        trabajoInicioPlayers = null
        degradacion.quitarAviso()
        players.cancelarReintentosRed()
        estabilidad.cancelar()
        players.liberarTodos()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun actualizarPantallaEncendida() {
        if (players.algunoReproduciendo) {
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

        internal const val BUFFER_MIN_MS = 2_500
        internal const val BUFFER_MAX_MS = 8_000
        // Menor que BUFFER_MAX_MS para que el adaptativo pueda subir de calidad con el búfer del mosaico.
        internal const val MIN_BUFFER_SUBIR_CALIDAD_MS = 4_000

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
