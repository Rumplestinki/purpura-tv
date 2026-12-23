package dev.purpura.tv.ui.reproductor

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import dev.purpura.tv.datos.chat.EventoChat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConexionChatTest {

    private val dispatcherPrueba = StandardTestDispatcher()
    private val conexiones = mutableListOf<String>()
    private val cortes = mutableListOf<String>()
    private val necesario = MutableStateFlow(true)
    private val owner = object : LifecycleOwner {
        override val lifecycle: LifecycleRegistry = LifecycleRegistry.createUnsafe(this)
    }

    @Before
    fun preparar() {
        Dispatchers.setMain(dispatcherPrueba)
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private val viewModel by lazy {
        ViewModelChat(
            fuenteEventos = { canal ->
                conexiones += canal
                MutableSharedFlow<EventoChat>().onCompletion { cortes += canal }
            },
        )
    }

    private fun TestScope.mantener(canal: String = "uno"): Job = launch {
        mantenerChatMientrasIniciado(
            lifecycle = owner.lifecycle,
            viewModelChat = viewModel,
            canal = canal,
            debeConectar = true,
            chatNecesario = necesario,
        )
    }

    private fun TestScope.pasar(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test
    fun soloSobraElChatOcultoSinPanelNiEnvio() {
        assertTrue(esChatNecesario(ModoChat.LADO_A_LADO, panelEscribirAbierto = false, enviandoMensaje = false))
        assertTrue(esChatNecesario(ModoChat.SUPERPUESTO, panelEscribirAbierto = false, enviandoMensaje = false))
        assertTrue(esChatNecesario(ModoChat.OCULTO, panelEscribirAbierto = true, enviandoMensaje = false))
        assertTrue(esChatNecesario(ModoChat.OCULTO, panelEscribirAbierto = false, enviandoMensaje = true))
        assertFalse(esChatNecesario(ModoChat.OCULTO, panelEscribirAbierto = false, enviandoMensaje = false))
    }

    @Test
    fun ocultoSeDesconectaTrasElRetrasoYAlMostrarloReconecta() = runTest(dispatcherPrueba) {
        val trabajo = mantener()
        runCurrent()
        assertEquals(listOf("uno"), conexiones)

        necesario.value = false
        pasar(RETRASO_DESCONEXION_CHAT_MS - 1)
        assertTrue(cortes.isEmpty())
        pasar(1)
        assertEquals(listOf("uno"), cortes)

        necesario.value = true
        runCurrent()
        assertEquals(listOf("uno", "uno"), conexiones)
        trabajo.cancel()
    }

    @Test
    fun pasarPorOcultoAlRecorrerLosModosNoCortaLaConexion() = runTest(dispatcherPrueba) {
        val trabajo = mantener()
        runCurrent()

        repeat(3) {
            necesario.value = false
            pasar(RETRASO_DESCONEXION_CHAT_MS - 1)
            necesario.value = true
            runCurrent()
        }
        pasar(RETRASO_DESCONEXION_CHAT_MS * 2)

        assertEquals(listOf("uno"), conexiones)
        assertTrue(cortes.isEmpty())
        trabajo.cancel()
    }

    @Test
    fun abrirUnCanalConElChatOcultoNoConecta() = runTest(dispatcherPrueba) {
        necesario.value = false
        val trabajo = mantener()
        pasar(RETRASO_DESCONEXION_CHAT_MS * 2)

        assertTrue(conexiones.isEmpty())
        trabajo.cancel()
    }

    @Test
    fun cambiarDeCanalConElChatOcultoCortaElAnteriorYAlMostrarloConectaElNuevo() = runTest(dispatcherPrueba) {
        val primero = mantener("uno")
        runCurrent()
        necesario.value = false
        pasar(1_000L)

        primero.cancel()
        val segundo = mantener("dos")
        runCurrent()
        assertEquals(listOf("uno"), cortes)
        assertEquals(listOf("uno"), conexiones)

        necesario.value = true
        runCurrent()
        assertEquals(listOf("uno", "dos"), conexiones)
        pasar(RETRASO_DESCONEXION_CHAT_MS * 2)
        assertEquals(listOf("uno"), cortes)
        segundo.cancel()
    }

    @Test
    fun alDetenerLaPantallaSeDesconectaEnElActo() = runTest(dispatcherPrueba) {
        val trabajo = mantener()
        runCurrent()

        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        runCurrent()

        assertEquals(listOf("uno"), cortes)
        trabajo.cancel()
    }
}
