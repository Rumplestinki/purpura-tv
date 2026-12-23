package dev.purpura.tv.ui.ajustes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InterruptorGifTest {

    @Test
    fun `desde Android 9 el interruptor sale con el valor guardado`() {
        assertEquals(false, valorInterruptorGif(animados = false, versionSdk = 28))
        assertEquals(true, valorInterruptorGif(animados = true, versionSdk = 34))
    }

    @Test
    fun `antes de Android 9 no sale aunque estuviera activado`() {
        assertNull(valorInterruptorGif(animados = false, versionSdk = 27))
        assertNull(valorInterruptorGif(animados = true, versionSdk = 26))
    }
}
