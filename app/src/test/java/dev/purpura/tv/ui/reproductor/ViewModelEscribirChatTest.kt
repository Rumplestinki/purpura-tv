package dev.purpura.tv.ui.reproductor

import dev.purpura.tv.datos.auth.EstadoAmpliacion
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.chat.ResultadoEnvio
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelEscribirChatTest {

    private val sesion = MutableStateFlow<EstadoSesion>(conectado(puedeEscribir = true))
    private val ampliacion = MutableStateFlow<EstadoAmpliacion>(EstadoAmpliacion.Inactiva)
    private val llamadas = mutableListOf<Pair<String, String>>()
    private var respuesta: suspend () -> ResultadoEnvio = { ResultadoEnvio.Enviado }
    private var ampliaciones = 0
    private var cancelaciones = 0

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun conectado(puedeEscribir: Boolean) =
        EstadoSesion.Conectado(login = "yo", userId = "1", puedeEscribir = puedeEscribir)

    private fun crear(canal: String = "canal"): ViewModelEscribirChat =
        ViewModelEscribirChat(
            enviar = { c, t ->
                llamadas += c to t
                respuesta()
            },
            estadoSesion = sesion,
            estadoAmpliacion = ampliacion,
            ampliarPermisos = { ampliaciones++ },
            cancelarAmpliacionEnCurso = { cancelaciones++ },
        ).also {
            it.alCambiarCanal(canal)
            cancelaciones = 0
        }

    @Test
    fun envioCorrectoCierraElPanelYBorraElTexto() {
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")

        vm.enviar()

        assertEquals(listOf("canal" to "hola"), llamadas)
        assertFalse(vm.estado.value.abierto)
        assertEquals("", vm.estado.value.texto)
        assertFalse(vm.estado.value.enviando)
        assertNull(vm.estado.value.aviso)
    }

    @Test
    fun unRechazoDejaElPanelAbiertoConElTextoYElMotivo() {
        respuesta = { ResultadoEnvio.Rechazado("duplicado") }
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")

        vm.enviar()

        assertTrue(vm.estado.value.abierto)
        assertEquals("hola", vm.estado.value.texto)
        assertEquals(AvisoEscribirChat.Motivo("duplicado"), vm.estado.value.aviso)
        assertFalse(vm.estado.value.enviando)
    }

    @Test
    fun errorYDemasiadosMensajesTambienConservanElTexto() {
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")

        respuesta = { ResultadoEnvio.Error("red") }
        vm.enviar()
        assertEquals(AvisoEscribirChat.Motivo("red"), vm.estado.value.aviso)
        assertEquals("hola", vm.estado.value.texto)

        respuesta = { ResultadoEnvio.DemasiadosMensajes }
        vm.enviar()
        assertEquals(AvisoEscribirChat.DemasiadosMensajes, vm.estado.value.aviso)
        assertTrue(vm.estado.value.abierto)
        assertEquals("hola", vm.estado.value.texto)
    }

    @Test
    fun sinSesionMuestraElAviso() {
        respuesta = { ResultadoEnvio.SinSesion }
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")

        vm.enviar()

        assertEquals(AvisoEscribirChat.SinSesion, vm.estado.value.aviso)
        assertEquals("hola", vm.estado.value.texto)
    }

    @Test
    fun dosPulsacionesSeguidasSoloEnvianUnMensaje() {
        val liberar = CompletableDeferred<ResultadoEnvio>()
        respuesta = { liberar.await() }
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")

        vm.enviar()
        vm.enviar()

        assertEquals(1, llamadas.size)
        assertTrue(vm.estado.value.enviando)

        liberar.complete(ResultadoEnvio.Enviado)
        assertFalse(vm.estado.value.enviando)
        assertEquals(1, llamadas.size)
    }

    @Test
    fun mientrasSeEnviaElTextoNoCambia() {
        val liberar = CompletableDeferred<ResultadoEnvio>()
        respuesta = { liberar.await() }
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")
        vm.enviar()

        vm.cambiarTexto("otro")

        assertEquals("hola", vm.estado.value.texto)
        liberar.complete(ResultadoEnvio.Enviado)
    }

    @Test
    fun sinPermisoAlAbrirPidePermisoYAlConcederseConservaLoEscrito() {
        sesion.value = conectado(puedeEscribir = false)
        val vm = crear()

        vm.abrir()
        vm.cambiarTexto("borrador")

        assertTrue(vm.estado.value.requierePermiso)
        assertEquals(1, ampliaciones)

        ampliacion.value = EstadoAmpliacion.Concedida
        sesion.value = conectado(puedeEscribir = true)

        assertFalse(vm.estado.value.requierePermiso)
        assertTrue(vm.estado.value.abierto)
        assertEquals("borrador", vm.estado.value.texto)
    }

    @Test
    fun siTwitchDiceSinPermisoSeAbreLaAmpliacionYAlConcederseVuelveElCampo() {
        respuesta = { ResultadoEnvio.SinPermiso }
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")

        vm.enviar()

        assertTrue(vm.estado.value.requierePermiso)
        assertEquals(1, ampliaciones)
        assertEquals("hola", vm.estado.value.texto)

        ampliacion.value = EstadoAmpliacion.Concedida

        assertFalse(vm.estado.value.requierePermiso)
        assertEquals("hola", vm.estado.value.texto)
    }

    @Test
    fun cerrarElPanelCancelaLaAmpliacionYConservaElBorrador() {
        sesion.value = conectado(puedeEscribir = false)
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("borrador")

        vm.cerrar()

        assertEquals(1, cancelaciones)
        assertFalse(vm.estado.value.abierto)
        vm.abrir()
        assertEquals("borrador", vm.estado.value.texto)
    }

    @Test
    fun cambiarDeCanalDescartaElBorradorYCierraElPanel() {
        val vm = crear("uno")
        vm.abrir()
        vm.cambiarTexto("borrador")

        vm.alCambiarCanal("dos")

        assertFalse(vm.estado.value.abierto)
        assertEquals("", vm.estado.value.texto)
        assertEquals(1, cancelaciones)
    }

    @Test
    fun repetirElMismoCanalNoDescartaNada() {
        val vm = crear("uno")
        vm.abrir()
        vm.cambiarTexto("borrador")

        vm.alCambiarCanal("uno")

        assertTrue(vm.estado.value.abierto)
        assertEquals("borrador", vm.estado.value.texto)
    }

    @Test
    fun laRespuestaDeUnEnvioDeOtroCanalSeIgnora() {
        val liberar = CompletableDeferred<ResultadoEnvio>()
        respuesta = { liberar.await() }
        val vm = crear("uno")
        vm.abrir()
        vm.cambiarTexto("hola")
        vm.enviar()

        vm.alCambiarCanal("dos")
        vm.abrir()
        vm.cambiarTexto("nuevo")
        liberar.complete(ResultadoEnvio.Rechazado("motivo"))

        assertTrue(vm.estado.value.abierto)
        assertEquals("nuevo", vm.estado.value.texto)
        assertNull(vm.estado.value.aviso)
    }

    @Test
    fun unRechazoQueLlegaConElPanelCerradoSeVeAlAbrirloUnaSolaVez() {
        val liberar = CompletableDeferred<ResultadoEnvio>()
        respuesta = { liberar.await() }
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")
        vm.enviar()
        vm.cerrar()
        liberar.complete(ResultadoEnvio.Rechazado("modo lento"))

        vm.abrir()

        assertEquals(AvisoEscribirChat.Motivo("modo lento"), vm.estado.value.aviso)
        assertEquals("hola", vm.estado.value.texto)

        vm.cerrar()
        vm.abrir()
        assertNull(vm.estado.value.aviso)
    }

    @Test
    fun unAvisoYaVistoNoVuelveAlReabrirElPanel() {
        respuesta = { ResultadoEnvio.Rechazado("duplicado") }
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")
        vm.enviar()

        vm.cerrar()
        vm.abrir()

        assertNull(vm.estado.value.aviso)
    }

    @Test
    fun enviarEnOtroCanalConElEnvioAnteriorEnMarchaAvisaHastaQueTermina() {
        val liberar = CompletableDeferred<ResultadoEnvio>()
        respuesta = { liberar.await() }
        val vm = crear("uno")
        vm.abrir()
        vm.cambiarTexto("hola")
        vm.enviar()
        vm.alCambiarCanal("dos")
        vm.abrir()
        vm.cambiarTexto("nuevo")

        vm.enviar()

        assertEquals(AvisoEscribirChat.EnvioAnteriorEnCurso, vm.estado.value.aviso)
        assertFalse(vm.estado.value.enviando)
        assertEquals("nuevo", vm.estado.value.texto)
        assertEquals(1, llamadas.size)

        liberar.complete(ResultadoEnvio.Enviado)
        assertNull(vm.estado.value.aviso)

        respuesta = { ResultadoEnvio.Enviado }
        vm.enviar()
        assertEquals("dos" to "nuevo", llamadas.last())
        assertFalse(vm.estado.value.abierto)
    }

    @Test
    fun pulsarEnviarDosVecesEnElMismoCanalNoEnsenaElAvisoDeEnvioAnterior() {
        val liberar = CompletableDeferred<ResultadoEnvio>()
        respuesta = { liberar.await() }
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")

        vm.enviar()
        vm.enviar()

        assertNull(vm.estado.value.aviso)
        liberar.complete(ResultadoEnvio.Enviado)
    }

    @Test
    fun siElEnviadorEstaOcupadoLoDiceYConservaElTexto() {
        respuesta = { ResultadoEnvio.EnCurso }
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")

        vm.enviar()

        assertEquals(AvisoEscribirChat.EnvioAnteriorEnCurso, vm.estado.value.aviso)
        assertFalse(vm.estado.value.enviando)
        assertEquals("hola", vm.estado.value.texto)
    }

    @Test
    fun unaExcepcionInesperadaDejaUnAvisoPropioYElTexto() {
        respuesta = { throw IllegalStateException("fallo") }
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")

        vm.enviar()

        assertEquals(AvisoEscribirChat.ErrorInesperado, vm.estado.value.aviso)
        assertEquals("hola", vm.estado.value.texto)
        assertFalse(vm.estado.value.enviando)
    }

    @Test
    fun unErrorConMensajeEnBlancoTambienUsaElAvisoPropio() {
        respuesta = { ResultadoEnvio.Error("") }
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("hola")

        vm.enviar()

        assertEquals(AvisoEscribirChat.ErrorInesperado, vm.estado.value.aviso)
    }

    @Test
    fun unTextoVacioOSoloEspaciosNoSeEnvia() {
        val vm = crear()
        vm.abrir()

        vm.enviar()
        vm.cambiarTexto("   ")
        vm.enviar()

        assertTrue(llamadas.isEmpty())
        assertTrue(vm.estado.value.abierto)
    }

    @Test
    fun elTextoSeAcotaA500CaracteresYEnvia500() {
        val vm = crear()
        vm.abrir()

        vm.cambiarTexto("a".repeat(501))
        assertEquals(500, vm.estado.value.texto.length)
        vm.enviar()

        assertEquals("a".repeat(500), llamadas.single().second)
    }

    @Test
    fun losEmojisCuentanComoUnCaracterAlAcotar() {
        val vm = crear()
        vm.abrir()

        vm.cambiarTexto("😀".repeat(501))

        assertEquals(500, vm.estado.value.texto.codePointCount(0, vm.estado.value.texto.length))
    }

    @Test
    fun abrirSinSesionNoAbreElPanel() {
        sesion.value = EstadoSesion.SinSesion()
        val vm = crear()

        vm.abrir()

        assertFalse(vm.estado.value.abierto)
        assertEquals(0, ampliaciones)
    }

    @Test
    fun elEstadoNoEnsenaElTextoEscrito() {
        val vm = crear()
        vm.abrir()
        vm.cambiarTexto("secreto-del-mensaje")

        assertFalse(vm.estado.value.toString().contains("secreto-del-mensaje"))
    }
}
