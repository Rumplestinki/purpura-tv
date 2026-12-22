package dev.purpura.tv.player

import org.junit.Assert.assertEquals
import org.junit.Test

class VelocidadVideoTest {

    @Test
    fun `los factores son 1, 1,25, 1,5, 1,75 y 2 en ese orden`() {
        val factores = VelocidadVideo.entries.map { it.factor }

        assertEquals(listOf(1f, 1.25f, 1.5f, 1.75f, 2f), factores)
    }

    @Test
    fun `siguiente recorre todas las velocidades`() {
        val recorrido = generateSequence(VelocidadVideo.X1) { it.siguiente() }
            .take(VelocidadVideo.entries.size)
            .toList()

        assertEquals(VelocidadVideo.entries.toList(), recorrido)
    }

    @Test
    fun `desde 2x vuelve a 1x`() {
        assertEquals(VelocidadVideo.X1, VelocidadVideo.X2.siguiente())
    }

    @Test
    fun `cinco pulsaciones desde 1x regresan a 1x`() {
        val final = (1..5).fold(VelocidadVideo.X1) { actual, _ -> actual.siguiente() }

        assertEquals(VelocidadVideo.X1, final)
    }
}
