package dev.purpura.tv.ui.inicio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FocoInicioTest {

    @Test
    fun `al quitar la primera tarjeta el foco pasa a la siguiente`() {
        val destino = calcularFocoTrasQuitar(
            idsActuales = listOf("a", "b", "c"),
            idEliminado = "a",
        )
        assertEquals(DestinoFocoTrasQuitar.Tarjeta("b"), destino)
    }

    @Test
    fun `al quitar una tarjeta del medio el foco pasa a la vecina derecha`() {
        val destino = calcularFocoTrasQuitar(
            idsActuales = listOf("a", "b", "c"),
            idEliminado = "b",
        )
        assertEquals(DestinoFocoTrasQuitar.Tarjeta("c"), destino)
    }

    @Test
    fun `al quitar la ultima tarjeta el foco pasa a la anterior`() {
        val destino = calcularFocoTrasQuitar(
            idsActuales = listOf("a", "b", "c"),
            idEliminado = "c",
        )
        assertEquals(DestinoFocoTrasQuitar.Tarjeta("b"), destino)
    }

    @Test
    fun `al quitar la unica tarjeta el foco pasa al estado vacio`() {
        val destino = calcularFocoTrasQuitar(
            idsActuales = listOf("a"),
            idEliminado = "a",
        )
        assertEquals(DestinoFocoTrasQuitar.EstadoVacio, destino)
    }

    @Test
    fun `al volver del reproductor mantiene foco en vod reordenado o cae al primero`() {
        assertEquals(
            "b",
            calcularIdFocoAlVolver(
                idsActuales = listOf("b", "a", "c"),
                idVodAbierto = "b",
                ultimoIdEnfocado = "b",
            ),
        )
        assertEquals(
            "a",
            calcularIdFocoAlVolver(
                idsActuales = listOf("a", "c"),
                idVodAbierto = "b",
                ultimoIdEnfocado = "b",
            ),
        )
        assertNull(
            calcularIdFocoAlVolver(
                idsActuales = emptyList(),
                idVodAbierto = "b",
                ultimoIdEnfocado = "b",
            ),
        )
    }
}
