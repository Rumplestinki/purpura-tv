package dev.purpura.tv.ui.reproductor

import dev.purpura.tv.datos.chat.EventoChat
import dev.purpura.tv.datos.chat.MensajeChat
import dev.purpura.tv.datos.chat.Segmento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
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
class ViewModelChatHistorialTest {

    private val dispatcherPrueba = StandardTestDispatcher()

    @Before
    fun preparar() {
        Dispatchers.setMain(dispatcherPrueba)
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun msg(id: String, usuario: String = "usuario", historico: Boolean = false) = MensajeChat(
        id = id,
        usuario = usuario,
        colorUsuario = null,
        insignias = emptyList(),
        segmentos = listOf(Segmento.Texto("texto $id")),
        esAccion = false,
        esHistorico = historico,
    )

    private fun hist(id: String, usuario: String = "usuario") = msg(id, usuario, historico = true)

    private fun mensajesDe(estado: EstadoChat): List<MensajeChat> = when (estado) {
        is EstadoChat.Conectado -> estado.mensajes
        is EstadoChat.Reconectando -> estado.mensajes
        EstadoChat.Conectando -> emptyList()
    }

    private class Entorno(val flujo: MutableSharedFlow<EventoChat>, val vm: ViewModelChat)

    private fun kotlinx.coroutines.test.TestScope.entorno(max: Int = ViewModelChat.MAX_MENSAJES_VISIBLES): Entorno {
        val flujo = MutableSharedFlow<EventoChat>(extraBufferCapacity = 512)
        val vm = ViewModelChat(fuenteEventos = { flujo }, maxMensajes = max)
        vm.conectar("canal")
        advanceUntilIdle()
        return Entorno(flujo, vm)
    }

    @Test
    fun ponePorDelanteElHistorialYDeduplicaGanandoElDirecto() = runTest(dispatcherPrueba) {
        val e = entorno()
        e.flujo.emit(EventoChat.Conectado)
        e.flujo.emit(EventoChat.Mensaje(msg("b")))
        e.flujo.emit(EventoChat.Mensaje(msg("c")))
        e.flujo.emit(EventoChat.Historial(listOf(hist("a"), hist("b"), hist("b"))))
        advanceUntilIdle()

        val mensajes = mensajesDe(e.vm.estado.value)
        assertEquals(listOf("a", "b", "c"), mensajes.map { it.id })
        assertTrue(mensajes[0].esHistorico)
        assertTrue("Gana el mensaje en directo", !mensajes[1].esHistorico)
    }

    @Test
    fun respetaElMaximoQuitandoLosMasAntiguosSinEcharAlDirecto() = runTest(dispatcherPrueba) {
        val e = entorno(max = 5)
        e.flujo.emit(EventoChat.Conectado)
        e.flujo.emit(EventoChat.Mensaje(msg("v1")))
        e.flujo.emit(EventoChat.Mensaje(msg("v2")))
        e.flujo.emit(EventoChat.Mensaje(msg("v3")))
        e.flujo.emit(EventoChat.Historial((1..10).map { hist("h$it") }))
        advanceUntilIdle()

        assertEquals(listOf("h9", "h10", "v1", "v2", "v3"), mensajesDe(e.vm.estado.value).map { it.id })
    }

    @Test
    fun conChatLlenoDeDirectoElHistorialNoAnadeNada() = runTest(dispatcherPrueba) {
        val e = entorno(max = 3)
        e.flujo.emit(EventoChat.Conectado)
        for (i in 1..3) e.flujo.emit(EventoChat.Mensaje(msg("v$i")))
        e.flujo.emit(EventoChat.Historial(listOf(hist("h1"), hist("h2"))))
        advanceUntilIdle()

        assertEquals(listOf("v1", "v2", "v3"), mensajesDe(e.vm.estado.value).map { it.id })
    }

    @Test
    fun noReapareceUnMensajeBorradoAntesDelHistorial() = runTest(dispatcherPrueba) {
        val e = entorno()
        e.flujo.emit(EventoChat.Conectado)
        e.flujo.emit(EventoChat.Borrado(idMensaje = "a", usuario = null))
        e.flujo.emit(EventoChat.Historial(listOf(hist("a"), hist("z"))))
        advanceUntilIdle()

        assertEquals(listOf("z"), mensajesDe(e.vm.estado.value).map { it.id })
    }

    @Test
    fun noReapareceUnUsuarioBorradoPorLoginAunqueSuNombreVisibleSeaOtro() = runTest(dispatcherPrueba) {
        val e = entorno()
        e.flujo.emit(EventoChat.Conectado)
        e.flujo.emit(EventoChat.Borrado(idMensaje = null, usuario = "hanako"))
        e.flujo.emit(
            EventoChat.Historial(
                listOf(hist("a", "花子").copy(login = "hanako"), hist("b", "hanako").copy(login = "otra")),
            ),
        )
        advanceUntilIdle()

        assertEquals(listOf("b"), mensajesDe(e.vm.estado.value).map { it.id })
    }

    @Test
    fun noReapareceUnUsuarioBorradoAntesDelHistorial() = runTest(dispatcherPrueba) {
        val e = entorno()
        e.flujo.emit(EventoChat.Conectado)
        e.flujo.emit(EventoChat.Borrado(idMensaje = null, usuario = "SpamBot"))
        e.flujo.emit(EventoChat.Historial(listOf(hist("a", "spambot"), hist("b", "ana"))))
        advanceUntilIdle()

        assertEquals(listOf("b"), mensajesDe(e.vm.estado.value).map { it.id })
    }

    @Test
    fun siSeVacioElChatElHistorialSeIgnora() = runTest(dispatcherPrueba) {
        val e = entorno()
        e.flujo.emit(EventoChat.Conectado)
        e.flujo.emit(EventoChat.Borrado(idMensaje = null, usuario = null))
        e.flujo.emit(EventoChat.Mensaje(msg("v1")))
        e.flujo.emit(EventoChat.Historial(listOf(hist("a"), hist("b"))))
        advanceUntilIdle()

        assertEquals(listOf("v1"), mensajesDe(e.vm.estado.value).map { it.id })
    }

    @Test
    fun noCambiaElEstadoDeConexion() = runTest(dispatcherPrueba) {
        val e = entorno()
        e.flujo.emit(EventoChat.Conectado)
        e.flujo.emit(EventoChat.Mensaje(msg("v1")))
        e.flujo.emit(EventoChat.Desconectado(reintentoEnMs = 4_000L))
        e.flujo.emit(EventoChat.Historial(listOf(hist("a"))))
        advanceUntilIdle()

        val estado = e.vm.estado.value as EstadoChat.Reconectando
        assertEquals(4_000L, estado.enMs)
        assertEquals(listOf("a", "v1"), estado.mensajes.map { it.id })
    }

    @Test
    fun conectandoSinMensajesMantieneElEstadoYMuestraElHistorialAlConectar() = runTest(dispatcherPrueba) {
        val e = entorno()
        e.flujo.emit(EventoChat.Historial(listOf(hist("a"))))
        advanceUntilIdle()
        assertEquals(EstadoChat.Conectando, e.vm.estado.value)

        e.flujo.emit(EventoChat.Conectado)
        advanceUntilIdle()
        assertEquals(listOf("a"), mensajesDe(e.vm.estado.value).map { it.id })
    }

    @Test
    fun ignoraElHistorialDeUnCanalQueYaNoEsElActual() = runTest(dispatcherPrueba) {
        val flujos = mutableMapOf<String, MutableSharedFlow<EventoChat>>()
        val vm = ViewModelChat(fuenteEventos = { c ->
            flujos.getOrPut(c) { MutableSharedFlow(extraBufferCapacity = 64) }
        })
        vm.conectar("uno")
        advanceUntilIdle()
        vm.conectar("dos")
        advanceUntilIdle()

        flujos.getValue("uno").emit(EventoChat.Historial(listOf(hist("viejo"))))
        flujos.getValue("dos").emit(EventoChat.Conectado)
        flujos.getValue("dos").emit(EventoChat.Historial(listOf(hist("nuevo"))))
        advanceUntilIdle()

        assertEquals(listOf("nuevo"), mensajesDe(vm.estado.value).map { it.id })
    }

    @Test
    fun historialVacioNoCambiaNadaYDejaDeEsperar() = runTest(dispatcherPrueba) {
        val e = entorno()
        e.flujo.emit(EventoChat.Conectado)
        e.flujo.emit(EventoChat.Mensaje(msg("v1")))
        e.flujo.emit(EventoChat.Historial(emptyList()))
        e.flujo.emit(EventoChat.Borrado(idMensaje = "zz", usuario = null))
        e.flujo.emit(EventoChat.Historial(listOf(hist("tarde"))))
        advanceUntilIdle()

        assertEquals(listOf("v1"), mensajesDe(e.vm.estado.value).map { it.id })
    }

    @Test
    fun historialConMensajesPendientesVaciaPendientesYPublicaTramosAlInstante() = runTest(dispatcherPrueba) {
        val e = entorno()
        e.flujo.emit(EventoChat.Conectado)
        e.flujo.emit(EventoChat.Mensaje(msg("v1")))
        runCurrent()

        // v2 queda pendiente dentro de la ventana de 150 ms
        advanceTimeBy(20L)
        e.flujo.emit(EventoChat.Mensaje(msg("v2")))
        runCurrent()
        assertEquals(listOf("v1"), mensajesDe(e.vm.estado.value).map { it.id })

        // Al llegar el historial se vacía v2, se deduplica y se publica enseguida con los tramos listos
        e.flujo.emit(EventoChat.Historial(listOf(hist("h1"), hist("v2"), hist("h2"))))
        runCurrent()

        val estado = e.vm.estado.value as EstadoChat.Conectado
        assertEquals(listOf("h1", "h2", "v1", "v2"), estado.mensajes.map { it.id })
        assertEquals(listOf("v2", "v1"), estado.tramos.directos.map { it.id })
        assertEquals(listOf("h2", "h1"), estado.tramos.anteriores.map { it.id })
        assertTrue(estado.tramos.hayDeAmbosTipos)
    }
}
