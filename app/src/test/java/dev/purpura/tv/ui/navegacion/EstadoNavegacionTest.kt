package dev.purpura.tv.ui.navegacion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EstadoNavegacionTest {

    @Test
    fun arrancaEnInicio() {
        val estado = EstadoNavegacion()

        assertEquals(Destino.Inicio, estado.destinoActual)
    }

    @Test
    fun irCambiaElDestino() {
        val estado = EstadoNavegacion()

        estado.ir(Destino.Explorar)

        assertEquals(Destino.Explorar, estado.destinoActual)
    }

    @Test
    fun atrasDesdeExplorarVuelveAInicioYDevuelveConsumido() {
        val estado = EstadoNavegacion()
        estado.ir(Destino.Explorar)

        val consumido = estado.atras()

        assertTrue(consumido)
        assertEquals(Destino.Inicio, estado.destinoActual)
    }

    @Test
    fun atrasDesdeInicioDevuelveNoConsumido() {
        val estado = EstadoNavegacion()

        val consumido = estado.atras()

        assertFalse(consumido)
        assertEquals(Destino.Inicio, estado.destinoActual)
    }

    @Test
    fun atrasConFocoEnMenuDevuelveConsumidoSinCambiarDestino() {
        val estado = EstadoNavegacion()
        estado.ir(Destino.Explorar)

        val consumido = estado.atras(focoEnMenu = true)

        assertTrue(consumido)
        assertEquals(Destino.Explorar, estado.destinoActual)
    }

    @Test
    fun ordenDeDestinosEsElAcordado() {
        assertEquals(
            listOf(
                Destino.Inicio,
                Destino.Siguiendo,
                Destino.Explorar,
                Destino.Buscar,
                Destino.Ajustes,
            ),
            Destino.entries,
        )
    }
}
