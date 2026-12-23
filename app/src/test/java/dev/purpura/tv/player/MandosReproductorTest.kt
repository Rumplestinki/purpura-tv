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
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MandosReproductorTest {

    private class PersistenciaVacia : PersistenciaProgreso {
        override fun leer(): String? = null
        override fun escribir(valor: String) = Unit
    }

    private val almacen = AlmacenProgreso(PersistenciaVacia())
    private val falso = PlayerFalso().apply {
        duracionMs = DURACION_MS
        posicionMs = 100_000L
    }
    private var player: Player? = falso.player
    private var origen: OrigenStream = OrigenStream.Vod(ID)
    private lateinit var capa: ControlCapaReproductor
    private lateinit var progresoVod: ControlProgresoVod

    private fun TestScope.crearMandos(): MandosReproductor {
        val alcance = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))
        lateinit var mandos: MandosReproductor
        capa = ControlCapaReproductor(
            alcance = alcance,
            puedeMostrarse = { true },
            controlaTiempo = { origen.permiteControlTiempo },
            refrescarProgreso = { mandos.refrescarProgreso() },
            alCambiar = {},
            ahoraMs = { testScheduler.currentTime },
        )
        progresoVod = ControlProgresoVod(
            alcance = alcance,
            almacen = { almacen },
            origenActual = { origen },
            reproductor = { player },
            reproduciendo = { mandos.reproduciendoAhora },
            titulo = { "Título" },
            duracionConocidaMs = { mandos.duracionMs },
            textoContinuar = { it },
        )
        mandos = MandosReproductor({ origen }, { player }, capa, progresoVod)
        return mandos
    }

    private fun posicionGuardada(): Long? = almacen.obtenerPorId(ID)?.posicionMs

    @Test
    fun `pausar un VOD lo guarda y muestra la capa con la posicion al dia`() = runTest {
        val mandos = crearMandos()
        progresoVod.alEstarListo(0L)
        mandos.alternarPausa()

        assertEquals(listOf("playWhenReady=false"), falso.ordenes)
        assertFalse(mandos.quiereReproducir)
        assertFalse(mandos.reproduciendoAhora)
        assertEquals(100_000L, posicionGuardada())
        assertTrue(capa.capaVisible)
        assertEquals(100_000L, mandos.posicionMs)
        assertEquals(DURACION_MS, mandos.duracionMs)
    }

    @Test
    fun `pausar antes de que el VOD empiece no guarda`() = runTest {
        crearMandos().alternarPausa()
        assertNull(posicionGuardada())
    }

    @Test
    fun `reproducir un VOD terminado vuelve al principio`() = runTest {
        val mandos = crearMandos()
        falso.estado = Player.STATE_ENDED
        progresoVod.alSaltar(90_000L)
        mandos.alternarPausa()

        assertEquals(listOf("seekTo=0", "playWhenReady=true"), falso.ordenes)
        assertEquals(0L, mandos.posicionMs)
        assertEquals(0L, progresoVod.posicionReanudacionMs)
        assertTrue(mandos.reproduciendoAhora)
    }

    @Test
    fun `la tecla de pausa no alterna ni rebobina un VOD terminado`() = runTest {
        val mandos = crearMandos()
        mandos.establecerPausa(reproducir = false)
        mandos.establecerPausa(reproducir = false)
        falso.estado = Player.STATE_ENDED
        mandos.establecerPausa(reproducir = false)
        assertEquals(List(3) { "playWhenReady=false" }, falso.ordenes)

        mandos.establecerPausa(reproducir = true)
        assertEquals(listOf("seekTo=0", "playWhenReady=true"), falso.ordenes.takeLast(2))
    }

    @Test
    fun `un directo pausa y reanuda sin saltar`() = runTest {
        origen = OrigenStream.Directo("canal")
        val mandos = crearMandos()
        mandos.alternarPausa()
        assertFalse(mandos.quiereReproducir)
        assertTrue(capa.capaVisible)
        mandos.alternarPausa()
        assertTrue(mandos.quiereReproducir)
        assertEquals(listOf("pause", "play"), falso.ordenes)
        // El directo no tiene barra: ni posición ni duración.
        assertEquals(0L, mandos.posicionMs)
        assertEquals(0L, mandos.duracionMs)
    }

    @Test
    fun `un directo ignora saltos velocidad y teclas de pausa`() = runTest {
        origen = OrigenStream.Directo("canal")
        val mandos = crearMandos()
        mandos.desplazar(SALTO_TIEMPO_MS)
        mandos.ciclarVelocidad()
        mandos.establecerPausa(reproducir = false)
        assertTrue(falso.ordenes.isEmpty())
        assertEquals(VelocidadVideo.X1, mandos.velocidad)
    }

    @Test
    fun `los saltos no se salen del video y mueven donde seguir`() = runTest {
        val mandos = crearMandos()
        mandos.desplazar(SALTO_TIEMPO_MS)
        assertEquals(110_000L, mandos.posicionMs)
        assertEquals(110_000L, progresoVod.posicionReanudacionMs)
        assertFalse(capa.capaVisible)

        falso.posicionMs = 4_000L
        mandos.desplazar(-SALTO_TIEMPO_MS)
        assertEquals(0L, mandos.posicionMs)

        falso.posicionMs = DURACION_MS - 1_000L
        mandos.desplazar(SALTO_TIEMPO_MS)
        assertEquals(DURACION_MS, mandos.posicionMs)
    }

    @Test
    fun `la velocidad sobrevive a un player nuevo y se reinicia al cambiar de video`() = runTest {
        val mandos = crearMandos()
        mandos.ciclarVelocidad()
        val elegida = VelocidadVideo.X1.siguiente()
        assertEquals(elegida, mandos.velocidad)

        player = null
        mandos.reiniciar(posicionInicialMs = 0L)
        assertEquals(elegida, mandos.velocidad)

        player = falso.player
        mandos.reiniciarVelocidad()
        assertEquals(VelocidadVideo.X1, mandos.velocidad)
        assertEquals(listOf("velocidad=${elegida.factor}", "velocidad=1.0"), falso.ordenes)
    }

    @Test
    fun `sin duracion se conserva la ultima y al recargar vuelve a cero`() = runTest {
        val mandos = crearMandos()
        mandos.refrescarProgreso()
        falso.duracionMs = C.TIME_UNSET
        mandos.refrescarProgreso()
        assertEquals(DURACION_MS, mandos.duracionMs)

        mandos.reproduciendoAhora = false
        mandos.quiereReproducir = false
        mandos.reiniciar(posicionInicialMs = 50_000L)
        assertEquals(50_000L, mandos.posicionMs)
        assertEquals(0L, mandos.duracionMs)
        assertTrue(mandos.reproduciendoAhora)
        assertTrue(mandos.quiereReproducir)
    }

    @Test
    fun `sin player los mandos no hacen nada`() = runTest {
        player = null
        val mandos = crearMandos()
        mandos.alternarPausa()
        mandos.establecerPausa(reproducir = true)
        mandos.desplazar(SALTO_TIEMPO_MS)
        mandos.reanudarDirecto()
        assertTrue(falso.ordenes.isEmpty())
        assertFalse(capa.capaVisible)
    }

    @Test
    fun `saltar a una posicion salta una vez y es la que se guarda`() = runTest {
        val mandos = crearMandos()
        mandos.saltarA(5_000_000L)
        assertEquals(listOf("seekTo=5000000"), falso.ordenes)
        assertEquals(5_000_000L, mandos.posicionMs)
        assertEquals(5_000_000L, progresoVod.posicionReanudacionMs)

        mandos.saltarA(DURACION_MS + 60_000L)
        assertEquals(DURACION_MS, mandos.posicionMs)
    }

    @Test
    fun `un directo no salta a una posicion`() = runTest {
        origen = OrigenStream.Directo("canal")
        crearMandos().saltarA(5_000_000L)
        assertTrue(falso.ordenes.isEmpty())
    }

    private companion object {
        const val ID = "123"
        const val DURACION_MS = 7_200_000L
    }
}
