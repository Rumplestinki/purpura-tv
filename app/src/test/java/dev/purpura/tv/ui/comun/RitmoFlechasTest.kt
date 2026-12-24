package dev.purpura.tv.ui.comun

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RitmoFlechasTest {

    private val arriba = KeyEvent.KEYCODE_DPAD_UP
    private val abajo = KeyEvent.KEYCODE_DPAD_DOWN

    private fun RitmoFlechas.pasan(tecla: Int, cada: Long, cuantas: Int): List<Int> =
        (0 until cuantas).filter { i ->
            !debeConsumir(tecla, esDown = true, repeatCount = i, eventTimeMs = 1_000L + i * cada)
        }

    @Test
    fun `la primera pulsacion siempre pasa`() {
        val ritmo = RitmoFlechas()
        assertFalse(ritmo.debeConsumir(arriba, true, 0, 1_000L))
        // Aunque sea inmediatamente después de otra.
        assertFalse(ritmo.debeConsumir(arriba, true, 0, 1_010L))
    }

    @Test
    fun `a 50 ms pasa mas o menos una de cada tres`() {
        val pasan = RitmoFlechas().pasan(arriba, cada = 50, cuantas = 31)
        assertEquals(listOf(0, 3, 6, 9, 12, 15, 18, 21, 24, 27, 30), pasan)
    }

    @Test
    fun `a 130 ms pasan todas`() {
        val pasan = RitmoFlechas().pasan(arriba, cada = 130, cuantas = 20)
        assertEquals((0 until 20).toList(), pasan)
    }

    @Test
    fun `justo a 120 ms pasa y a 119 se consume`() {
        val ritmo = RitmoFlechas()
        assertFalse(ritmo.debeConsumir(arriba, true, 0, 1_000L))
        assertTrue(ritmo.debeConsumir(arriba, true, 1, 1_119L))
        assertFalse(ritmo.debeConsumir(arriba, true, 2, 1_120L))
    }

    @Test
    fun `cambiar de flecha a mitad respeta la ultima que paso`() {
        val ritmo = RitmoFlechas()
        assertFalse(ritmo.debeConsumir(arriba, true, 0, 1_000L))
        assertTrue(ritmo.debeConsumir(abajo, true, 1, 1_050L))
        assertFalse(ritmo.debeConsumir(abajo, true, 2, 1_130L))
    }

    @Test
    fun `soltar la tecla nunca se consume`() {
        val ritmo = RitmoFlechas()
        assertFalse(ritmo.debeConsumir(arriba, true, 0, 1_000L))
        assertFalse(ritmo.debeConsumir(arriba, esDown = false, repeatCount = 0, eventTimeMs = 1_010L))
    }

    @Test
    fun `las teclas que no son flechas pasan siempre y no marcan el ritmo`() {
        val ritmo = RitmoFlechas()
        val otras = listOf(
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        )
        otras.forEach { tecla ->
            assertFalse(ritmo.debeConsumir(tecla, true, 0, 1_000L))
            assertFalse(ritmo.debeConsumir(tecla, true, 5, 1_010L))
        }
        // Una repetición de flecha justo después de OK no queda frenada por OK.
        assertFalse(ritmo.debeConsumir(arriba, true, 1, 1_020L))
    }
}
