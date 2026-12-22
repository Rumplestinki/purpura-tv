package dev.purpura.tv.ui.navegacion

import org.junit.Assert.assertEquals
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
    fun atrasEnElContenidoAbreElMenuSinCambiarDeSeccion() {
        Destino.entries.forEach { destino ->
            val estado = EstadoNavegacion(destino)

            val accion = estado.atras(focoEnMenu = false)

            assertEquals(AccionAtras.AbrirMenu, accion)
            assertEquals(destino, estado.destinoActual)
        }
    }

    @Test
    fun atrasEnElMenuPideLaSalida() {
        val estado = EstadoNavegacion(Destino.Explorar)

        val accion = estado.atras(focoEnMenu = true)

        assertEquals(AccionAtras.PedirSalida, accion)
        assertEquals(Destino.Explorar, estado.destinoActual)
    }

    @Test
    fun atrasConElDialogoAbiertoLoCancela() {
        val estado = EstadoNavegacion(Destino.Buscar)

        assertEquals(AccionAtras.CancelarSalida, estado.atras(focoEnMenu = false, dialogoSalirAbierto = true))
        assertEquals(AccionAtras.CancelarSalida, estado.atras(focoEnMenu = true, dialogoSalirAbierto = true))
        assertEquals(Destino.Buscar, estado.destinoActual)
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
