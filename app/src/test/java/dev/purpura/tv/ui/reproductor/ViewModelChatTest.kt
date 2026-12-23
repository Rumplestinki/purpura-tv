package dev.purpura.tv.ui.reproductor

import android.content.SharedPreferences
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import dev.purpura.tv.datos.chat.AvisoChat
import dev.purpura.tv.datos.chat.EventoChat
import dev.purpura.tv.datos.chat.MensajeChat
import dev.purpura.tv.datos.chat.Segmento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelChatTest {

    private val dispatcherPrueba = StandardTestDispatcher()

    @Before
    fun preparar() {
        Dispatchers.setMain(dispatcherPrueba)
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun mensajePrueba(id: String, usuario: String = "usuario", texto: String = "hola") =
        MensajeChat(
            id = id,
            usuario = usuario,
            colorUsuario = null,
            insignias = emptyList(),
            segmentos = listOf(Segmento.Texto(texto)),
            esAccion = false,
        )

    @Test
    fun limitaMensajesVisiblesA150DescartandoLosMasViejos() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 256)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })

        viewModel.conectar("canal")
        advanceUntilIdle()

        flujo.emit(EventoChat.Conectado)
        for (i in 1..175) {
            flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m$i", texto = "msg $i")))
        }
        advanceUntilIdle()

        val estado = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(ViewModelChat.MAX_MENSAJES_VISIBLES, estado.mensajes.size)
        assertEquals("m26", estado.mensajes.first().id)
        assertEquals("m175", estado.mensajes.last().id)
    }

    @Test
    fun aplicaBorradoPorIdYPorUsuarioYLimpiezaTotal() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 32)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })

        viewModel.conectar("canal")
        advanceUntilIdle()

        flujo.emit(EventoChat.Conectado)
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "1", usuario = "Ana")))
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "2", usuario = "BotSpam")))
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "3", usuario = "Luis")))
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "4", usuario = "botspam")))
        advanceUntilIdle()

        // Borrado por id (CLEARMSG)
        flujo.emit(EventoChat.Borrado(idMensaje = "1", usuario = "Ana"))
        advanceUntilIdle()
        val trasId = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(listOf("2", "3", "4"), trasId.mensajes.map { it.id })

        // Borrado por usuario (CLEARCHAT usuario, sin distinguir mayúsculas)
        flujo.emit(EventoChat.Borrado(idMensaje = null, usuario = "botspam"))
        advanceUntilIdle()
        val trasUsuario = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(listOf("3"), trasUsuario.mensajes.map { it.id })

        // Borrado total (CLEARCHAT sin usuario)
        flujo.emit(EventoChat.Borrado(idMensaje = null, usuario = null))
        advanceUntilIdle()
        val trasTotal = viewModel.estado.value as EstadoChat.Conectado
        assertTrue(trasTotal.mensajes.isEmpty())
    }

    @Test
    fun desconectadoPasaAReconectandoConservandoLosMensajes() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 16)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })

        viewModel.conectar("canal")
        advanceUntilIdle()

        val msg = mensajePrueba(id = "m1", usuario = "Espectador")
        flujo.emit(EventoChat.Conectado)
        flujo.emit(EventoChat.Mensaje(msg))
        flujo.emit(EventoChat.Desconectado(reintentoEnMs = 4_000L))
        advanceUntilIdle()

        val reconectando = viewModel.estado.value as EstadoChat.Reconectando
        assertEquals(4_000L, reconectando.enMs)
        assertEquals(listOf(msg), reconectando.mensajes)

        // Al iniciar nuevo intento no pierde los mensajes previos
        flujo.emit(EventoChat.Conectando)
        advanceUntilIdle()
        val intentando = viewModel.estado.value as EstadoChat.Reconectando
        assertEquals(listOf(msg), intentando.mensajes)

        // Al reconectar vuelve a Conectado conservando los mensajes
        flujo.emit(EventoChat.Conectado)
        advanceUntilIdle()
        val conectado = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(listOf(msg), conectado.mensajes)
    }

    @Test
    fun cancelarColeccionAlLimpiarElViewModel() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>()
        var flujoCancelado = false
        val store = ViewModelStore()
        val owner = object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = store
        }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ViewModelChat(
                    fuenteEventos = {
                        flujo.onCompletion { causa ->
                            if (causa != null) {
                                flujoCancelado = true
                            }
                        }
                    },
                ) as T
        }

        val viewModel = ViewModelProvider(owner, factory)[ViewModelChat::class.java]
        viewModel.conectar("canal")
        advanceUntilIdle()

        store.clear()
        advanceUntilIdle()

        assertTrue("El flujo del chat debe cancelarse al limpiar el ViewModel", flujoCancelado)
    }

    @Test
    fun ciclarModoSigueOrdenYGuardaEnPreferencias() {
        var guardado: ModoChat = ModoChat.LADO_A_LADO
        val preferencias = object : PreferenciasModoChat {
            override fun leer(): ModoChat = guardado
            override fun guardar(modo: ModoChat) {
                guardado = modo
            }
        }
        val viewModel = ViewModelChat(
            fuenteEventos = { MutableSharedFlow() },
            preferenciasModo = preferencias,
        )

        assertEquals(ModoChat.LADO_A_LADO, viewModel.modo.value)
        assertEquals(ModoChat.SUPERPUESTO, viewModel.ciclarModo())
        assertEquals(ModoChat.SUPERPUESTO, guardado)
        assertEquals(ModoChat.OCULTO, viewModel.ciclarModo())
        assertEquals(ModoChat.OCULTO, guardado)
        assertEquals(ModoChat.LADO_A_LADO, viewModel.ciclarModo())
        assertEquals(ModoChat.LADO_A_LADO, guardado)
    }

    @Test
    fun mantenerChatMientrasIniciadoDesconectaEnOnStopYReconectaEnOnStartSinPerderModo() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>()
        var conexiones = 0
        var cancelaciones = 0
        var modoGuardado = ModoChat.LADO_A_LADO
        val preferencias = object : PreferenciasModoChat {
            override fun leer(): ModoChat = modoGuardado
            override fun guardar(modo: ModoChat) {
                modoGuardado = modo
            }
        }
        val viewModel = ViewModelChat(
            fuenteEventos = {
                conexiones++
                flujo.onCompletion { causa ->
                    if (causa != null) {
                        cancelaciones++
                    }
                }
            },
            preferenciasModo = preferencias,
        )
        val owner = object : LifecycleOwner {
            override val lifecycle: LifecycleRegistry = LifecycleRegistry.createUnsafe(this)
        }
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        val trabajo = launch {
            mantenerChatMientrasIniciado(
                lifecycle = owner.lifecycle,
                viewModelChat = viewModel,
                canal = "canal",
                debeConectar = true,
            )
        }
        advanceUntilIdle()
        assertEquals(0, conexiones)

        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        advanceUntilIdle()
        assertEquals(1, conexiones)
        assertEquals(0, cancelaciones)

        // El usuario cambia el modo de chat antes de ir a segundo plano
        assertEquals(ModoChat.SUPERPUESTO, viewModel.ciclarModo())

        // Al pulsar Inicio (onStop) se desconecta sin perder el modo elegido
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        advanceUntilIdle()
        assertEquals(1, cancelaciones)
        assertEquals(ModoChat.SUPERPUESTO, viewModel.modo.value)
        assertEquals(ModoChat.SUPERPUESTO, modoGuardado)

        // Al volver (onStart) reconecta y conserva el modo elegido
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        advanceUntilIdle()
        assertEquals(2, conexiones)
        assertEquals(1, cancelaciones)
        assertEquals(ModoChat.SUPERPUESTO, viewModel.modo.value)

        // Al salir de la pantalla (cancelar el efecto) vuelve a desconectar
        trabajo.cancel()
        advanceUntilIdle()
        assertEquals(2, cancelaciones)
    }

    @Test
    fun mantenerChatMientrasIniciadoDesconectaSiNoDebeConectarSinPerderModo() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>()
        var conexiones = 0
        var cancelaciones = 0
        val viewModel = ViewModelChat(
            fuenteEventos = {
                conexiones++
                flujo.onCompletion { causa ->
                    if (causa != null) {
                        cancelaciones++
                    }
                }
            },
        )
        val owner = object : LifecycleOwner {
            override val lifecycle: LifecycleRegistry = LifecycleRegistry.createUnsafe(this)
        }
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)

        viewModel.conectar("canal")
        viewModel.ciclarModo()
        advanceUntilIdle()
        assertEquals(1, conexiones)
        assertEquals(ModoChat.SUPERPUESTO, viewModel.modo.value)

        mantenerChatMientrasIniciado(
            lifecycle = owner.lifecycle,
            viewModelChat = viewModel,
            canal = "canal",
            debeConectar = false,
        )
        advanceUntilIdle()

        assertEquals(1, cancelaciones)
        assertEquals(1, conexiones)
        assertEquals(ModoChat.SUPERPUESTO, viewModel.modo.value)
    }

    @Test
    fun cambiarDeCanalSinCerrarPantallaMantieneConectadoAlCanalNuevo() = runTest(dispatcherPrueba) {
        val flujos = mutableMapOf<String, MutableSharedFlow<EventoChat>>()
        val conexiones = mutableMapOf<String, Int>()
        val cancelaciones = mutableMapOf<String, Int>()
        val viewModel = ViewModelChat(
            fuenteEventos = { canal ->
                conexiones[canal] = (conexiones[canal] ?: 0) + 1
                val flujo = flujos.getOrPut(canal) { MutableSharedFlow(extraBufferCapacity = 8) }
                flujo.onCompletion { causa ->
                    if (causa != null) {
                        cancelaciones[canal] = (cancelaciones[canal] ?: 0) + 1
                    }
                }
            },
        )
        val owner = object : LifecycleOwner {
            override val lifecycle: LifecycleRegistry = LifecycleRegistry.createUnsafe(this)
        }
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)

        val dispatcherComposicion = StandardTestDispatcher(testScheduler)
        val trabajoA = launch(dispatcherComposicion) {
            mantenerChatMientrasIniciado(
                lifecycle = owner.lifecycle,
                viewModelChat = viewModel,
                canal = "canala",
                debeConectar = true,
            )
        }
        advanceUntilIdle()
        assertEquals(1, conexiones["canala"])
        assertEquals(null, cancelaciones["canala"])

        // Al pasar por onStop -> cambio de canal (onNewIntent) -> onStart,
        // el efecto viejo (A) se cancela mientras el efecto nuevo (B) conecta al canal B
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        advanceUntilIdle()
        assertEquals(1, cancelaciones["canala"])

        trabajoA.cancel()
        val trabajoB = launch(UnconfinedTestDispatcher(testScheduler)) {
            mantenerChatMientrasIniciado(
                lifecycle = owner.lifecycle,
                viewModelChat = viewModel,
                canal = "canalb",
                debeConectar = true,
            )
        }
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        advanceUntilIdle()

        assertEquals(1, cancelaciones["canala"])
        assertEquals(1, conexiones["canalb"])
        assertEquals(null, cancelaciones["canalb"])

        // El canal B sigue conectado y recibe mensajes normalmente
        flujos.getValue("canalb").emit(EventoChat.Conectado)
        flujos.getValue("canalb").emit(EventoChat.Mensaje(mensajePrueba(id = "b1", texto = "en canal B")))
        advanceUntilIdle()
        val estado = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(listOf("b1"), estado.mensajes.map { it.id })

        trabajoB.cancel()
        advanceUntilIdle()
        assertEquals(1, cancelaciones["canalb"])
    }

    @Test
    fun rotacionYValorDesconocidoEnAnchoChatYLetraChat() {
        assertEquals(AnchoChat.MEDIANO, AnchoChat.CHICO.siguiente())
        assertEquals(AnchoChat.GRANDE, AnchoChat.MEDIANO.siguiente())
        assertEquals(AnchoChat.CHICO, AnchoChat.GRANDE.siguiente())

        AnchoChat.entries.forEach { opcion ->
            assertEquals(opcion, AnchoChat.desdeValor(opcion.valorPreferencia))
        }
        assertEquals(AnchoChat.MEDIANO, AnchoChat.desdeValor(null))
        assertEquals(AnchoChat.MEDIANO, AnchoChat.desdeValor(""))
        assertEquals(AnchoChat.MEDIANO, AnchoChat.desdeValor("desconocido"))

        assertEquals(LetraChat.MEDIANA, LetraChat.CHICA.siguiente())
        assertEquals(LetraChat.GRANDE, LetraChat.MEDIANA.siguiente())
        assertEquals(LetraChat.CHICA, LetraChat.GRANDE.siguiente())

        LetraChat.entries.forEach { opcion ->
            assertEquals(opcion, LetraChat.desdeValor(opcion.valorPreferencia))
        }
        assertEquals(LetraChat.MEDIANA, LetraChat.desdeValor(null))
        assertEquals(LetraChat.MEDIANA, LetraChat.desdeValor(""))
        assertEquals(LetraChat.MEDIANA, LetraChat.desdeValor("gigante"))
    }

    @Test
    fun preferenciasGuardanYLeenAnchoYLetraSinTocarModo() {
        val mapa = linkedMapOf<String, Any?>()
        val sharedPrefs = SharedPreferencesEnMemoria(mapa)
        val prefs = PreferenciasModoChatSharedPrefs(sharedPrefs)

        assertEquals(ModoChat.LADO_A_LADO, prefs.leer())
        assertEquals(AnchoChat.MEDIANO, prefs.leerAncho())
        assertEquals(LetraChat.MEDIANA, prefs.leerLetra())

        prefs.guardar(ModoChat.SUPERPUESTO)
        prefs.guardarAncho(AnchoChat.GRANDE)
        prefs.guardarLetra(LetraChat.CHICA)

        assertEquals("superpuesto", mapa[ModoChat.CLAVE_MODO])
        assertEquals("grande", mapa[AnchoChat.CLAVE_ANCHO])
        assertEquals("chica", mapa[LetraChat.CLAVE_LETRA])

        assertEquals(ModoChat.SUPERPUESTO, prefs.leer())
        assertEquals(AnchoChat.GRANDE, prefs.leerAncho())
        assertEquals(LetraChat.CHICA, prefs.leerLetra())

        // Cambiar modo no altera ancho ni letra
        prefs.guardar(ModoChat.OCULTO)
        assertEquals(ModoChat.OCULTO, prefs.leer())
        assertEquals(AnchoChat.GRANDE, prefs.leerAncho())
        assertEquals(LetraChat.CHICA, prefs.leerLetra())

        // Valores corruptos caen al valor por defecto
        mapa[AnchoChat.CLAVE_ANCHO] = "invalido"
        mapa[LetraChat.CLAVE_LETRA] = "invalido"
        assertEquals(AnchoChat.MEDIANO, prefs.leerAncho())
        assertEquals(LetraChat.MEDIANA, prefs.leerLetra())
    }

    @Test
    fun cambiarAnchoYLetraGuardaSinReconectarNiBorrarMensajes() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 16)
        var conexiones = 0
        var cancelaciones = 0
        val mapa = linkedMapOf<String, Any?>(
            ModoChat.CLAVE_MODO to ModoChat.SUPERPUESTO.valorPreferencia,
        )
        val prefs = PreferenciasModoChatSharedPrefs(SharedPreferencesEnMemoria(mapa))
        val viewModel = ViewModelChat(
            fuenteEventos = {
                conexiones++
                flujo.onCompletion { causa ->
                    if (causa != null) {
                        cancelaciones++
                    }
                }
            },
            preferenciasModo = prefs,
        )

        viewModel.conectar("canal")
        advanceUntilIdle()
        val msg1 = mensajePrueba(id = "m1", texto = "primero")
        val msg2 = mensajePrueba(id = "m2", texto = "segundo")
        flujo.emit(EventoChat.Conectado)
        flujo.emit(EventoChat.Mensaje(msg1))
        flujo.emit(EventoChat.Mensaje(msg2))
        advanceUntilIdle()

        assertEquals(ModoChat.SUPERPUESTO, viewModel.modo.value)
        assertEquals(AnchoChat.MEDIANO, viewModel.ancho.value)
        assertEquals(LetraChat.MEDIANA, viewModel.letra.value)

        assertEquals(AnchoChat.GRANDE, viewModel.ciclarAncho())
        assertEquals(AnchoChat.CHICO, viewModel.ciclarAncho())
        assertEquals(LetraChat.GRANDE, viewModel.ciclarLetra())
        assertEquals(LetraChat.CHICA, viewModel.ciclarLetra())
        advanceUntilIdle()

        assertEquals(1, conexiones)
        assertEquals(0, cancelaciones)
        assertEquals(ModoChat.SUPERPUESTO, viewModel.modo.value)
        assertEquals(AnchoChat.CHICO, prefs.leerAncho())
        assertEquals(LetraChat.CHICA, prefs.leerLetra())
        assertEquals(ModoChat.SUPERPUESTO, prefs.leer())

        val estado = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(listOf(msg1, msg2), estado.mensajes)
    }

    @Test
    fun cienMensajesEnUnSegundoPublicanComoMuchoOchoVecesSinPerderOrden() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 256)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })

        viewModel.conectar("canal")
        runCurrent()
        flujo.emit(EventoChat.Conectado)
        runCurrent()

        val publicaciones = mutableListOf<EstadoChat.Conectado>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.estado.collect { estado ->
                if (estado is EstadoChat.Conectado && estado.mensajes.isNotEmpty()) {
                    publicaciones.add(estado)
                }
            }
        }

        for (i in 1..100) {
            flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m$i", texto = "msg $i")))
            advanceTimeBy(10L)
        }
        advanceUntilIdle()

        assertTrue(
            "Se esperaban como mucho 8 publicaciones y hubo ${publicaciones.size}",
            publicaciones.size <= 8,
        )
        assertTrue("Debe haber al menos 2 publicaciones al agrupar por tandas", publicaciones.size >= 2)
        val final = viewModel.estado.value as EstadoChat.Conectado
        assertEquals((1..100).map { "m$it" }, final.mensajes.map { it.id })
        assertEquals(final.mensajes.asReversed().map { it.id }, final.tramos.directos.map { it.id })
    }

    @Test
    fun mensajeSueltoTrasCalmaSaleSinEsperar() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 16)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })

        viewModel.conectar("canal")
        runCurrent()
        flujo.emit(EventoChat.Conectado)
        runCurrent()

        // Primer mensaje sale en t = 0 sin avanzar el reloj
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m1", texto = "hola")))
        runCurrent()
        val trasPrimero = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(listOf("m1"), trasPrimero.mensajes.map { it.id })

        // Tras pasar la calma (> 150 ms), el siguiente mensaje suelto también sale al instante
        advanceTimeBy(ViewModelChat.INTERVALO_TANDA_MS + 1L)
        runCurrent()
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m2", texto = "buenas")))
        runCurrent()
        val trasSegundo = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(listOf("m1", "m2"), trasSegundo.mensajes.map { it.id })
    }

    @Test
    fun borradoConMensajesPendientesBorraTambienElPendienteYPublicaEnseguida() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 16)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })

        viewModel.conectar("canal")
        runCurrent()
        flujo.emit(EventoChat.Conectado)
        runCurrent()

        // m1 sale al instante y abre la ventana de tanda
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m1", usuario = "Ana")))
        runCurrent()
        assertEquals(listOf("m1"), (viewModel.estado.value as EstadoChat.Conectado).mensajes.map { it.id })

        // m2 y m3 quedan pendientes dentro de los 150 ms
        advanceTimeBy(20L)
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m2", usuario = "Spam")))
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m3", usuario = "Luis")))
        runCurrent()
        assertEquals(listOf("m1"), (viewModel.estado.value as EstadoChat.Conectado).mensajes.map { it.id })

        // Un borrado por id alcanza el pendiente y publica enseguida sin esperar
        flujo.emit(EventoChat.Borrado(idMensaje = "m2", usuario = "Spam"))
        runCurrent()
        val trasBorrado = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(listOf("m1", "m3"), trasBorrado.mensajes.map { it.id })

        // También un borrado por usuario alcanza mensajes pendientes
        advanceTimeBy(20L)
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m4", usuario = "Bot")))
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m5", usuario = "Marta")))
        runCurrent()
        assertEquals(listOf("m1", "m3"), (viewModel.estado.value as EstadoChat.Conectado).mensajes.map { it.id })

        flujo.emit(EventoChat.Borrado(idMensaje = null, usuario = "bot"))
        runCurrent()
        val trasBorradoUsuario = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(listOf("m1", "m3", "m5"), trasBorradoUsuario.mensajes.map { it.id })
    }

    @Test
    fun borradoPorUsuarioComparaElLoginYNoElNombreVisible() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 16)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })
        viewModel.conectar("canal")
        runCurrent()

        flujo.emit(EventoChat.Conectado)
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "1", usuario = "花子").copy(login = "hanako")))
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "2", usuario = "Hanako").copy(login = "otra")))
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "3", usuario = "Hanako")))
        advanceUntilIdle()

        flujo.emit(EventoChat.Borrado(idMensaje = null, usuario = "hanako"))
        advanceUntilIdle()

        assertEquals(listOf("2"), (viewModel.estado.value as EstadoChat.Conectado).mensajes.map { it.id })
    }

    @Test
    fun unaOleadaDeExpulsionesSinMensajesQueBorrarPublicaPorTandas() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 16)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })
        viewModel.conectar("canal")
        runCurrent()
        flujo.emit(EventoChat.Conectado)
        runCurrent()

        var publicaciones = -1 // la primera lectura es el estado ya publicado
        val observador = launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.estado.collect { publicaciones++ }
        }
        repeat(100) { i ->
            flujo.emit(EventoChat.Borrado(idMensaje = null, usuario = "bot$i"))
            flujo.emit(
                EventoChat.Mensaje(
                    mensajePrueba(id = "s$i", usuario = "bot$i")
                        .copy(login = "bot$i", aviso = AvisoChat.Sancion(segundos = null)),
                ),
            )
            advanceTimeBy(10L)
        }
        advanceUntilIdle()
        observador.cancel()

        assertTrue("Publicó $publicaciones veces", publicaciones in 1..8)
        val fila = (viewModel.estado.value as EstadoChat.Conectado).mensajes.single()
        assertEquals("La fila crece sin cambiar de id", "s0", fila.id)
        assertEquals("bot99", fila.usuario)
        assertEquals(AvisoChat.Sancion(segundos = null, otros = 99), fila.aviso)
    }

    private fun sancion(usuario: String, segundos: Long? = null) =
        mensajePrueba(id = "s-$usuario-$segundos", usuario = usuario)
            .copy(login = usuario, segmentos = emptyList(), aviso = AvisoChat.Sancion(segundos))

    /** Como Twitch: primero se borran sus mensajes y luego llega el aviso. */
    private suspend fun MutableSharedFlow<EventoChat>.sancionar(usuario: String, segundos: Long? = null) {
        emit(EventoChat.Borrado(idMensaje = null, usuario = usuario))
        emit(EventoChat.Mensaje(sancion(usuario, segundos)))
    }

    private fun filas(viewModel: ViewModelChat): List<String> =
        (viewModel.estado.value as EstadoChat.Conectado).mensajes.map { mensaje ->
            when (val aviso = mensaje.aviso) {
                is AvisoChat.Sancion -> {
                    val tipo = if (aviso.segundos == null) "ban" else "timeout"
                    "$tipo ${mensaje.usuario} +${aviso.otros}"
                }
                else -> mensaje.id
            }
        }

    @Test
    fun bansYTimeoutsSeguidosSeJuntanSinMezclarse() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 64)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })
        viewModel.conectar("canal")
        runCurrent()
        flujo.emit(EventoChat.Conectado)

        flujo.sancionar("a")
        flujo.sancionar("b")
        flujo.sancionar("c", segundos = 60L)
        flujo.sancionar("d", segundos = 600L)
        flujo.sancionar("e", segundos = 600L)
        flujo.sancionar("f")
        advanceUntilIdle()

        assertEquals(listOf("ban b +1", "timeout e +2", "ban f +0"), filas(viewModel))
    }

    @Test
    fun unMensajeEnMedioEmpiezaOtraFilaDeSanciones() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 64)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })
        viewModel.conectar("canal")
        runCurrent()
        flujo.emit(EventoChat.Conectado)

        flujo.sancionar("a")
        flujo.sancionar("b")
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m1", usuario = "ana")))
        flujo.sancionar("c")
        flujo.sancionar("d")
        advanceUntilIdle()

        assertEquals(listOf("ban b +1", "m1", "ban d +1"), filas(viewModel))
    }

    @Test
    fun repetirLaSancionNoCuentaDosVecesNiBorraLaFilaDelGrupo() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 64)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })
        viewModel.conectar("canal")
        runCurrent()
        flujo.emit(EventoChat.Conectado)

        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m1", usuario = "b")))
        flujo.sancionar("a", segundos = 60L)
        flujo.sancionar("b", segundos = 60L)
        flujo.sancionar("b", segundos = 600L)
        advanceUntilIdle()

        assertEquals("Los mensajes de b se borran como siempre", listOf("timeout b +1"), filas(viewModel))
    }

    @Test
    fun descartaRepetidosDentroDeLaMismaTandaYEntreTandas() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 32)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })

        viewModel.conectar("canal")
        runCurrent()
        flujo.emit(EventoChat.Conectado)
        runCurrent()

        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m1", texto = "original")))
        runCurrent()

        advanceTimeBy(10L)
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m1", texto = "duplicado previo")))
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m2", texto = "segundo")))
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m2", texto = "segundo duplicado")))
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m3", texto = "tercero")))
        advanceTimeBy(ViewModelChat.INTERVALO_TANDA_MS)
        runCurrent()

        val trasPrimeraTanda = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(listOf("m1", "m2", "m3"), trasPrimeraTanda.mensajes.map { it.id })
        assertEquals("original", (trasPrimeraTanda.mensajes[0].segmentos.first() as Segmento.Texto).texto)
        assertEquals("segundo", (trasPrimeraTanda.mensajes[1].segmentos.first() as Segmento.Texto).texto)

        advanceTimeBy(ViewModelChat.INTERVALO_TANDA_MS)
        runCurrent()
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m2", texto = "duplicado entre tandas")))
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m3", texto = "duplicado entre tandas")))
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m4", texto = "cuarto")))
        advanceUntilIdle()

        val trasSegundaTanda = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(listOf("m1", "m2", "m3", "m4"), trasSegundaTanda.mensajes.map { it.id })
    }

    @Test
    fun alSuperar150MensajesQuedanLosUltimosYUnIdDescartadoPuedeVolverAEntrar() = runTest(dispatcherPrueba) {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 256)
        val viewModel = ViewModelChat(fuenteEventos = { flujo })

        viewModel.conectar("canal")
        runCurrent()
        flujo.emit(EventoChat.Conectado)
        runCurrent()

        for (i in 1..160) {
            flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m$i", texto = "msg $i")))
        }
        advanceUntilIdle()

        val trasOverflow = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(ViewModelChat.MAX_MENSAJES_VISIBLES, trasOverflow.mensajes.size)
        assertEquals("m11", trasOverflow.mensajes.first().id)
        assertEquals("m160", trasOverflow.mensajes.last().id)

        // m1 salió de la ventana de 150 visibles, así que puede volver a entrar
        flujo.emit(EventoChat.Mensaje(mensajePrueba(id = "m1", texto = "reingreso")))
        advanceUntilIdle()

        val trasReingreso = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(ViewModelChat.MAX_MENSAJES_VISIBLES, trasReingreso.mensajes.size)
        assertEquals("m12", trasReingreso.mensajes.first().id)
        assertEquals("m1", trasReingreso.mensajes.last().id)
        assertEquals("reingreso", (trasReingreso.mensajes.last().segmentos.first() as Segmento.Texto).texto)
    }

    @Test
    fun cambioDeCanalConPendientesDescartaLosDelCanalAnterior() = runTest(dispatcherPrueba) {
        val flujos = mutableMapOf<String, MutableSharedFlow<EventoChat>>()
        val viewModel = ViewModelChat(
            fuenteEventos = { canal ->
                flujos.getOrPut(canal) { MutableSharedFlow(extraBufferCapacity = 32) }
            },
        )

        viewModel.conectar("canala")
        runCurrent()
        flujos.getValue("canala").emit(EventoChat.Conectado)
        flujos.getValue("canala").emit(EventoChat.Mensaje(mensajePrueba(id = "a1", texto = "canal A")))
        runCurrent()
        assertEquals(listOf("a1"), (viewModel.estado.value as EstadoChat.Conectado).mensajes.map { it.id })

        // Dejamos mensajes pendientes en la tanda del canal A
        advanceTimeBy(20L)
        flujos.getValue("canala").emit(EventoChat.Mensaje(mensajePrueba(id = "a2", texto = "pendiente A")))
        flujos.getValue("canala").emit(EventoChat.Mensaje(mensajePrueba(id = "a3", texto = "pendiente A2")))
        runCurrent()

        // Cambiamos de canal antes de que venza la ventana de 150 ms
        viewModel.conectar("canalb")
        runCurrent()
        assertEquals(EstadoChat.Conectando, viewModel.estado.value)

        // Aunque venza el tiempo de la tanda anterior, no aparece nada del canal A
        advanceTimeBy(ViewModelChat.INTERVALO_TANDA_MS * 2)
        runCurrent()
        assertEquals(EstadoChat.Conectando, viewModel.estado.value)

        flujos.getValue("canalb").emit(EventoChat.Conectado)
        flujos.getValue("canalb").emit(EventoChat.Mensaje(mensajePrueba(id = "b1", texto = "canal B")))
        advanceUntilIdle()

        val estadoFinal = viewModel.estado.value as EstadoChat.Conectado
        assertEquals(listOf("b1"), estadoFinal.mensajes.map { it.id })
    }

    private class SharedPreferencesEnMemoria(
        private val datos: MutableMap<String, Any?>,
    ) : SharedPreferences {
        override fun getAll(): MutableMap<String, *> = datos
        override fun getString(key: String?, defValue: String?): String? =
            (datos[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (datos[key] as? MutableSet<String>) ?: defValues

        override fun getInt(key: String?, defValue: Int): Int = (datos[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (datos[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (datos[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (datos[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = datos.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val cambios = linkedMapOf<String, Any?>()
            private var limpiar = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) cambios[key] = value
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor =
                apply { if (key != null) cambios[key] = values }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor =
                apply { if (key != null) cambios[key] = value }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor =
                apply { if (key != null) cambios[key] = value }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor =
                apply { if (key != null) cambios[key] = value }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor =
                apply { if (key != null) cambios[key] = value }

            override fun remove(key: String?): SharedPreferences.Editor =
                apply { if (key != null) cambios[key] = null }

            override fun clear(): SharedPreferences.Editor = apply { limpiar = true }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (limpiar) datos.clear()
                cambios.forEach { (clave, valor) ->
                    if (valor == null) datos.remove(clave) else datos[clave] = valor
                }
            }
        }
    }
}
