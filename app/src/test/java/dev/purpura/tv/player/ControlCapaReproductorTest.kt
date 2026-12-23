package dev.purpura.tv.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ControlCapaReproductorTest {

    private var reproduciendo = true
    private var controlaTiempo = false
    private var refrescos = 0
    private var cambios = 0

    /** Arranca las corrutinas en el acto, como el lifecycleScope de la actividad. */
    private fun TestScope.crearControl() = ControlCapaReproductor(
        alcance = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
        puedeMostrarse = { reproduciendo },
        controlaTiempo = { controlaTiempo },
        refrescarProgreso = { refrescos++ },
        alCambiar = { cambios++ },
        ahoraMs = { testScheduler.currentTime },
    )

    private fun TestScope.avanzar(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test
    fun `la capa se oculta sola a los 5 segundos`() = runTest {
        val control = crearControl()
        control.mostrar()
        avanzar(4_999L)
        assertTrue(control.capaVisible)
        avanzar(1L)
        assertFalse(control.capaVisible)
        assertEquals(2, cambios)
    }

    @Test
    fun `una tecla reinicia los 5 segundos`() = runTest {
        val control = crearControl()
        control.mostrar()
        avanzar(4_000L)
        control.registrarActividad()
        avanzar(4_999L)
        assertTrue(control.capaVisible)
        avanzar(1L)
        assertFalse(control.capaVisible)
    }

    @Test
    fun `volver a pedir la capa visible alarga el tiempo sin avisar otra vez`() = runTest {
        val control = crearControl()
        control.mostrar()
        avanzar(3_000L)
        control.mostrar()
        assertEquals(1, cambios)
        avanzar(4_999L)
        assertTrue(control.capaVisible)
        avanzar(1L)
        assertFalse(control.capaVisible)
    }

    @Test
    fun `sin video en marcha no se muestra ni se lee el progreso`() = runTest {
        reproduciendo = false
        val control = crearControl()
        control.mostrar()
        assertFalse(control.capaVisible)
        assertEquals(0, refrescos)
        assertEquals(0, cambios)
    }

    @Test
    fun `con una lista abierta la capa no se oculta sola`() = runTest {
        val control = crearControl()
        control.mostrar()
        control.abrirListaCalidad()
        avanzar(60_000L)
        assertTrue(control.capaVisible)
        assertTrue(control.listaCalidadAbierta)
    }

    @Test
    fun `atras cierra primero la lista y luego la capa y despues no consume`() = runTest {
        val control = crearControl()
        control.mostrar()
        control.abrirListaChat()
        assertTrue(control.hayListaAbierta)

        assertTrue(control.atras())
        assertFalse(control.hayListaAbierta)
        assertTrue(control.capaVisible)

        assertTrue(control.atras())
        assertFalse(control.capaVisible)

        val cambiosAntes = cambios
        assertFalse(control.atras())
        assertEquals(cambiosAntes, cambios)
    }

    @Test
    fun `al cerrar la lista con atras vuelven a contar 5 segundos`() = runTest {
        val control = crearControl()
        control.abrirListaCalidad()
        avanzar(20_000L)
        control.atras()
        avanzar(4_999L)
        assertTrue(control.capaVisible)
        avanzar(1L)
        assertFalse(control.capaVisible)
    }

    @Test
    fun `solo hay una lista abierta y elegir calidad la cierra sin quitar la capa`() = runTest {
        val control = crearControl()
        control.abrirListaCalidad()
        control.abrirListaChat()
        assertFalse(control.listaCalidadAbierta)
        assertTrue(control.listaChatAbierta)

        control.abrirListaCalidad()
        control.alElegirCalidad()
        assertFalse(control.hayListaAbierta)
        assertTrue(control.capaVisible)
    }

    @Test
    fun `la barra se refresca cada medio segundo mientras se ve la capa`() = runTest {
        controlaTiempo = true
        val control = crearControl()
        control.mostrar()
        // Uno al pedir la capa y otro al arrancar el seguimiento.
        assertEquals(2, refrescos)
        avanzar(500L)
        assertEquals(3, refrescos)
        control.ocultar()
        avanzar(5_000L)
        assertEquals(3, refrescos)
    }

    @Test
    fun `un directo no sigue el progreso`() = runTest {
        val control = crearControl()
        control.mostrar()
        avanzar(3_000L)
        assertEquals(1, refrescos)
    }

    @Test
    fun `silenciar aplica el volumen y alarga la capa sin mostrarla si estaba oculta`() = runTest {
        val volumenes = mutableListOf<Float>()
        val control = crearControl()
        control.alternarSilencio(volumenes::add)
        assertTrue(control.silenciado)
        assertFalse(control.capaVisible)

        control.mostrar()
        avanzar(4_000L)
        control.alternarSilencio(volumenes::add)
        assertEquals(listOf(0f, 1f), volumenes)
        avanzar(4_999L)
        assertTrue(control.capaVisible)
        avanzar(1L)
        assertFalse(control.capaVisible)
    }

    @Test
    fun `pausar muestra la capa y si ya se ve le da mas tiempo`() = runTest {
        val control = crearControl()
        control.mostrarORegistrarActividad()
        assertTrue(control.capaVisible)
        assertEquals(1, cambios)
        avanzar(4_000L)
        control.mostrarORegistrarActividad()
        assertEquals(1, cambios)
        avanzar(4_999L)
        assertTrue(control.capaVisible)
    }

    @Test
    fun `al detener la actividad se cierra todo sin avisar y nada sigue corriendo`() = runTest {
        controlaTiempo = true
        val control = crearControl()
        control.abrirListaCalidad()
        val cambiosAntes = cambios
        val refrescosAntes = refrescos

        control.cancelarTemporizadores()
        control.cerrarSinAvisar()
        avanzar(60_000L)

        assertFalse(control.capaVisible)
        assertFalse(control.hayListaAbierta)
        assertEquals(cambiosAntes, cambios)
        assertEquals(refrescosAntes, refrescos)
    }
}
