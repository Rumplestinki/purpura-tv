package dev.purpura.tv.ui.inicio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocoInicioTest {

    @Test
    fun `al quitar la primera tarjeta el foco pasa a la siguiente`() {
        val destino = calcularFocoTrasQuitar(
            idsActuales = listOf("a", "b", "c"),
            idEliminado = "a",
        )
        assertEquals(DestinoFocoTrasQuitar.Tarjeta("b"), destino)
    }

    @Test
    fun `al quitar una tarjeta del medio el foco pasa a la vecina derecha`() {
        val destino = calcularFocoTrasQuitar(
            idsActuales = listOf("a", "b", "c"),
            idEliminado = "b",
        )
        assertEquals(DestinoFocoTrasQuitar.Tarjeta("c"), destino)
    }

    @Test
    fun `al quitar la ultima tarjeta el foco pasa a la anterior`() {
        val destino = calcularFocoTrasQuitar(
            idsActuales = listOf("a", "b", "c"),
            idEliminado = "c",
        )
        assertEquals(DestinoFocoTrasQuitar.Tarjeta("b"), destino)
    }

    @Test
    fun `al quitar la unica tarjeta el foco pasa al estado vacio`() {
        val destino = calcularFocoTrasQuitar(
            idsActuales = listOf("a"),
            idEliminado = "a",
        )
        assertEquals(DestinoFocoTrasQuitar.EstadoVacio, destino)
    }

    @Test
    fun `al volver del reproductor mantiene foco en vod reordenado o cae al primero`() {
        assertEquals(
            "b",
            calcularIdFocoAlVolver(
                idsActuales = listOf("b", "a", "c"),
                idVodAbierto = "b",
                ultimoIdEnfocado = "b",
            ),
        )
        assertEquals(
            "a",
            calcularIdFocoAlVolver(
                idsActuales = listOf("a", "c"),
                idVodAbierto = "b",
                ultimoIdEnfocado = "b",
            ),
        )
        assertNull(
            calcularIdFocoAlVolver(
                idsActuales = emptyList(),
                idVodAbierto = "b",
                ultimoIdEnfocado = "b",
            ),
        )
    }

    @Test
    fun `guardia dialogo ignora keyUp de confirmacion sin keyDown previo`() {
        val guardia = GuardiaConfirmacionDialogo()

        assertTrue(
            guardia.procesarEvento(
                esTeclaConfirmacion = true,
                tipo = TipoEventoTecla.UP,
            ),
        )
    }

    @Test
    fun `guardia dialogo ignora keyDown repetido y el keyUp que le sigue`() {
        val guardia = GuardiaConfirmacionDialogo()

        assertTrue(
            guardia.procesarEvento(
                esTeclaConfirmacion = true,
                tipo = TipoEventoTecla.DOWN,
                repeatCount = 1,
            ),
        )
        assertTrue(
            guardia.procesarEvento(
                esTeclaConfirmacion = true,
                tipo = TipoEventoTecla.DOWN,
                repeatCount = 4,
            ),
        )
        assertTrue(
            guardia.procesarEvento(
                esTeclaConfirmacion = true,
                tipo = TipoEventoTecla.UP,
            ),
        )
    }

    @Test
    fun `guardia dialogo permite confirmacion tras keyDown nuevo con repeatCount cero`() {
        val guardia = GuardiaConfirmacionDialogo()

        // Primero ignora el release de la pulsacion larga que abrio el dialogo
        assertTrue(guardia.procesarEvento(true, TipoEventoTecla.UP))

        // Luego una pulsacion nueva habilita el keyUp siguiente
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.DOWN, repeatCount = 0))
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.UP))

        // Un keyUp suelto posterior sin nuevo keyDown vuelve a ignorarse
        assertTrue(guardia.procesarEvento(true, TipoEventoTecla.UP))
    }

    @Test
    fun `guardia dialogo no altera estado con otras teclas ni otros tipos de evento`() {
        val guardia = GuardiaConfirmacionDialogo()

        // Otra tecla (p. ej. DPAD_DOWN o Menu) no consume ni habilita confirmacion
        assertFalse(guardia.procesarEvento(false, TipoEventoTecla.DOWN, repeatCount = 0))
        assertFalse(guardia.procesarEvento(false, TipoEventoTecla.UP))
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.OTRO))
        assertTrue(guardia.procesarEvento(true, TipoEventoTecla.UP))

        // Tras keyDown valido, otra tecla u otro evento no borra la pulsacion activa
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.DOWN, repeatCount = 0))
        assertFalse(guardia.procesarEvento(false, TipoEventoTecla.DOWN, repeatCount = 0))
        assertFalse(guardia.procesarEvento(false, TipoEventoTecla.UP))
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.OTRO))
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.UP))
    }

    @Test
    fun `guardia dialogo permite flujo normal cuando se abre con tecla menu`() {
        val guardia = GuardiaConfirmacionDialogo()

        // Se abre con Menu (no confirmacion); usuario pulsa OK nuevo para confirmar
        assertFalse(guardia.procesarEvento(false, TipoEventoTecla.UP))
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.DOWN, repeatCount = 0))
        assertFalse(guardia.procesarEvento(true, TipoEventoTecla.UP))
    }
}
