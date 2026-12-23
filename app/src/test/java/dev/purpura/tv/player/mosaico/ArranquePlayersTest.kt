package dev.purpura.tv.player.mosaico

import org.junit.Assert.assertEquals
import org.junit.Test

class ArranquePlayersTest {

    private fun gestorCon(vararg logins: String) =
        GestorMosaico(logins.map { CanalMosaico(login = it, nombreVisible = it) })

    private fun GestorMosaico.sinPlayer(vararg conPlayer: String): List<String> =
        recuadrosSinPlayer(estado.value.todosLosRecuadros, conPlayer.toSet()).map { it.login }

    @Test
    fun sinPlayersSeCreanTodos() {
        assertEquals(listOf("a", "b"), gestorCon("a", "b").sinPlayer())
    }

    @Test
    fun elAnadidoDuranteElArranqueNoSeCreaOtraVez() {
        val gestor = gestorCon("a", "b")
        gestor.agregar(CanalMosaico(login = "c", nombreVisible = "C"))

        assertEquals(listOf("a", "b"), gestor.sinPlayer("c"))
    }

    @Test
    fun elQuitadoDuranteElArranqueNoSeCrea() {
        val gestor = gestorCon("a", "b")
        gestor.quitar("a")

        assertEquals(listOf("b"), gestor.sinPlayer())
    }

    @Test
    fun elMismoCanalConOtrasMayusculasOcupaUnSoloRecuadro() {
        assertEquals(listOf("Canal", "b"), gestorCon("Canal", "canal", "b").sinPlayer())
    }
}
