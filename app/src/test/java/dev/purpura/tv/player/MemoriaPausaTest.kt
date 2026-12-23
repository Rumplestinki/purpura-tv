package dev.purpura.tv.player

import androidx.media3.common.Player
import dev.purpura.tv.player.stream.OrigenStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoriaPausaTest {

    private var origen: OrigenStream = OrigenStream.Vod("1")
    private val memoria = MemoriaPausa { origen }

    private fun pausar(
        motivo: Int = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
        aLaVista: Boolean = true,
    ) = memoria.alCambiar(quiereReproducir = false, motivo = motivo, aLaVista = aLaVista)

    private fun reanudar() = memoria.alCambiar(
        quiereReproducir = true,
        motivo = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
        aLaVista = true,
    )

    @Test
    fun `una grabacion o un clip en pausa vuelven en pausa`() {
        listOf(OrigenStream.Vod("1"), OrigenStream.Clip("c")).forEach {
            origen = it
            pausar()
            assertTrue("$it", memoria.volverEnPausa)
        }
    }

    @Test
    fun `sin pausar o tras reanudar vuelve reproduciendo`() {
        assertFalse(memoria.volverEnPausa)
        pausar()
        reanudar()
        assertFalse(memoria.volverEnPausa)
    }

    @Test
    fun `un directo siempre vuelve reproduciendo`() {
        origen = OrigenStream.Directo("canal")
        pausar()
        assertFalse(memoria.volverEnPausa)
    }

    @Test
    fun `si otra app se queda el sonido tras pulsar Inicio no cuenta como pausa`() {
        pausar(motivo = Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS, aLaVista = false)
        assertFalse(memoria.volverEnPausa)
    }

    @Test
    fun `perder el sonido con el video a la vista lo deja en pausa y asi vuelve`() {
        pausar(motivo = Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS, aLaVista = true)
        assertTrue(memoria.volverEnPausa)
    }

    @Test
    fun `una pausa pedida con el asistente encima cuenta`() {
        pausar(motivo = Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE, aLaVista = false)
        assertTrue(memoria.volverEnPausa)
    }

    @Test
    fun `abrir otro video o reintentar olvida la pausa`() {
        pausar()
        memoria.olvidar()
        assertFalse(memoria.volverEnPausa)
    }

    @Test
    fun `si el sistema cierra la app se recupera la pausa guardada`() {
        memoria.restaurar(enPausa = true)
        assertTrue(memoria.volverEnPausa)
    }
}
