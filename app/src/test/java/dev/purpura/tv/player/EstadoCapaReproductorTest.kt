package dev.purpura.tv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EstadoCapaReproductorTest {

    @Test
    fun okMuestraLaCapaConListaCerrada() {
        var tiempo = 1_000L
        val estado = EstadoCapaReproductor(ahoraMs = { tiempo })

        assertFalse(estado.capaVisible)
        assertFalse(estado.listaCalidadAbierta)

        val consumido = estado.pulsarOk()

        assertTrue(consumido)
        assertTrue(estado.capaVisible)
        assertFalse(estado.listaCalidadAbierta)
        assertEquals(5_000L, estado.tiempoRestanteOcultadoMs())
    }

    @Test
    fun atrasConListaAbiertaCierraSoloLaListaYConsume() {
        var tiempo = 1_000L
        val estado = EstadoCapaReproductor(ahoraMs = { tiempo })
        estado.pulsarOk()
        tiempo += 1_000L
        estado.abrirListaCalidad()
        tiempo += 2_000L

        val consumido = estado.atras()

        assertTrue(consumido)
        assertTrue(estado.capaVisible)
        assertFalse(estado.listaCalidadAbierta)
        assertEquals(5_000L, estado.tiempoRestanteOcultadoMs())
    }

    @Test
    fun atrasConCapaVisibleYListaCerradaOcultaLaCapaYConsume() {
        val estado = EstadoCapaReproductor(ahoraMs = { 1_000L })
        estado.pulsarOk()

        val consumido = estado.atras()

        assertTrue(consumido)
        assertFalse(estado.capaVisible)
        assertFalse(estado.listaCalidadAbierta)
    }

    @Test
    fun atrasSinCapaNoSeConsume() {
        val estado = EstadoCapaReproductor(ahoraMs = { 1_000L })

        assertFalse(estado.debeInterceptarAtras())
        assertFalse(estado.atras())
        assertFalse(estado.capaVisible)
    }

    @Test
    fun temporizadorDeCincoSegundosOcultaLaCapa() {
        var tiempo = 10_000L
        val estado = EstadoCapaReproductor(ahoraMs = { tiempo })
        estado.pulsarOk()

        tiempo += 4_999L
        assertFalse(estado.evaluarTemporizador())
        assertTrue(estado.capaVisible)
        assertEquals(1L, estado.tiempoRestanteOcultadoMs())

        tiempo += 1L
        assertTrue(estado.evaluarTemporizador())
        assertFalse(estado.capaVisible)
        assertFalse(estado.listaCalidadAbierta)
    }

    @Test
    fun elegirCalidadCierraListaYReiniciaTemporizador() {
        var tiempo = 1_000L
        val estado = EstadoCapaReproductor(ahoraMs = { tiempo })
        estado.pulsarOk()
        estado.abrirListaCalidad()

        tiempo += 4_000L
        estado.alElegirCalidad()

        assertTrue(estado.capaVisible)
        assertFalse(estado.listaCalidadAbierta)
        assertEquals(5_000L, estado.tiempoRestanteOcultadoMs())

        tiempo += 4_500L
        assertFalse(estado.evaluarTemporizador())
        assertTrue(estado.capaVisible)

        tiempo += 500L
        assertTrue(estado.evaluarTemporizador())
        assertFalse(estado.capaVisible)
    }
}
