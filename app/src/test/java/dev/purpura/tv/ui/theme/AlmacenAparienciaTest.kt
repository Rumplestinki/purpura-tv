package dev.purpura.tv.ui.theme

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlmacenAparienciaTest {

    @Test
    fun guardaYLeeAmbasPreferencias() {
        val persistencia = PersistenciaAparienciaMemoria()
        val almacenEscritura = AlmacenApariencia(persistencia)

        assertEquals(AcentoApp.VIOLETA, almacenEscritura.apariencia.value.acento)
        assertTrue(almacenEscritura.apariencia.value.fondoNegroOled)

        almacenEscritura.guardarAcento(AcentoApp.TURQUESA)
        almacenEscritura.guardarFondoNegroOled(false)

        val almacenLectura = AlmacenApariencia(persistencia)
        assertEquals(AcentoApp.TURQUESA, almacenLectura.apariencia.value.acento)
        assertFalse(almacenLectura.apariencia.value.fondoNegroOled)
    }

    @Test
    fun valorDesconocidoEnPersistenciaSeLeeComoVioleta() {
        val persistencia = PersistenciaAparienciaMemoria(
            acentoGuardado = "color_desconocido",
            fondoNegroOledGuardado = false,
        )
        val almacen = AlmacenApariencia(persistencia)

        assertEquals(AcentoApp.VIOLETA, almacen.apariencia.value.acento)
        assertFalse(almacen.apariencia.value.fondoNegroOled)
    }

    @Test
    fun stateFlowEmiteCambiosAlGuardar() = runBlocking {
        withTimeout(5_000L) {
            val almacen = AlmacenApariencia(PersistenciaAparienciaMemoria())
            val emitidos = mutableListOf<EstadoApariencia>()
            val colector = launch(start = CoroutineStart.UNDISPATCHED) {
                almacen.apariencia.collect { emitidos.add(it) }
            }

            try {
                almacen.guardarAcento(AcentoApp.NARANJA)
                yield()
                almacen.guardarFondoNegroOled(false)
                yield()

                assertEquals(
                    listOf(
                        EstadoApariencia(acento = AcentoApp.VIOLETA, fondoNegroOled = true),
                        EstadoApariencia(acento = AcentoApp.NARANJA, fondoNegroOled = true),
                        EstadoApariencia(acento = AcentoApp.NARANJA, fondoNegroOled = false),
                    ),
                    emitidos,
                )
            } finally {
                colector.cancel()
            }
        }
    }

    private class PersistenciaAparienciaMemoria(
        private var acentoGuardado: String? = null,
        private var fondoNegroOledGuardado: Boolean = true,
    ) : PersistenciaApariencia {
        override fun leerAcento(): String? = acentoGuardado
        override fun escribirAcento(valor: String) {
            acentoGuardado = valor
        }

        override fun leerFondoNegroOled(): Boolean = fondoNegroOledGuardado
        override fun escribirFondoNegroOled(activado: Boolean) {
            fondoNegroOledGuardado = activado
        }
    }
}
