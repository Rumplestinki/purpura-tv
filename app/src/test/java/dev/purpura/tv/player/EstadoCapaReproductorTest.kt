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
        assertFalse(estado.listaChatAbierta)

        val consumido = estado.pulsarOk()

        assertTrue(consumido)
        assertTrue(estado.capaVisible)
        assertFalse(estado.listaCalidadAbierta)
        assertFalse(estado.listaChatAbierta)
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

    @Test
    fun mientrasListaCalidadEstaAbiertaLosControlesNoSeOcultanSolos() {
        var tiempo = 1_000L
        val estado = EstadoCapaReproductor(ahoraMs = { tiempo })
        estado.pulsarOk()
        estado.abrirListaCalidad()

        tiempo += 60_000L

        assertFalse(estado.evaluarTemporizador())
        assertTrue(estado.capaVisible)
        assertTrue(estado.listaCalidadAbierta)
        assertTrue(estado.hayListaAbierta)
        assertEquals(5_000L, estado.tiempoRestanteOcultadoMs())
    }

    @Test
    fun listaChatNoSeOcultaSolaYAlCerrarConAtrasVuelveAControlesYLuegoSale() {
        var tiempo = 1_000L
        val estado = EstadoCapaReproductor(ahoraMs = { tiempo })
        estado.pulsarOk()
        estado.abrirListaChat()

        assertTrue(estado.capaVisible)
        assertTrue(estado.listaChatAbierta)
        assertFalse(estado.listaCalidadAbierta)
        assertTrue(estado.hayListaAbierta)

        // Simula cambiar opciones del chat durante tiempo prolongado: la lista sigue abierta.
        tiempo += 30_000L
        estado.registrarInteraccion()
        tiempo += 30_000L
        assertFalse(estado.evaluarTemporizador())
        assertTrue(estado.listaChatAbierta)

        // Primer Atrás: cierra la lista de chat y reinicia el auto-ocultado de controles.
        assertTrue(estado.atras())
        assertTrue(estado.capaVisible)
        assertFalse(estado.listaChatAbierta)
        assertFalse(estado.hayListaAbierta)
        assertEquals(5_000L, estado.tiempoRestanteOcultadoMs())

        // Segundo Atrás: oculta la capa de controles.
        assertTrue(estado.atras())
        assertFalse(estado.capaVisible)

        // Tercer Atrás: ya no se intercepta (permite salir).
        assertFalse(estado.debeInterceptarAtras())
        assertFalse(estado.atras())
    }

    @Test
    fun abrirUnaListaCierraLaOtra() {
        val estado = EstadoCapaReproductor(ahoraMs = { 1_000L })
        estado.pulsarOk()

        estado.abrirListaCalidad()
        assertTrue(estado.listaCalidadAbierta)
        assertFalse(estado.listaChatAbierta)

        estado.abrirListaChat()
        assertFalse(estado.listaCalidadAbierta)
        assertTrue(estado.listaChatAbierta)
    }

    @Test
    fun silenciarAlternaVolumenYPersisteAlOcultarControlesPeroNoEnNuevaInstancia() {
        var tiempo = 1_000L
        val estado = EstadoCapaReproductor(ahoraMs = { tiempo })

        assertFalse(estado.silenciado)
        assertEquals(1f, estado.volumenReproductor(), 0f)

        estado.pulsarOk()
        tiempo += 4_000L
        assertTrue(estado.alternarSilencio())
        assertTrue(estado.silenciado)
        assertEquals(0f, estado.volumenReproductor(), 0f)
        assertEquals(5_000L, estado.tiempoRestanteOcultadoMs())

        // Ocultar controles (como al cambiar de canal, reconectar o auto-ocultar) mantiene el silencio.
        estado.ocultar()
        assertTrue(estado.silenciado)
        assertEquals(0f, estado.volumenReproductor(), 0f)

        estado.pulsarOk()
        assertTrue(estado.silenciado)
        assertFalse(estado.alternarSilencio())
        assertEquals(1f, estado.volumenReproductor(), 0f)

        // Al volver a entrar al reproductor se crea un estado nuevo con sonido activo.
        val nuevaEntrada = EstadoCapaReproductor(ahoraMs = { tiempo })
        assertFalse(nuevaEntrada.silenciado)
        assertEquals(1f, nuevaEntrada.volumenReproductor(), 0f)
    }
}
