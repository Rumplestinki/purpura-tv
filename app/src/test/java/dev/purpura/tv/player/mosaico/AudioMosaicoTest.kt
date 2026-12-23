package dev.purpura.tv.player.mosaico

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMosaicoTest {

    private fun gestorCon(cantidad: Int) = GestorMosaico(
        (1..cantidad).map { CanalMosaico(login = "canal_$it", nombreVisible = "Canal $it") },
    )

    private fun turnosDe(gestor: GestorMosaico) =
        ordenarTurnosAudio(gestor.estado.value.todosLosRecuadros)

    @Test
    fun todosSueltanElFocoAntesDeQueLoPidaElQueTieneSonido() {
        val gestor = gestorCon(4)
        assertEquals(listOf("canal_2", "canal_3", "canal_4", "canal_1"), turnosDe(gestor).map { it.login })

        gestor.darSonido("canal_3")

        val turnos = turnosDe(gestor)
        assertEquals(listOf("canal_1", "canal_2", "canal_4", "canal_3"), turnos.map { it.login })
        assertEquals(listOf(false, false, false, true), turnos.map { it.manejaFoco })
        assertEquals(listOf(0f, 0f, 0f, 1f), turnos.map { it.volumen })
    }

    @Test
    fun conElMosaicoEnSilencioNadiePideElFoco() {
        val gestor = gestorCon(3)
        gestor.alternarSonido("canal_1")

        val turnos = turnosDe(gestor)

        assertEquals(3, turnos.size)
        assertTrue(turnos.none { it.manejaFoco })
        assertTrue(turnos.all { it.volumen == 0f })
    }
}
