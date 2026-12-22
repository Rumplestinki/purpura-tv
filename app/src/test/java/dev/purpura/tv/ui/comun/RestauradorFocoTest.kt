package dev.purpura.tv.ui.comun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RestauradorFocoTest {

    private val filaUno = FilaRestaurable(id = "uno", orden = 0, claves = listOf("a", "b", "c"))
    private val filaDos = FilaRestaurable(id = "dos", orden = 1, claves = listOf("x", "y", "z"))

    private fun guardada(fila: String, clave: String, indice: Int, seccion: String = "inicio") =
        UbicacionFoco(seccion = seccion, fila = fila, clave = clave, indice = indice)

    @Test
    fun `misma tarjeta de la segunda fila vuelve a esa tarjeta y no a la primera`() {
        val objetivo = decidirFoco(guardada("dos", "y", 1), "inicio", listOf(filaUno, filaDos))

        assertEquals(ObjetivoFoco(fila = "dos", clave = "y"), objetivo)
    }

    @Test
    fun `tarjeta desaparecida va a la mas cercana de su misma fila`() {
        val filaDosSinY = filaDos.copy(claves = listOf("x", "z"))

        val objetivo = decidirFoco(guardada("dos", "y", 1), "inicio", listOf(filaUno, filaDosSinY))

        assertEquals(ObjetivoFoco(fila = "dos", clave = "z"), objetivo)
    }

    @Test
    fun `tarjeta desaparecida al final de la fila va a la ultima que queda`() {
        val filaDosCorta = filaDos.copy(claves = listOf("x", "y"))

        val objetivo = decidirFoco(guardada("dos", "z", 2), "inicio", listOf(filaUno, filaDosCorta))

        assertEquals(ObjetivoFoco(fila = "dos", clave = "y"), objetivo)
    }

    @Test
    fun `fila desaparecida va a la primera tarjeta de la primera fila`() {
        val objetivo = decidirFoco(guardada("dos", "y", 1), "inicio", listOf(filaUno))

        assertEquals(ObjetivoFoco(fila = "uno", clave = "a"), objetivo)
    }

    @Test
    fun `fila que queda vacia se trata como fila desaparecida`() {
        val filaDosVacia = filaDos.copy(claves = emptyList())

        val objetivo = decidirFoco(guardada("dos", "y", 1), "inicio", listOf(filaDosVacia, filaUno))

        assertEquals(ObjetivoFoco(fila = "uno", clave = "a"), objetivo)
    }

    @Test
    fun `la primera fila se decide por orden y no por el orden de registro`() {
        val objetivo = decidirFoco(guardada("otra", "q", 0), "inicio", listOf(filaDos, filaUno))

        assertEquals(ObjetivoFoco(fila = "uno", clave = "a"), objetivo)
    }

    @Test
    fun `sin nada guardado no decide y deja el foco inicial`() {
        assertNull(decidirFoco(null, "inicio", listOf(filaUno, filaDos)))
    }

    @Test
    fun `un foco guardado en otra seccion no se aplica`() {
        val objetivo = decidirFoco(
            guardada("dos", "y", 1, seccion = "explorar"),
            "inicio",
            listOf(filaUno, filaDos),
        )

        assertNull(objetivo)
    }

    @Test
    fun `sin filas registradas no decide`() {
        assertNull(decidirFoco(guardada("uno", "a", 0), "inicio", emptyList()))
    }

    @Test
    fun `el restaurador sin filas ni foco guardado devuelve falso`() {
        val restaurador = RestauradorFoco()
        restaurador.seccion = "inicio"

        assertEquals(false, restaurador.restaurar())
    }

    @Test
    fun `el restaurador ignora lo guardado en otra seccion`() {
        val restaurador = RestauradorFoco()
        restaurador.seccion = "inicio"
        restaurador.registrarFila("uno", 0, { listOf("a", "b") }, { null })
        restaurador.recordar("uno", "b", 1)
        restaurador.seccion = "explorar"

        assertEquals(false, restaurador.restaurar())
    }
}
