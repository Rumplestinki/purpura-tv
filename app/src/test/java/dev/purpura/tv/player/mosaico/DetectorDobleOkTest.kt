package dev.purpura.tv.player.mosaico

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectorDobleOkTest {

    @Test
    fun elPrimerOkNuncaEsDoble() {
        assertFalse(DetectorDobleOk().registrar("a", 1_000L))
    }

    @Test
    fun segundoOkEnElMismoRecuadroDentroDeLaVentanaEsDoble() {
        val detector = DetectorDobleOk()
        detector.registrar("a", 1_000L)

        assertTrue(detector.registrar("a", 1_499L))
    }

    @Test
    fun segundoOkFueraDeLaVentanaCuentaComoPrimero() {
        val detector = DetectorDobleOk()
        detector.registrar("a", 1_000L)

        assertFalse(detector.registrar("a", 1_500L))
        // El que llegó tarde es ahora el primero de un nuevo par
        assertTrue(detector.registrar("a", 1_900L))
    }

    @Test
    fun otroRecuadroEnMedioRompeElDoble() {
        val detector = DetectorDobleOk()
        detector.registrar("a", 1_000L)
        detector.registrar("b", 1_100L)

        assertFalse(detector.registrar("a", 1_200L))
    }

    @Test
    fun tercerOkRapidoNoVuelveAIntercambiar() {
        val detector = DetectorDobleOk()
        detector.registrar("a", 1_000L)
        assertTrue(detector.registrar("a", 1_200L))

        assertFalse(detector.registrar("a", 1_300L))
    }

    @Test
    fun reiniciarOlvidaElOkAnterior() {
        val detector = DetectorDobleOk()
        detector.registrar("a", 1_000L)
        detector.reiniciar()

        assertFalse(detector.registrar("a", 1_100L))
    }
}
