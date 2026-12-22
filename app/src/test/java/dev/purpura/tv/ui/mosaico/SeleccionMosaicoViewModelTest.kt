package dev.purpura.tv.ui.mosaico

import dev.purpura.tv.datos.modelo.Directo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeleccionMosaicoViewModelTest {

    private fun directo(id: Int): Directo = Directo(
        login = "canal_$id",
        nombreVisible = "Canal $id",
        titulo = "Directo $id",
        categoria = "Just Chatting",
        espectadores = id * 100,
    )

    @Test
    fun limitaSeleccionAMaximoCuatroYActivaBotonDesdeDos() {
        val directos = (1..5).map(::directo)
        val vm = SeleccionMosaicoViewModel(directos)

        assertEquals(0, vm.estado.value.cantidadSeleccionados)
        assertFalse(vm.estado.value.puedeVerMosaico)

        vm.alternarSeleccion("canal_1")
        assertEquals(1, vm.estado.value.cantidadSeleccionados)
        assertEquals("canal_1", vm.estado.value.loginPrincipal)
        assertFalse(vm.estado.value.puedeVerMosaico)

        vm.alternarSeleccion("canal_2")
        assertEquals(2, vm.estado.value.cantidadSeleccionados)
        assertTrue(vm.estado.value.puedeVerMosaico)

        vm.alternarSeleccion("canal_3")
        vm.alternarSeleccion("canal_4")
        assertEquals(4, vm.estado.value.cantidadSeleccionados)
        assertTrue(vm.estado.value.limiteAlcanzado)

        // Intentar marcar un quinto directo se ignora
        vm.alternarSeleccion("canal_5")
        assertEquals(4, vm.estado.value.cantidadSeleccionados)
        assertEquals(
            listOf("canal_1", "canal_2", "canal_3", "canal_4"),
            vm.estado.value.loginsSeleccionados,
        )
        assertNull(vm.estado.value.posicionSeleccion("canal_5"))
    }

    @Test
    fun desmarcarPrincipalReasignaPrincipalAlSiguienteMarcado() {
        val directos = (1..3).map(::directo)
        val vm = SeleccionMosaicoViewModel(directos)

        vm.alternarSeleccion("canal_2")
        vm.alternarSeleccion("canal_3")
        vm.alternarSeleccion("canal_1")

        assertEquals("canal_2", vm.estado.value.loginPrincipal)
        assertEquals(1, vm.estado.value.posicionSeleccion("canal_2"))
        assertEquals(2, vm.estado.value.posicionSeleccion("canal_3"))
        assertEquals(3, vm.estado.value.posicionSeleccion("canal_1"))

        // Desmarcar el principal -> canal_3 pasa a ser el nuevo principal
        vm.alternarSeleccion("canal_2")
        assertEquals("canal_3", vm.estado.value.loginPrincipal)
        assertNull(vm.estado.value.posicionSeleccion("canal_2"))
        assertEquals(1, vm.estado.value.posicionSeleccion("canal_3"))
        assertEquals(2, vm.estado.value.posicionSeleccion("canal_1"))
        assertTrue(vm.estado.value.puedeVerMosaico)

        // Desmarcar canal_3 -> queda solo canal_1 (principal, botón deshabilitado)
        vm.alternarSeleccion("canal_3")
        assertEquals("canal_1", vm.estado.value.loginPrincipal)
        assertFalse(vm.estado.value.puedeVerMosaico)

        // Desmarcar el último -> sin principal
        vm.alternarSeleccion("canal_1")
        assertNull(vm.estado.value.loginPrincipal)
        assertEquals(0, vm.estado.value.cantidadSeleccionados)
    }

    @Test
    fun canalesSeleccionadosConservanOrdenYActualizarDirectosLimpiaAusentes() {
        val directos = (1..3).map(::directo)
        val vm = SeleccionMosaicoViewModel(directos)

        vm.alternarSeleccion("canal_3")
        vm.alternarSeleccion("canal_1")
        assertEquals(listOf("canal_3", "canal_1"), vm.estado.value.canalesSeleccionados().map { it.login })

        // canal_3 sale de la lista en vivo -> canal_1 queda como principal
        vm.actualizarDirectos(listOf(directo(1), directo(2)))
        assertEquals(listOf("canal_1"), vm.estado.value.loginsSeleccionados)
        assertEquals("canal_1", vm.estado.value.loginPrincipal)
        assertFalse(vm.estado.value.puedeVerMosaico)
    }

    @Test
    fun recomendacionMenorACuatroMuestraAvisoPeroNoBloqueaMarcarMas() {
        val directos = (1..4).map(::directo)
        val vm = SeleccionMosaicoViewModel(directos)

        // Con 4 recomendados no sale aviso
        assertEquals(4, vm.estado.value.maxRecomendado)
        assertFalse(vm.estado.value.mostrarAvisoCapacidad)
        assertFalse(vm.estado.value.superaRecomendacion)

        // Con 2 recomendados muestra aviso informativo
        vm.actualizarMaxRecomendado(2)
        assertEquals(2, vm.estado.value.maxRecomendado)
        assertTrue(vm.estado.value.mostrarAvisoCapacidad)
        assertFalse(vm.estado.value.superaRecomendacion)

        vm.alternarSeleccion("canal_1")
        vm.alternarSeleccion("canal_2")
        assertFalse(vm.estado.value.superaRecomendacion)

        // Al marcar un tercero (más que 2), cambia el aviso pero NO bloquea la selección
        vm.alternarSeleccion("canal_3")
        assertEquals(3, vm.estado.value.cantidadSeleccionados)
        assertTrue(vm.estado.value.superaRecomendacion)
        assertTrue(vm.estado.value.puedeVerMosaico)

        // Puede llegar a 4 igualmente
        vm.alternarSeleccion("canal_4")
        assertEquals(4, vm.estado.value.cantidadSeleccionados)
        assertTrue(vm.estado.value.superaRecomendacion)
    }
}
