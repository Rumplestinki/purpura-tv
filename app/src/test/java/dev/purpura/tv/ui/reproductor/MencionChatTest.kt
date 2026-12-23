package dev.purpura.tv.ui.reproductor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import dev.purpura.tv.ui.theme.AcentoApp
import dev.purpura.tv.ui.theme.calcularPaletaApariencia
import dev.purpura.tv.ui.theme.contrasteWcag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MencionChatTest {

    @Test
    fun textoCumpleContraste45ConLosSeisAcentosYLosFondos() {
        for (fondoOled in listOf(true, false)) {
            for (acento in AcentoApp.entries) {
                val paleta = calcularPaletaApariencia(acento, fondoOled)
                for (base in listOf(FondoLadoALado, paleta.fondo, paleta.superficie)) {
                    val fondo = fondoMencion(base, paleta.acento)
                    val contraste = contrasteWcag(ColorMensajeTexto, fondo)
                    assertTrue("$acento oled=$fondoOled contraste=$contraste", contraste >= 4.5)
                }
            }
        }
    }

    @Test
    fun superpuestoAclaraLaBarraYAlLadoLaDejaIgual() {
        val acento = AcentoApp.VIOLETA.color
        assertEquals(acento, colorBarraMencion(acento, conSombra = false))
        assertNotEquals(acento, colorBarraMencion(acento, conSombra = true))
    }

    @Test
    fun elLectorEmpiezaPorTeMencionan() {
        val leido = textoLectorMencion("Te mencionan. ", AnnotatedString("Ana: hola"))
        assertEquals("Te mencionan. Ana: hola", leido.text)
    }

    @Test
    fun fondoMencionEsOpacoYDistintoDelBase() {
        val f = fondoMencion(Color(0xFF0E0E10), Color(0xFF9146FF))
        assertEquals(1f, f.alpha, 0f)
        assertNotEquals(Color(0xFF0E0E10), f)
    }
}
