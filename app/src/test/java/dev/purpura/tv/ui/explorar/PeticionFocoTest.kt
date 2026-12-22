package dev.purpura.tv.ui.explorar

import org.junit.Assert.assertEquals
import org.junit.Test

class PeticionFocoTest {

    private fun decidir(
        anterior: String?,
        nueva: String,
        enMenu: Boolean = false,
        restaurando: Boolean = false,
    ) = decidirPeticionFocoAlCambiarEstado(anterior, nueva, enMenu, restaurando)

    @Test
    fun errorACargandoPideFocoAlInstanteParaQueNoSalteAlMenu() {
        assertEquals(PeticionFoco.AL_INSTANTE, decidir("error", "cargando"))
    }

    @Test
    fun cargandoAListoPideFocoTrasUnFotograma() {
        assertEquals(PeticionFoco.TRAS_UN_FOTOGRAMA, decidir("cargando", "listo"))
        assertEquals(PeticionFoco.TRAS_UN_FOTOGRAMA, decidir("cargando", "listo_vacio"))
    }

    @Test
    fun cargandoAErrorPideFocoTrasUnFotograma() {
        assertEquals(PeticionFoco.TRAS_UN_FOTOGRAMA, decidir("cargando", "error"))
    }

    @Test
    fun primeraComposicionNoPideFoco() {
        assertEquals(PeticionFoco.NINGUNA, decidir(null, "cargando"))
        assertEquals(PeticionFoco.NINGUNA, decidir(null, "listo"))
    }

    @Test
    fun sinCambioDeEstadoNoPideFoco() {
        assertEquals(PeticionFoco.NINGUNA, decidir("listo", "listo"))
    }

    @Test
    fun conElFocoEnElMenuNuncaLoToca() {
        assertEquals(PeticionFoco.NINGUNA, decidir("error", "cargando", enMenu = true))
        assertEquals(PeticionFoco.NINGUNA, decidir("cargando", "listo", enMenu = true))
        assertEquals(PeticionFoco.NINGUNA, decidir("cargando", "error", enMenu = true))
    }

    @Test
    fun mientrasSeRestauraElFocoDeUnaCategoriaNoLoToca() {
        assertEquals(PeticionFoco.NINGUNA, decidir("cargando", "listo", restaurando = true))
    }
}
