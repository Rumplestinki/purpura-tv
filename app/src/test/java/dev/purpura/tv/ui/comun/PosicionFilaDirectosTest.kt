package dev.purpura.tv.ui.comun

import org.junit.Assert.assertEquals
import org.junit.Test

class PosicionFilaDirectosTest {

    private val inicio = PosicionFila(indice = 0, desplazamiento = 0)

    @Test
    fun `sin foco la fila sigue al principio aunque otro directo adelante al primero`() {
        assertEquals(inicio, posicionTrasCambio(listOf("b", "a", "c"), inicio, enfocada = null))
    }

    @Test
    fun `sin foco la fila no salta con la primera tarjeta cuando baja de puesto`() {
        val actual = PosicionFila(indice = 2, desplazamiento = 40)

        assertEquals(actual, posicionTrasCambio(listOf("b", "c", "d", "e", "a"), actual, enfocada = null))
    }

    @Test
    fun `la tarjeta enfocada se queda en el mismo punto de la pantalla`() {
        val enfocada = TarjetaEnFila("a", margen = 300, margenMaximo = 1_200)

        assertEquals(
            PosicionFila(indice = 4, desplazamiento = -300),
            posicionTrasCambio(listOf("b", "c", "d", "e", "a"), inicio, enfocada),
        )
    }

    @Test
    fun `una tarjeta enfocada a medio salir queda entera a la vista`() {
        val logins = listOf("b", "a")

        assertEquals(
            PosicionFila(1, -1_200),
            posicionTrasCambio(logins, inicio, TarjetaEnFila("a", margen = 1_500, margenMaximo = 1_200)),
        )
        assertEquals(
            PosicionFila(1, 0),
            posicionTrasCambio(logins, inicio, TarjetaEnFila("a", margen = -80, margenMaximo = 1_200)),
        )
    }

    @Test
    fun `si termina el directo enfocado la fila no se mueve y su vecina ocupa el sitio`() {
        val actual = PosicionFila(indice = 6, desplazamiento = 25)
        val enfocada = TarjetaEnFila("terminado", margen = 300, margenMaximo = 1_200)

        assertEquals(actual, posicionTrasCambio(List(12) { "canal$it" }, actual, enfocada))
    }

    @Test
    fun `una lista mas corta no deja la fila fuera de rango`() {
        val actual = PosicionFila(indice = 9, desplazamiento = 0)

        assertEquals(PosicionFila(2, 0), posicionTrasCambio(listOf("a", "b", "c"), actual, enfocada = null))
    }
}
