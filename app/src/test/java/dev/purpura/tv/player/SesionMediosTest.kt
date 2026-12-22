package dev.purpura.tv.player

import androidx.media3.common.Player
import dev.purpura.tv.player.stream.OrigenStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SesionMediosTest {
    private val prohibidos = intArrayOf(
        Player.COMMAND_SET_SPEED_AND_PITCH,
        Player.COMMAND_SET_VOLUME,
        Player.COMMAND_SET_DEVICE_VOLUME,
        Player.COMMAND_ADJUST_DEVICE_VOLUME,
        Player.COMMAND_SET_VIDEO_SURFACE,
        Player.COMMAND_SET_MEDIA_ITEM,
        Player.COMMAND_CHANGE_MEDIA_ITEMS,
        Player.COMMAND_SEEK_TO_NEXT,
        Player.COMMAND_SEEK_TO_PREVIOUS,
        Player.COMMAND_SEEK_TO_MEDIA_ITEM,
        Player.COMMAND_SET_PLAYLIST_METADATA,
        Player.COMMAND_SET_SHUFFLE_MODE,
        Player.COMMAND_SET_REPEAT_MODE,
        Player.COMMAND_PREPARE,
        Player.COMMAND_STOP,
        Player.COMMAND_RELEASE,
    )

    @Test
    fun `un VOD permite reproducir pausar buscar y saltos`() {
        val mandos = codigosMandosPermitidos(OrigenStream.Vod("1"))
        assertTrue(mandos.contains(Player.COMMAND_PLAY_PAUSE))
        assertTrue(mandos.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
        assertTrue(mandos.contains(Player.COMMAND_SEEK_BACK))
        assertTrue(mandos.contains(Player.COMMAND_SEEK_FORWARD))
    }

    @Test
    fun `un clip permite lo mismo que un VOD`() {
        assertEquals(codigosMandosPermitidos(OrigenStream.Vod("1")), codigosMandosPermitidos(OrigenStream.Clip("1")))
    }

    @Test
    fun `un directo solo permite reproducir y pausar`() {
        val mandos = codigosMandosPermitidos(OrigenStream.Directo("canal"))
        assertTrue(mandos.contains(Player.COMMAND_PLAY_PAUSE))
        assertFalse(mandos.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
        assertFalse(mandos.contains(Player.COMMAND_SEEK_BACK))
        assertFalse(mandos.contains(Player.COMMAND_SEEK_FORWARD))
    }

    @Test
    fun `nunca se permite cambiar contenido velocidad volumen ni superficie`() {
        listOf(OrigenStream.Directo("c"), OrigenStream.Vod("1"), OrigenStream.Clip("1")).forEach { origen ->
            val mandos = codigosMandosPermitidos(origen)
            prohibidos.forEach { assertFalse("$origen permite $it", mandos.contains(it)) }
        }
    }

    @Test
    fun `los metadatos llevan titulo y canal y ninguna imagen`() {
        val meta = metadatosSesion("Mi video", "canal")
        assertEquals("Mi video", meta.title.toString())
        assertEquals("canal", meta.artist.toString())
        assertNull(meta.artworkUri)
        assertNull(meta.artworkData)
    }

    @Test
    fun `los metadatos omiten los textos vacios`() {
        val meta = metadatosSesion(" ", "")
        assertNull(meta.title)
        assertNull(meta.artist)
    }
}
