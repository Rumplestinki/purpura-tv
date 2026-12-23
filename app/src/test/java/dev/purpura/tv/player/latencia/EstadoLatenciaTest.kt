package dev.purpura.tv.player.latencia

import dev.purpura.tv.player.latencia.ListasDePrueba.lista
import dev.purpura.tv.player.latencia.ListasDePrueba.url
import dev.purpura.tv.player.stream.OrigenStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EstadoLatenciaTest {

    @Test
    fun `un canal sin adelantados nunca se acerca`() {
        val estado = EstadoLatencia()

        assertNull(estado.interpretar(lista(adelantados = 0)))
        assertFalse(estado.cerca)
    }

    @Test
    fun `la lista maestra no cambia el estado`() {
        val estado = EstadoLatencia()
        estado.interpretar(lista())

        assertNull(estado.interpretar("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nhttps://ejemplo.invalid/a\n"))
        assertTrue(estado.cerca)
    }

    @Test
    fun `un segmento deja de contar como adelantado cuando termina`() {
        val estado = EstadoLatencia()
        estado.interpretar(lista(primero = 100))
        assertTrue(estado.esAdelantada(url(114)))
        assertFalse(estado.esAdelantada(url(113)))

        estado.interpretar(lista(primero = 101))
        assertFalse(estado.esAdelantada(url(114)))
        assertTrue(estado.esAdelantada(url(116)))
        assertEquals(2, estado.adelantados)
    }

    @Test
    fun `durante un anuncio se sostiene el retraso y despues se vuelve a adelantar`() {
        val estado = EstadoLatencia()
        estado.interpretar(lista())

        assertNotNull(estado.interpretar(lista(primero = 101, titulo = { "Amazon" }, adelantados = 0)))
        assertTrue(estado.cerca)
        assertEquals(0, estado.adelantados)

        estado.interpretar(lista(primero = 120))
        assertEquals(2, estado.adelantados)
    }

    @Test
    fun `al volver al retraso normal todas las listas quedan como vienen`() {
        val estado = EstadoLatencia()
        estado.interpretar(lista())
        estado.volverARetrasoNormal()

        assertNull(estado.interpretar(lista(primero = 101)))
        assertFalse(estado.cerca)
        assertFalse(estado.esAdelantada(url(115)))
        assertNull(estado.interpretar(lista(primero = 102)))
    }

    @Test
    fun `el retraso normal dura hasta cambiar de canal`() {
        val canales = CanalConRetrasoNormal()
        val uno = OrigenStream.Directo("uno")

        assertTrue(canales.permiteAcercarse(uno))
        canales.marcarActual()
        assertFalse(canales.permiteAcercarse(uno))
        assertFalse(canales.permiteAcercarse(OrigenStream.Directo("uno")))
        assertTrue(canales.permiteAcercarse(OrigenStream.Directo("dos")))
        assertTrue(canales.permiteAcercarse(uno))
    }

    @Test
    fun `el objetivo ignora el baile de las recargas y sigue los cambios de verdad`() {
        val objetivo = ObjetivoEstable()

        assertEquals(8_000L, objetivo.actualizar(8_000L))
        assertEquals(6_500L, objetivo.actualizar(6_500L))
        assertEquals(6_500L, objetivo.actualizar(8_900L))
        assertEquals(14_000L, objetivo.actualizar(14_000L))
        objetivo.olvidar()
        assertEquals(15_000L, objetivo.actualizar(15_000L))
    }
}
