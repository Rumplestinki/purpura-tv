package dev.purpura.tv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaltoMantenidoTest {

    private var reloj = 0L
    private var posicionReal = 0L
    private val saltos = mutableListOf<Long>()

    private fun crear() = SaltoMantenido(
        leerPosicionMs = { posicionReal },
        alConfirmar = { saltos += it },
        ahoraMs = { reloj },
    )

    /** Pulsa la flecha, deja pasar [tiempoMs] repitiéndola cada 100 ms y la suelta. */
    private fun mantener(
        salto: SaltoMantenido,
        sentido: Int,
        tiempoMs: Long,
        duracionMs: Long,
    ) {
        salto.alBajar(sentido, duracionMs)
        var pasado = 0L
        while (pasado < tiempoMs) {
            val paso = minOf(100L, tiempoMs - pasado)
            reloj += paso
            pasado += paso
            salto.alBajar(sentido, duracionMs)
            salto.refrescar()
        }
        salto.alSoltar(sentido)
    }

    @Test
    fun `una pulsacion suelta salta 10 segundos`() {
        posicionReal = 100_000L
        val salto = crear()
        salto.alBajar(SENTIDO_ADELANTE, VEINTE_HORAS_MS)
        assertEquals(110_000L, salto.posicionVista)
        assertTrue(salto.alSoltar(SENTIDO_ADELANTE))
        assertEquals(listOf(110_000L), saltos)
        assertNull(salto.posicionVista)
    }

    @Test
    fun `una pulsacion hacia atras salta 10 segundos y no baja de cero`() {
        posicionReal = 4_000L
        val salto = crear()
        salto.alBajar(SENTIDO_ATRAS, VEINTE_HORAS_MS)
        salto.alSoltar(SENTIDO_ATRAS)
        assertEquals(listOf(0L), saltos)
    }

    @Test
    fun `un toque suelto cerca del final llega al final como hoy`() {
        posicionReal = 57_000L
        val salto = crear()
        salto.alBajar(SENTIDO_ADELANTE, 60_000L)
        salto.alSoltar(SENTIDO_ADELANTE)
        assertEquals(listOf(60_000L), saltos)
    }

    @Test
    fun `mantener 1 segundo en una grabacion de 20 horas va a 60 s por segundo`() {
        posicionReal = 0L
        mantener(crear(), SENTIDO_ADELANTE, 1_000L, VEINTE_HORAS_MS)
        assertEquals(listOf(60_000L), saltos)
    }

    @Test
    fun `mantener 3 segundos suma los dos primeros tramos`() {
        posicionReal = 0L
        mantener(crear(), SENTIDO_ADELANTE, 3_000L, VEINTE_HORAS_MS)
        // 1,5 s a 60 s/s + 1,5 s a 300 s/s
        assertEquals(listOf(540_000L), saltos)
    }

    @Test
    fun `mantener 6 segundos llega al tramo rapido`() {
        posicionReal = 0L
        mantener(crear(), SENTIDO_ADELANTE, 6_000L, VEINTE_HORAS_MS)
        // 90 s + 2,5 s a 300 s/s + 2 s a 1200 s/s
        assertEquals(listOf(3_240_000L), saltos)
    }

    @Test
    fun `hacia atras mantiene la misma cuenta y se detiene en cero`() {
        posicionReal = 1_000_000L
        mantener(crear(), SENTIDO_ATRAS, 3_000L, VEINTE_HORAS_MS)
        assertEquals(listOf(460_000L), saltos)

        saltos.clear()
        posicionReal = 30_000L
        mantener(crear(), SENTIDO_ATRAS, 6_000L, VEINTE_HORAS_MS)
        assertEquals(listOf(0L), saltos)
    }

    @Test
    fun `en un clip de 30 segundos la velocidad nunca baja de 10 s por segundo`() {
        assertEquals(10_000L, limitarVelocidadMantenida(1_200_000L, 30_000L))
        posicionReal = 0L
        mantener(crear(), SENTIDO_ADELANTE, 1_000L, 30_000L)
        // 10 s/s durante 1 s: justo el salto normal
        assertEquals(listOf(10_000L), saltos)

        saltos.clear()
        reloj += 10_000L
        mantener(crear(), SENTIDO_ADELANTE, 2_000L, 30_000L)
        assertEquals(listOf(20_000L), saltos)
    }

    @Test
    fun `la velocidad topa en la duracion entera en 15 segundos`() {
        // 1 hora: 3600 s / 15 = 240 s por segundo; el tramo de 1200 s/s se queda en 240
        assertEquals(240_000L, limitarVelocidadMantenida(1_200_000L, 3_600_000L))
        assertEquals(60_000L, limitarVelocidadMantenida(60_000L, 3_600_000L))
        assertEquals(1_200_000L, limitarVelocidadMantenida(1_200_000L, VEINTE_HORAS_MS))
    }

    @Test
    fun `al mantener no se pasa de los ultimos 5 segundos`() {
        posicionReal = 0L
        mantener(crear(), SENTIDO_ADELANTE, 30_000L, 600_000L)
        assertEquals(listOf(595_000L), saltos)
    }

    @Test
    fun `mantener desde dentro del margen final no retrocede ni se pasa del final`() {
        posicionReal = 58_000L
        mantener(crear(), SENTIDO_ADELANTE, 5_000L, 60_000L)
        assertEquals(listOf(60_000L), saltos)
    }

    @Test
    fun `con duracion desconocida avanza lento y sin tope por arriba`() {
        posicionReal = 50_000L
        mantener(crear(), SENTIDO_ADELANTE, 6_000L, 0L)
        // 10 s/s durante 6 s
        assertEquals(listOf(110_000L), saltos)
    }

    @Test
    fun `soltar aplica un unico salto aunque haya muchas repeticiones`() {
        posicionReal = 0L
        val salto = crear()
        mantener(salto, SENTIDO_ADELANTE, 5_000L, VEINTE_HORAS_MS)
        assertEquals(1, saltos.size)
        // Un soltado de más (otra tecla suelta, o un evento tardío) no salta otra vez.
        assertFalse(salto.alSoltar(SENTIDO_ADELANTE))
        salto.refrescar()
        assertEquals(1, saltos.size)
    }

    @Test
    fun `durante la pulsacion la barra se mueve y el video no salta`() {
        posicionReal = 0L
        val salto = crear()
        salto.alBajar(SENTIDO_ADELANTE, VEINTE_HORAS_MS)
        reloj += 1_000L
        salto.refrescar()
        assertEquals(60_000L, salto.posicionVista)
        reloj += 2_000L
        salto.alBajar(SENTIDO_ADELANTE, VEINTE_HORAS_MS)
        salto.refrescar()
        assertTrue(salto.posicionVista!! > 60_000L)
        assertTrue(saltos.isEmpty())
    }

    @Test
    fun `la otra flecha mientras se mantiene no cambia el salto`() {
        posicionReal = 100_000L
        val salto = crear()
        salto.alBajar(SENTIDO_ADELANTE, VEINTE_HORAS_MS)
        salto.alBajar(SENTIDO_ATRAS, VEINTE_HORAS_MS)
        assertFalse(salto.alSoltar(SENTIDO_ATRAS))
        assertTrue(salto.activo)
        salto.alSoltar(SENTIDO_ADELANTE)
        assertEquals(listOf(110_000L), saltos)
    }

    @Test
    fun `perder el foco a mitad salta a la posicion mostrada`() {
        posicionReal = 0L
        val salto = crear()
        salto.alBajar(SENTIDO_ADELANTE, VEINTE_HORAS_MS)
        reloj += 1_000L
        salto.refrescar()
        salto.confirmarSiActivo()
        assertEquals(listOf(60_000L), saltos)
        assertFalse(salto.activo)
        salto.confirmarSiActivo()
        assertEquals(1, saltos.size)
    }

    @Test
    fun `cancelar no salta y deja la barra libre`() {
        val salto = crear()
        salto.alBajar(SENTIDO_ADELANTE, VEINTE_HORAS_MS)
        reloj += 1_000L
        salto.cancelar()
        assertNull(salto.posicionVista)
        assertTrue(saltos.isEmpty())
    }

    @Test
    fun `si la tecla deja de dar eventos se da por soltada y salta`() {
        posicionReal = 0L
        val salto = crear()
        salto.alBajar(SENTIDO_ADELANTE, VEINTE_HORAS_MS)
        reloj += CADUCIDAD_TECLA_MS
        salto.refrescar()
        assertTrue(salto.activo)
        reloj += 1L
        assertTrue(salto.caducado())
        salto.refrescar()
        assertFalse(salto.activo)
        assertEquals(1, saltos.size)
    }

    @Test
    fun `las repeticiones mantienen viva la tecla`() {
        val salto = crear()
        salto.alBajar(SENTIDO_ADELANTE, VEINTE_HORAS_MS)
        repeat(30) {
            reloj += 500L
            salto.alBajar(SENTIDO_ADELANTE, VEINTE_HORAS_MS)
            salto.refrescar()
        }
        assertTrue(salto.activo)
        assertTrue(saltos.isEmpty())
    }

    private companion object {
        const val VEINTE_HORAS_MS = 72_000_000L
    }
}
