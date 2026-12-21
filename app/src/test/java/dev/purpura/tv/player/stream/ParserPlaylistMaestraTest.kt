package dev.purpura.tv.player.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserPlaylistMaestraTest {

    private fun leerRecurso(ruta: String): String {
        val flujo = requireNotNull(javaClass.classLoader?.getResourceAsStream(ruta)) {
            "No se encontró el fixture: $ruta"
        }
        return flujo.bufferedReader().use { it.readText() }
    }

    @Test
    fun parseaMasterPlaylistDeEjemploConTodasLasVariantes() {
        val playlist = leerRecurso("stream/master_playlist_ejemplo.m3u8")

        val variantes = ParserPlaylistMaestra.parsear(playlist)

        assertEquals(4, variantes.size)

        val fuente = variantes[0]
        assertEquals("1080p60", fuente.nombre)
        assertEquals(1920, fuente.ancho)
        assertEquals(1080, fuente.alto)
        assertEquals(6_583_123, fuente.bitrate)
        assertEquals(60.0, fuente.fps!!, 0.001)
        assertEquals("https://video-weaver.test.hls.ttvnw.net/v1/playlist/1080p60.m3u8", fuente.url)

        val hd60 = variantes[1]
        assertEquals("720p60", hd60.nombre)
        assertEquals(1280, hd60.ancho)
        assertEquals(720, hd60.alto)
        assertEquals(3_245_000, hd60.bitrate)
        assertEquals(60.0, hd60.fps!!, 0.001)
        assertEquals("https://video-weaver.test.hls.ttvnw.net/v1/playlist/720p60.m3u8", hd60.url)

        val hd30 = variantes[2]
        assertEquals("720p", hd30.nombre)
        assertEquals(1280, hd30.ancho)
        assertEquals(720, hd30.alto)
        assertEquals(2_373_000, hd30.bitrate)
        assertEquals(30.0, hd30.fps!!, 0.001)
        assertEquals("https://video-weaver.test.hls.ttvnw.net/v1/playlist/720p.m3u8", hd30.url)
    }

    @Test
    fun reconoceCorrectamenteAudioOnly() {
        val playlist = leerRecurso("stream/master_playlist_ejemplo.m3u8")

        val variantes = ParserPlaylistMaestra.parsear(playlist)
        val soloAudio = variantes.last()

        assertEquals("audio_only", soloAudio.nombre)
        assertNull(soloAudio.ancho)
        assertNull(soloAudio.alto)
        assertEquals(128_000, soloAudio.bitrate)
        assertNull(soloAudio.fps)
        assertEquals("https://video-weaver.test.hls.ttvnw.net/v1/playlist/audio_only.m3u8", soloAudio.url)
    }

    @Test
    fun textoVacioOSinVariantesDevuelveListaVacia() {
        assertTrue(ParserPlaylistMaestra.parsear("").isEmpty())
        assertTrue(ParserPlaylistMaestra.parsear("   \n\t  ").isEmpty())

        val soloCabeceras = """
            #EXTM3U
            #EXT-X-TWITCH-INFO:NODE="video-edge-test"
        """.trimIndent()
        assertTrue(ParserPlaylistMaestra.parsear(soloCabeceras).isEmpty())
    }
}
