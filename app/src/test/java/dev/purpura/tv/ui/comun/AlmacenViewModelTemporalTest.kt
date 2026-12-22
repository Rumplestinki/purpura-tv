package dev.purpura.tv.ui.comun

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AlmacenViewModelTemporalTest {

    private class VmFalso : ViewModel() {
        var limpiado = false
            private set

        override fun onCleared() {
            limpiado = true
        }
    }

    private val factory = viewModelFactory { initializer { VmFalso() } }

    private fun AlmacenViewModelTemporal.obtener() =
        ViewModelProvider.create(this, factory)["canal", VmFalso::class]

    @Test
    fun conservaElViewModelMientrasNoSeLimpia() {
        val almacen = AlmacenViewModelTemporal()

        val primero = almacen.obtener()

        assertSame(primero, almacen.obtener())
        assertFalse(primero.limpiado)
    }

    @Test
    fun limpiarDestruyeLosViewModelsYElSiguienteEsNuevo() {
        val almacen = AlmacenViewModelTemporal()
        val primero = almacen.obtener()

        almacen.limpiar()

        assertTrue(primero.limpiado)
        assertNotSame(primero, almacen.obtener())
    }

    @Test
    fun almacenesDistintosNoComparten() {
        val a = AlmacenViewModelTemporal().obtener()
        val b = AlmacenViewModelTemporal().obtener()

        assertNotSame(a, b)
    }
}
