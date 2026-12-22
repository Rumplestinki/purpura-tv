package dev.purpura.tv.ui.avisos

import dev.purpura.tv.datos.avisos.AvisoDirecto
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.comun.TipoEventoTecla
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AnfitrionAvisosTest {

    private fun crearDirecto(login: String) = Directo(
        login = login,
        nombreVisible = login,
        titulo = "Directo de $login",
        categoria = "Just Chatting",
        espectadores = 1_000,
        miniaturaUrl = null,
    )

    @Test
    fun muestraTarjetaDurante10SegundosYLaOcultaAlCumplirse() = runTest {
        val flujoAvisos = MutableSharedFlow<AvisoDirecto>(extraBufferCapacity = 4)
        val anfitrion = AnfitrionAvisos(
            avisos = flujoAvisos,
            puedeMostrar = { true },
            onAbrir = {},
            alcance = backgroundScope,
            ahoraMs = { testScheduler.currentTime },
        )

        anfitrion.alIniciar()
        runCurrent()

        val aviso = AvisoDirecto(directo = crearDirecto("midudev"), otros = 0)
        flujoAvisos.emit(aviso)
        runCurrent()
        assertEquals(aviso, anfitrion.avisoVisible.value)

        advanceTimeBy(9_999L)
        runCurrent()
        assertEquals(aviso, anfitrion.avisoVisible.value)

        advanceTimeBy(1L)
        runCurrent()
        assertNull(anfitrion.avisoVisible.value)
    }

    @Test
    fun avisoNuevoSustituyeAlAnteriorYReiniciaLos10Segundos() = runTest {
        val flujoAvisos = MutableSharedFlow<AvisoDirecto>(extraBufferCapacity = 4)
        val anfitrion = AnfitrionAvisos(
            avisos = flujoAvisos,
            puedeMostrar = { true },
            onAbrir = {},
            alcance = backgroundScope,
            ahoraMs = { testScheduler.currentTime },
        )

        anfitrion.alIniciar()
        runCurrent()

        val primero = AvisoDirecto(directo = crearDirecto("canal1"), otros = 0)
        val segundo = AvisoDirecto(directo = crearDirecto("canal2"), otros = 1)

        flujoAvisos.emit(primero)
        runCurrent()
        assertEquals(primero, anfitrion.avisoVisible.value)

        advanceTimeBy(6_000L)
        runCurrent()

        flujoAvisos.emit(segundo)
        runCurrent()
        assertEquals(segundo, anfitrion.avisoVisible.value)

        // A los 9_999 ms desde el segundo (15_999 ms totales) sigue visible
        advanceTimeBy(9_999L)
        runCurrent()
        assertEquals(segundo, anfitrion.avisoVisible.value)

        // Al cumplirse 10_000 ms desde el segundo se oculta
        advanceTimeBy(1L)
        runCurrent()
        assertNull(anfitrion.avisoVisible.value)
    }

    @Test
    fun onStopConOkPulsadoOcultaTarjetaYSueltaPulsacionRetenida() = runTest {
        val flujoAvisos = MutableSharedFlow<AvisoDirecto>(extraBufferCapacity = 4)
        val abiertos = mutableListOf<Directo>()
        val reenviados = mutableListOf<String>()
        val anfitrion = AnfitrionAvisos(
            avisos = flujoAvisos,
            puedeMostrar = { true },
            onAbrir = { abiertos += it },
            alcance = backgroundScope,
            ahoraMs = { testScheduler.currentTime },
        )

        anfitrion.alIniciar()
        runCurrent()

        val aviso = AvisoDirecto(directo = crearDirecto("ibai"), otros = 0)
        flujoAvisos.emit(aviso)
        runCurrent()
        assertEquals(aviso, anfitrion.avisoVisible.value)

        // Pulsa OK y lo mantiene
        val consumidoDown = anfitrion.procesarEventoTecla(
            evento = "DOWN_1",
            esTeclaOk = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
            reenviar = {
                reenviados += it
                true
            },
        )
        assertTrue(consumidoDown)
        assertTrue(anfitrion.hayPulsacionRetenida)
        assertTrue(reenviados.isEmpty())

        // onStop antes de 600 ms: oculta tarjeta, suelta pulsación retenida y cancela el temporizador
        advanceTimeBy(300L)
        anfitrion.alDetener()

        assertNull(anfitrion.avisoVisible.value)
        assertFalse(anfitrion.hayPulsacionRetenida)

        // Aunque pase el tiempo del temporizador de 600 ms, no abre nada
        advanceTimeBy(1_000L)
        runCurrent()
        assertTrue(abiertos.isEmpty())

        // Un UP posterior no reenvía el DOWN viejo retenido, solo pasa el UP
        anfitrion.procesarEventoTecla(
            evento = "UP_1",
            esTeclaOk = true,
            tipo = TipoEventoTecla.UP,
            reenviar = {
                reenviados += it
                true
            },
        )
        assertEquals(listOf("UP_1"), reenviados)
        assertTrue(abiertos.isEmpty())
    }

    @Test
    fun pulsacionLargaSinEventosDeRepeticionAbreALos600MsPorTemporizador() = runTest {
        val flujoAvisos = MutableSharedFlow<AvisoDirecto>(extraBufferCapacity = 4)
        val abiertos = mutableListOf<Directo>()
        val reenviados = mutableListOf<String>()
        val anfitrion = AnfitrionAvisos(
            avisos = flujoAvisos,
            puedeMostrar = { true },
            onAbrir = { abiertos += it },
            alcance = backgroundScope,
            ahoraMs = { testScheduler.currentTime },
        )

        anfitrion.alIniciar()
        runCurrent()

        val directo = crearDirecto("rubius")
        flujoAvisos.emit(AvisoDirecto(directo = directo, otros = 0))
        runCurrent()

        // Solo llega DOWN inicial (repeatCount = 0), sin repeticiones del mando
        assertTrue(
            anfitrion.procesarEventoTecla(
                evento = "DOWN_OK",
                esTeclaOk = true,
                tipo = TipoEventoTecla.DOWN,
                repeatCount = 0,
                reenviar = {
                    reenviados += it
                    true
                },
            ),
        )

        advanceTimeBy(599L)
        runCurrent()
        assertTrue(abiertos.isEmpty())

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(listOf(directo), abiertos)
        assertNull(anfitrion.avisoVisible.value)
        assertTrue(reenviados.isEmpty())

        // Al soltar OK después, el UP se consume y no se reenvía a la pantalla de debajo
        assertTrue(
            anfitrion.procesarEventoTecla(
                evento = "UP_OK",
                esTeclaOk = true,
                tipo = TipoEventoTecla.UP,
                reenviar = {
                    reenviados += it
                    true
                },
            ),
        )
        assertTrue(reenviados.isEmpty())
    }

    @Test
    fun pulsacionCortaReenviaDownOriginalYUpEnOrden() = runTest {
        val flujoAvisos = MutableSharedFlow<AvisoDirecto>(extraBufferCapacity = 4)
        val reenviados = mutableListOf<String>()
        val anfitrion = AnfitrionAvisos(
            avisos = flujoAvisos,
            puedeMostrar = { true },
            onAbrir = {},
            alcance = backgroundScope,
            ahoraMs = { testScheduler.currentTime },
        )

        anfitrion.alIniciar()
        runCurrent()
        flujoAvisos.emit(AvisoDirecto(directo = crearDirecto("illojuan"), otros = 0))
        runCurrent()

        anfitrion.procesarEventoTecla(
            evento = "DOWN_ORIG",
            esTeclaOk = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
            reenviar = {
                reenviados += it
                true
            },
        )
        assertTrue(reenviados.isEmpty())

        advanceTimeBy(250L)
        anfitrion.procesarEventoTecla(
            evento = "UP_ORIG",
            esTeclaOk = true,
            tipo = TipoEventoTecla.UP,
            reenviar = {
                reenviados += it
                true
            },
        )

        assertEquals(listOf("DOWN_ORIG", "UP_ORIG"), reenviados)
    }

    @Test
    fun noRecogeAvisosAntesDeIniciarNiRespetaSiPuedeMostrarEsFalse() = runTest {
        val flujoAvisos = MutableSharedFlow<AvisoDirecto>(extraBufferCapacity = 4)
        var permitir = false
        val anfitrion = AnfitrionAvisos(
            avisos = flujoAvisos,
            puedeMostrar = { permitir },
            onAbrir = {},
            alcance = backgroundScope,
            ahoraMs = { testScheduler.currentTime },
        )

        // Sin alIniciar no recoge
        flujoAvisos.emit(AvisoDirecto(directo = crearDirecto("c1"), otros = 0))
        runCurrent()
        assertNull(anfitrion.avisoVisible.value)

        // Iniciado pero puedeMostrar == false
        anfitrion.alIniciar()
        runCurrent()
        flujoAvisos.emit(AvisoDirecto(directo = crearDirecto("c2"), otros = 0))
        runCurrent()
        assertNull(anfitrion.avisoVisible.value)

        // Con puedeMostrar == true sí muestra
        permitir = true
        val visible = AvisoDirecto(directo = crearDirecto("c3"), otros = 0)
        flujoAvisos.emit(visible)
        runCurrent()
        assertEquals(visible, anfitrion.avisoVisible.value)
    }

    @Test
    fun ocultarLimpiaTarjetaVisibleCancelaTemporizadorYSigueRecibiendoAvisos() = runTest {
        val flujoAvisos = MutableSharedFlow<AvisoDirecto>(extraBufferCapacity = 4)
        val anfitrion = AnfitrionAvisos(
            avisos = flujoAvisos,
            puedeMostrar = { true },
            onAbrir = {},
            alcance = backgroundScope,
            ahoraMs = { testScheduler.currentTime },
        )

        anfitrion.alIniciar()
        runCurrent()

        val primero = AvisoDirecto(directo = crearDirecto("canal1"), otros = 0)
        flujoAvisos.emit(primero)
        runCurrent()
        assertEquals(primero, anfitrion.avisoVisible.value)

        advanceTimeBy(3_000L)
        anfitrion.ocultar()
        assertNull(anfitrion.avisoVisible.value)

        // El temporizador anterior queda cancelado y no afecta a un aviso nuevo posterior
        advanceTimeBy(4_000L)
        val segundo = AvisoDirecto(directo = crearDirecto("canal2"), otros = 0)
        flujoAvisos.emit(segundo)
        runCurrent()
        assertEquals(segundo, anfitrion.avisoVisible.value)

        // Si el temporizador del primero siguiera vivo habría ocultado a los 3_000 ms
        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(segundo, anfitrion.avisoVisible.value)

        advanceTimeBy(5_000L)
        runCurrent()
        assertNull(anfitrion.avisoVisible.value)
    }

    @Test
    fun ocultarConOkRetenidoCancelaPulsacionLargaYNoReenviaDownViejo() = runTest {
        val flujoAvisos = MutableSharedFlow<AvisoDirecto>(extraBufferCapacity = 4)
        val abiertos = mutableListOf<Directo>()
        val reenviados = mutableListOf<String>()
        val anfitrion = AnfitrionAvisos(
            avisos = flujoAvisos,
            puedeMostrar = { true },
            onAbrir = { abiertos += it },
            alcance = backgroundScope,
            ahoraMs = { testScheduler.currentTime },
        )

        anfitrion.alIniciar()
        runCurrent()

        flujoAvisos.emit(AvisoDirecto(directo = crearDirecto("auronplay"), otros = 0))
        runCurrent()

        assertTrue(
            anfitrion.procesarEventoTecla(
                evento = "DOWN_RETENIDO",
                esTeclaOk = true,
                tipo = TipoEventoTecla.DOWN,
                repeatCount = 0,
                reenviar = {
                    reenviados += it
                    true
                },
            ),
        )
        assertTrue(anfitrion.hayPulsacionRetenida)
        assertTrue(reenviados.isEmpty())

        advanceTimeBy(300L)
        anfitrion.ocultar()

        assertNull(anfitrion.avisoVisible.value)
        assertFalse(anfitrion.hayPulsacionRetenida)

        advanceTimeBy(1_000L)
        runCurrent()
        assertTrue(abiertos.isEmpty())

        // Al soltar OK después de ocultar(), no se reenvía el DOWN retenido ni se abre el aviso
        anfitrion.procesarEventoTecla(
            evento = "UP_POST",
            esTeclaOk = true,
            tipo = TipoEventoTecla.UP,
            reenviar = {
                reenviados += it
                true
            },
        )
        assertEquals(listOf("UP_POST"), reenviados)
        assertTrue(abiertos.isEmpty())

        // Una nueva pulsación corta de OK funciona normalmente
        anfitrion.procesarEventoTecla(
            evento = "DOWN_NUEVO",
            esTeclaOk = true,
            tipo = TipoEventoTecla.DOWN,
            repeatCount = 0,
            reenviar = {
                reenviados += it
                true
            },
        )
        anfitrion.procesarEventoTecla(
            evento = "UP_NUEVO",
            esTeclaOk = true,
            tipo = TipoEventoTecla.UP,
            reenviar = {
                reenviados += it
                true
            },
        )
        assertEquals(listOf("UP_POST", "DOWN_NUEVO", "UP_NUEVO"), reenviados)
    }
}
