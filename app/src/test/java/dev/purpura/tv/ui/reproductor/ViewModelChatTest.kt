package dev.purpura.tv.ui.reproductor

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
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
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
}
