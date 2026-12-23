package dev.purpura.tv.ui.buscar

import dev.purpura.tv.datos.helix.CanalBusqueda
import dev.purpura.tv.datos.helix.Categoria
import org.junit.Assert.assertEquals
import org.junit.Test

class FocoResultadosTest {

    private val pedida = BusquedaPedida(consulta = "ibai", estadoPrevio = null)

    @Test
    fun conResultadosVaAlPrimero() {
        assertEquals(DestinoFocoBusqueda.PRIMERA_FILA, decidirFocoBusqueda(resultados(), pedida))
        assertEquals(
            DestinoFocoBusqueda.PRIMERA_FILA,
            decidirFocoBusqueda(
                EstadoBusqueda.Resultados(canales = emptyList(), categorias = listOf(categoria())),
                pedida,
            ),
        )
    }

    @Test
    fun mientrasCargaEsperaEnElCampo() {
        assertEquals(DestinoFocoBusqueda.ESPERAR, decidirFocoBusqueda(EstadoBusqueda.Inicial, pedida))
        assertEquals(DestinoFocoBusqueda.ESPERAR, decidirFocoBusqueda(EstadoBusqueda.Cargando, pedida))
    }

    @Test
    fun noSaltaALosResultadosAnterioresAntesDeEmpezarACargar() {
        val anteriores = resultados()
        val repetida = pedida.copy(estadoPrevio = anteriores)

        assertEquals(DestinoFocoBusqueda.ESPERAR, decidirFocoBusqueda(anteriores, repetida))
        // La misma búsqueda puede traer lo mismo: es una respuesta nueva aunque sea igual.
        assertEquals(DestinoFocoBusqueda.PRIMERA_FILA, decidirFocoBusqueda(resultados(), repetida))
    }

    @Test
    fun conErrorVaAReintentar() {
        assertEquals(
            DestinoFocoBusqueda.PRIMERA_FILA,
            decidirFocoBusqueda(EstadoBusqueda.Error("sin red"), pedida),
        )
    }

    @Test
    fun sinResultadosSeQuedaEnElCampo() {
        assertEquals(DestinoFocoBusqueda.NO_MOVER, decidirFocoBusqueda(EstadoBusqueda.SinResultados, pedida))
        assertEquals(
            DestinoFocoBusqueda.NO_MOVER,
            decidirFocoBusqueda(EstadoBusqueda.Resultados(emptyList(), emptyList()), pedida),
        )
    }

    @Test
    fun siLaPersonaSeMovioOSoloEstaEscribiendoNoSeLeQuitaElFoco() {
        assertEquals(DestinoFocoBusqueda.NO_MOVER, decidirFocoBusqueda(resultados(), pedida = null))
        assertEquals(
            DestinoFocoBusqueda.NO_MOVER,
            decidirFocoBusqueda(EstadoBusqueda.Error("sin red"), pedida = null),
        )
    }

    @Test
    fun sinSesionDecideLaPantalla() {
        assertEquals(DestinoFocoBusqueda.NO_MOVER, decidirFocoBusqueda(EstadoBusqueda.SinSesion, pedida))
        assertEquals(DestinoFocoBusqueda.NO_MOVER, decidirFocoBusqueda(EstadoBusqueda.SesionCaducada, pedida))
    }

    private fun resultados() = EstadoBusqueda.Resultados(
        canales = listOf(
            CanalBusqueda(
                id = "1",
                login = "ibai",
                nombreVisible = "ibai",
                avatarUrl = null,
                enVivo = true,
                titulo = "",
                categoria = "",
            ),
        ),
        categorias = emptyList(),
    )

    private fun categoria() = Categoria(id = "1", nombre = "Just Chatting", caratulaUrl = null)
}
