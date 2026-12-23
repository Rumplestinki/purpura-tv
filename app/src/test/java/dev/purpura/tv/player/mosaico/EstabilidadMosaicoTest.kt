package dev.purpura.tv.player.mosaico

import dev.purpura.tv.datos.actualizacion.PreferenciasMemoria
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EstabilidadMosaicoTest {

    private class Escenario(scope: CoroutineScope, cantidad: Int) {
        var gestor = crearGestor(cantidad)
        val preferencias = PreferenciasMosaico(PreferenciasMemoria())
        val eventos = mutableListOf<String>()
        val estabilidad = EstabilidadMosaico(
            scope = scope,
            gestor = { gestor },
            preferencias = preferencias,
            onEvento = { eventos.add(it) },
        )

        val maxEstable: Int? get() = preferencias.leerMaxEstable()

        fun poner(estado: EstadoRecuadro, vararg numeros: Int) {
            numeros.forEach { gestor.actualizarEstadoRecuadro("canal_$it", estado) }
        }
    }

    @Test
    fun conUnSoloDirectoReproduciendoNoEmpiezaLaCuenta() = runTest {
        val e = Escenario(backgroundScope, cantidad = 2)
        e.poner(EstadoRecuadro.Reproduciendo, 1)
        e.poner(EstadoRecuadro.Buffering, 2)

        e.estabilidad.evaluar()
        advanceTimeBy(DURACION_ESTABILIDAD_MOSAICO_MS * 2)

        assertNull(e.maxEstable)
    }

    @Test
    fun conDosReproduciendoLoRecuerdaALosCincoMinutosYNoAntes() = runTest {
        val e = Escenario(backgroundScope, cantidad = 2)
        e.poner(EstadoRecuadro.Reproduciendo, 1, 2)

        e.estabilidad.evaluar()
        advanceTimeBy(DURACION_ESTABILIDAD_MOSAICO_MS - 1L)
        runCurrent()
        assertNull(e.maxEstable)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(2, e.maxEstable)
        assertEquals(1, e.eventos.size)
    }

    @Test
    fun volverAEvaluarConLosMismosDirectosNoReiniciaLaCuenta() = runTest {
        val e = Escenario(backgroundScope, cantidad = 2)
        e.poner(EstadoRecuadro.Reproduciendo, 1, 2)

        e.estabilidad.evaluar()
        advanceTimeBy(MITAD_MS)
        e.estabilidad.evaluar()
        advanceTimeBy(MITAD_MS)
        runCurrent()

        assertEquals(2, e.maxEstable)
    }

    @Test
    fun siEntraOtroDirectoLaCuentaEmpiezaDeNuevo() = runTest {
        val e = Escenario(backgroundScope, cantidad = 3)
        e.poner(EstadoRecuadro.Reproduciendo, 1, 2)

        e.estabilidad.evaluar()
        advanceTimeBy(MITAD_MS)
        e.poner(EstadoRecuadro.Reproduciendo, 3)
        e.estabilidad.evaluar()
        advanceTimeBy(MITAD_MS)
        runCurrent()
        assertNull(e.maxEstable)

        advanceTimeBy(MITAD_MS)
        runCurrent()
        assertEquals(3, e.maxEstable)
    }

    @Test
    fun unBufferingPasajeroNoCortaLaCuenta() = runTest {
        val e = Escenario(backgroundScope, cantidad = 2)
        e.poner(EstadoRecuadro.Reproduciendo, 1, 2)

        e.estabilidad.evaluar()
        advanceTimeBy(MITAD_MS)
        e.poner(EstadoRecuadro.Buffering, 2)
        e.estabilidad.evaluar()
        advanceTimeBy(MITAD_MS)
        runCurrent()

        assertEquals(2, e.maxEstable)
    }

    @Test
    fun siQuedaMenosDeDosActivosSeCortaYAlVolverEmpiezaDeCero() = runTest {
        val e = Escenario(backgroundScope, cantidad = 2)
        e.poner(EstadoRecuadro.Reproduciendo, 1, 2)

        e.estabilidad.evaluar()
        advanceTimeBy(MITAD_MS)
        e.poner(EstadoRecuadro.Error, 2)
        e.estabilidad.evaluar()
        e.poner(EstadoRecuadro.Reproduciendo, 2)
        e.estabilidad.evaluar()
        advanceTimeBy(MITAD_MS)
        runCurrent()
        assertNull(e.maxEstable)

        advanceTimeBy(MITAD_MS)
        runCurrent()
        assertEquals(2, e.maxEstable)
    }

    @Test
    fun siAlCumplirseQuedaMenosDeDosActivosNoRecuerdaNada() = runTest {
        val e = Escenario(backgroundScope, cantidad = 2)
        e.poner(EstadoRecuadro.Reproduciendo, 1, 2)

        e.estabilidad.evaluar()
        e.poner(EstadoRecuadro.Error, 2)
        advanceTimeBy(DURACION_ESTABILIDAD_MOSAICO_MS)
        runCurrent()

        assertNull(e.maxEstable)
        assertEquals(emptyList<String>(), e.eventos)
    }

    @Test
    fun reiniciarVuelveAContarDesdeCero() = runTest {
        val e = Escenario(backgroundScope, cantidad = 2)
        e.poner(EstadoRecuadro.Reproduciendo, 1, 2)

        e.estabilidad.evaluar()
        advanceTimeBy(MITAD_MS)
        e.estabilidad.reiniciar()
        advanceTimeBy(MITAD_MS)
        runCurrent()
        assertNull(e.maxEstable)

        advanceTimeBy(MITAD_MS)
        runCurrent()
        assertEquals(2, e.maxEstable)
    }

    @Test
    fun cancelarNoRecuerdaNada() = runTest {
        val e = Escenario(backgroundScope, cantidad = 2)
        e.poner(EstadoRecuadro.Reproduciendo, 1, 2)

        e.estabilidad.evaluar()
        e.estabilidad.cancelar()
        advanceTimeBy(DURACION_ESTABILIDAD_MOSAICO_MS * 2)

        assertNull(e.maxEstable)
    }

    @Test
    fun trasOtroIntentMiraElGestorNuevo() = runTest {
        val e = Escenario(backgroundScope, cantidad = 2)
        e.estabilidad.evaluar()
        e.gestor = crearGestor(3)
        e.poner(EstadoRecuadro.Reproduciendo, 1, 2, 3)

        e.estabilidad.evaluar()
        advanceTimeBy(DURACION_ESTABILIDAD_MOSAICO_MS)
        runCurrent()

        assertEquals(3, e.maxEstable)
    }

    private companion object {
        const val MITAD_MS = DURACION_ESTABILIDAD_MOSAICO_MS / 2

        fun crearGestor(cantidad: Int) = GestorMosaico(
            (1..cantidad).map { CanalMosaico(login = "canal_$it", nombreVisible = "Canal $it") },
        )
    }
}
