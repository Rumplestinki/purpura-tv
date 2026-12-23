package dev.purpura.tv.player

import androidx.media3.common.C
import androidx.media3.common.Player
import dev.purpura.tv.datos.progreso.AlmacenProgreso
import dev.purpura.tv.datos.progreso.PersistenciaProgreso
import dev.purpura.tv.player.stream.OrigenStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ControlProgresoVodTest {

    private class PersistenciaEnMemoria : PersistenciaProgreso {
        private var contenido: String? = null
        override fun leer(): String? = contenido
        override fun escribir(valor: String) {
            contenido = valor
        }
    }

    private val almacen = AlmacenProgreso(PersistenciaEnMemoria())
    private var vecesAlmacenPedido = 0
    private val falso = PlayerFalso().apply { duracionMs = DURACION_MS }
    private var player: Player? = falso.player
    private var origen: OrigenStream = OrigenStream.Vod(ID)
    private var reproduciendo = true
    private var duracionConocidaMs = 0L

    /** Arranca las corrutinas en el acto, como el lifecycleScope de la actividad. */
    private fun TestScope.crearControl() = ControlProgresoVod(
        alcance = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
        almacen = {
            vecesAlmacenPedido++
            almacen
        },
        origenActual = { origen },
        reproductor = { player },
        reproduciendo = { reproduciendo },
        titulo = { "Título" },
        duracionConocidaMs = { duracionConocidaMs },
        textoContinuar = { "Continuando desde $it" },
    )

    private fun ControlProgresoVod.abrir(canal: String = "", miniaturaUrl: String? = null) =
        alAbrir(PedidoReproductor(origen, titulo = "", canal = canal, miniaturaUrl = miniaturaUrl))

    private fun TestScope.avanzar(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    private fun guardarPrevio(posicionMs: Long) =
        almacen.guardar(ID, "Guardado", "canal guardado", "https://a/guardada.jpg", posicionMs, DURACION_MS)

    private fun posicionGuardada(): Long? = almacen.obtenerPorId(ID)?.posicionMs

    @Test
    fun `mientras se reproduce guarda cada 10 segundos`() = runTest {
        val control = crearControl()
        control.abrir()
        control.alEstarListo(0L)
        control.alCambiarReproduciendo(true)

        falso.posicionMs = 100_000L
        avanzar(9_999L)
        assertNull(posicionGuardada())
        avanzar(1L)
        assertEquals(100_000L, posicionGuardada())

        falso.posicionMs = 110_000L
        avanzar(10_000L)
        assertEquals(110_000L, posicionGuardada())
        assertEquals(110_000L, control.posicionReanudacionMs)
    }

    @Test
    fun `si el player esta cargando no guarda pero sigue contando`() = runTest {
        val control = crearControl()
        control.abrir()
        control.alEstarListo(0L)
        control.alCambiarReproduciendo(true)
        falso.posicionMs = 100_000L

        falso.estado = Player.STATE_BUFFERING
        avanzar(10_000L)
        assertNull(posicionGuardada())

        falso.estado = Player.STATE_READY
        avanzar(10_000L)
        assertEquals(100_000L, posicionGuardada())
    }

    @Test
    fun `al pausar guarda y deja de guardar cada poco`() = runTest {
        val control = crearControl()
        control.abrir()
        control.alEstarListo(0L)
        control.alCambiarReproduciendo(true)

        falso.posicionMs = 100_000L
        falso.reproducirAlEstarListo = false
        control.alCambiarReproduciendo(false)
        assertEquals(100_000L, posicionGuardada())

        falso.posicionMs = 200_000L
        falso.reproducirAlEstarListo = true
        avanzar(60_000L)
        assertEquals(100_000L, posicionGuardada())
    }

    @Test
    fun `una parada por falta de bufer no guarda`() = runTest {
        val control = crearControl()
        control.abrir()
        control.alEstarListo(0L)
        falso.posicionMs = 100_000L
        falso.estado = Player.STATE_BUFFERING
        control.alCambiarReproduciendo(false)
        assertNull(posicionGuardada())
    }

    @Test
    fun `al salir guarda solo si el video llego a empezar`() = runTest {
        val control = crearControl()
        control.abrir()
        falso.posicionMs = 100_000L
        control.guardarAlSalir()
        control.guardarSiIniciado()
        assertNull(posicionGuardada())

        control.alEstarListo(100_000L)
        control.guardarAlSalir()
        assertEquals(100_000L, posicionGuardada())
    }

    @Test
    fun `al terminar borra lo guardado y salir despues no lo recupera`() = runTest {
        guardarPrevio(100_000L)
        val control = crearControl()
        control.abrir()
        control.alEstarListo(100_000L)
        control.alCambiarReproduciendo(true)

        falso.estado = Player.STATE_ENDED
        control.alTerminar()
        assertNull(posicionGuardada())
        assertEquals(0L, control.posicionReanudacionMs)

        control.alCambiarReproduciendo(false)
        control.guardarAlSalir()
        avanzar(60_000L)
        assertNull(posicionGuardada())
    }

    @Test
    fun `sin duracion del player usa la ultima conocida y sin ninguna no guarda`() = runTest {
        val control = crearControl()
        control.abrir()
        control.alEstarListo(0L)
        falso.duracionMs = C.TIME_UNSET
        falso.posicionMs = 100_000L
        control.guardarAlSalir()
        assertNull(posicionGuardada())
        // Aunque no se guarde, sirve para retomar tras un corte.
        assertEquals(100_000L, control.posicionReanudacionMs)

        duracionConocidaMs = DURACION_MS
        control.guardarAlSalir()
        assertEquals(100_000L, posicionGuardada())
    }

    @Test
    fun `al retomar avisa una sola vez y el aviso dura 3 segundos y medio`() = runTest {
        guardarPrevio(3_723_000L)
        val control = crearControl()
        control.abrir()
        assertEquals(3_723_000L, control.posicionReanudacionMs)
        assertNull(control.avisoContinuando)

        control.alEstarListo(3_723_000L)
        assertEquals("Continuando desde 1:02:03", control.avisoContinuando)
        avanzar(3_499L)
        assertEquals("Continuando desde 1:02:03", control.avisoContinuando)
        avanzar(1L)
        assertNull(control.avisoContinuando)

        control.alEstarListo(3_730_000L)
        assertNull(control.avisoContinuando)
    }

    @Test
    fun `sin nada guardado empieza de cero y sin aviso`() = runTest {
        val control = crearControl()
        assertNull(control.abrir())
        control.alEstarListo(0L)
        assertEquals(0L, control.posicionReanudacionMs)
        assertNull(control.avisoContinuando)
    }

    @Test
    fun `lo que trae el intent manda sobre lo guardado`() = runTest {
        guardarPrevio(100_000L)
        val control = crearControl()
        assertEquals("Guardado", control.abrir()?.titulo)
        assertEquals("canal guardado", control.canal)

        control.abrir(canal = "canal nuevo", miniaturaUrl = "https://a/nueva.jpg")
        assertEquals("canal nuevo", control.canal)
        control.alEstarListo(100_000L)
        falso.posicionMs = 120_000L
        control.guardarAlSalir()
        assertEquals("https://a/nueva.jpg", almacen.obtenerPorId(ID)?.miniaturaUrl)
        assertEquals("canal nuevo", almacen.obtenerPorId(ID)?.canal)
    }

    @Test
    fun `detener quita el aviso y corta el guardado sin perder donde seguir`() = runTest {
        guardarPrevio(100_000L)
        val control = crearControl()
        control.abrir()
        control.alEstarListo(100_000L)
        control.alCambiarReproduciendo(true)

        control.detener()
        assertNull(control.avisoContinuando)
        assertFalse(control.reproduccionIniciada)
        assertEquals(100_000L, control.posicionReanudacionMs)

        falso.posicionMs = 200_000L
        avanzar(60_000L)
        assertEquals(100_000L, posicionGuardada())
    }

    @Test
    fun `un clip recuerda donde iba al salir o fallar pero no se guarda en el almacen`() = runTest {
        origen = OrigenStream.Clip("c")
        val control = crearControl()
        control.abrir(canal = "canal")
        control.alEstarListo(0L)
        control.alCambiarReproduciendo(true)

        falso.posicionMs = 12_000L
        control.guardarSiIniciado()
        assertEquals(12_000L, control.posicionReanudacionMs)

        falso.posicionMs = 20_000L
        control.guardarAlSalir()
        control.detener()
        assertEquals(20_000L, control.posicionReanudacionMs)
        assertNull(control.avisoContinuando)
        assertEquals(0, vecesAlmacenPedido)
        assertTrue(almacen.progresos.value.isEmpty())
    }

    @Test
    fun `un clip sigue el salto y al terminar o abrir otro empieza de cero`() = runTest {
        origen = OrigenStream.Clip("c")
        val control = crearControl()
        control.abrir()
        control.alEstarListo(0L)
        control.alSaltar(15_000L)
        assertEquals(15_000L, control.posicionReanudacionMs)
        falso.estado = Player.STATE_ENDED
        control.alTerminar()
        assertEquals(0L, control.posicionReanudacionMs)

        control.alSaltar(15_000L)
        origen = OrigenStream.Clip("otro")
        control.abrir()
        assertEquals(0L, control.posicionReanudacionMs)
        assertEquals(0, vecesAlmacenPedido)
    }

    @Test
    fun `un directo no guarda ni recuerda la posicion`() = runTest {
        origen = OrigenStream.Directo("canal")
        val control = crearControl()
        assertNull(control.abrir(canal = "canal"))
        assertEquals("", control.canal)
        falso.posicionMs = 50_000L
        control.alEstarListo(50_000L)
        control.alSaltar(60_000L)
        control.alCambiarReproduciendo(true)
        avanzar(20_000L)
        control.guardarSiIniciado()
        control.guardarAlSalir()
        control.alTerminar()
        assertFalse(control.reproduccionIniciada)
        assertEquals(0L, control.posicionReanudacionMs)
        assertEquals(0, vecesAlmacenPedido)
        assertTrue(almacen.progresos.value.isEmpty())
    }

    private companion object {
        const val ID = "123"
        const val DURACION_MS = 7_200_000L
    }
}
