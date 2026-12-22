package dev.purpura.tv.ui.reproductor

import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IndicadorPausaDirectoTest {
    private fun decidir(
        esDirecto: Boolean = true,
        reproduciendoEstado: Boolean = true,
        playbackState: Int = Player.STATE_READY,
        playWhenReady: Boolean = false,
        suppressionReason: Int = Player.PLAYBACK_SUPPRESSION_REASON_NONE,
        capaVisible: Boolean = false,
        listaCalidadAbierta: Boolean = false,
    ) = debeMostrarPausaDirecto(
        esDirecto, reproduciendoEstado, playbackState, playWhenReady,
        suppressionReason, capaVisible, listaCalidadAbierta,
    )

    @Test
    fun `se muestra con el directo listo y en pausa`() = assertTrue(decidir())

    @Test
    fun `no se muestra en VOD ni clip`() = assertFalse(decidir(esDirecto = false))

    @Test
    fun `no se muestra mientras carga`() {
        assertFalse(decidir(reproduciendoEstado = false))
        assertFalse(decidir(playbackState = Player.STATE_IDLE))
    }

    @Test
    fun `no se muestra con el buffer ni al cambiar de calidad`() {
        assertFalse(decidir(playbackState = Player.STATE_BUFFERING))
        assertFalse(decidir(listaCalidadAbierta = true))
    }

    @Test
    fun `no se muestra tras un error`() {
        assertFalse(decidir(reproduciendoEstado = false, playbackState = Player.STATE_IDLE))
    }

    @Test
    fun `no se muestra con solo audio sonando`() {
        assertFalse(decidir(playWhenReady = true, playbackState = Player.STATE_READY))
    }

    @Test
    fun `no se muestra en una interrupcion corta gestionada por ExoPlayer`() {
        assertFalse(decidir(suppressionReason = Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS))
    }

    @Test
    fun `no se muestra con la capa de controles visible`() = assertFalse(decidir(capaVisible = true))

    @Test
    fun `no se muestra al terminar`() = assertFalse(decidir(playbackState = Player.STATE_ENDED))
}
