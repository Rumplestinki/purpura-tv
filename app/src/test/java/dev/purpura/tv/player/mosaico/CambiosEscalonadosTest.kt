package dev.purpura.tv.player.mosaico

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CambiosEscalonadosTest {

    private class Escenario(scope: CoroutineScope, vararg logins: String) {
        val pendientes = logins.toMutableList()
        val aplicados = mutableListOf<String>()
        val cambios = CambiosEscalonados(
            scope = scope,
            siguientePendiente = { pendientes.firstOrNull() },
            aplicar = { login ->
                pendientes.remove(login)
                aplicados.add(login)
            },
        )
    }

    @Test
    fun elPrimeroCambiaAlMomentoYLosDemasDeUnoEnUno() = runTest {
        val e = Escenario(backgroundScope, "a", "b", "c")

        e.cambios.iniciar()
        runCurrent()
        assertEquals(listOf("a"), e.aplicados)

        advanceTimeBy(SEPARACION_CAMBIOS_CALIDAD_MS - 1)
        runCurrent()
        assertEquals(listOf("a"), e.aplicados)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("a", "b"), e.aplicados)

        advanceTimeBy(SEPARACION_CAMBIOS_CALIDAD_MS)
        runCurrent()
        assertEquals(listOf("a", "b", "c"), e.aplicados)
    }

    @Test
    fun sinPendientesNoHaceNadaYLuegoSePuedeVolverAUsar() = runTest {
        val e = Escenario(backgroundScope)
        e.cambios.iniciar()
        runCurrent()
        assertTrue(e.aplicados.isEmpty())

        e.pendientes.add("a")
        e.cambios.iniciar()
        runCurrent()
        assertEquals(listOf("a"), e.aplicados)
    }

    @Test
    fun pedirloOtraVezAMediasNoAdelantaTurnos() = runTest {
        val e = Escenario(backgroundScope, "a", "b")
        e.cambios.iniciar()
        runCurrent()

        e.pendientes.add("a")
        e.cambios.iniciar()
        runCurrent()
        assertEquals(listOf("a"), e.aplicados)

        advanceTimeBy(SEPARACION_CAMBIOS_CALIDAD_MS * 3)
        runCurrent()
        assertEquals(listOf("a", "b", "a"), e.aplicados)
    }

    @Test
    fun alCancelarNoSiguenLosQueFaltaban() = runTest {
        val e = Escenario(backgroundScope, "a", "b")
        e.cambios.iniciar()
        runCurrent()

        e.cambios.cancelar()
        advanceTimeBy(SEPARACION_CAMBIOS_CALIDAD_MS * 2)
        runCurrent()

        assertEquals(listOf("a"), e.aplicados)
    }
}
