package dev.purpura.tv.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColoresTest {

    @Test
    fun paletaPorDefectoConservaExactamenteLosColoresActuales() {
        val paleta = calcularPaletaApariencia(
            acento = AcentoApp.VIOLETA,
            fondoNegroOled = true,
        )

        assertEquals(Color(0xFF9146FF), paleta.acento)
        assertEquals(Color(0xFFA970FF), paleta.acentoClaro)
        assertEquals(Color.White, paleta.textoSobreAcento)
        assertEquals(Color(0xFF000000), paleta.fondo)
        assertEquals(Color(0xFF121212), paleta.superficie)
        assertEquals(Color(0xFFF5F5F7), paleta.textoClaro)
        assertEquals(Color(0xFFB3B3BD), paleta.textoSecundario)
        assertEquals(Color(0xFFFFFFFF), paleta.bordeFoco)

        assertEquals(Color(0xFF000000), PurpuraColorScheme.background)
        assertEquals(Color(0xFF000000), PurpuraColorScheme.surface)
        assertEquals(Color(0xFF121212), PurpuraColorScheme.surfaceVariant)
        assertEquals(Color(0xFF9146FF), PurpuraColorScheme.primary)
        assertEquals(Color.White, PurpuraColorScheme.onPrimary)
        assertEquals(Color(0xFFA970FF), PurpuraColorScheme.secondary)
        assertEquals(Color(0xFF000000), PurpuraColorScheme.onSecondary)
    }

    @Test
    fun valorGuardadoDesconocidoDevuelveVioleta() {
        assertEquals(AcentoApp.VIOLETA, AcentoApp.desdeValor(null))
        assertEquals(AcentoApp.VIOLETA, AcentoApp.desdeValor(""))
        assertEquals(AcentoApp.VIOLETA, AcentoApp.desdeValor("amarillo_inexistente"))
        AcentoApp.entries.forEach { acento ->
            assertEquals(acento, AcentoApp.desdeValor(acento.valorPreferencia))
        }
    }

    @Test
    fun textoSobreCadaAcentoCumpleContrasteWcagMinimo4y5() {
        AcentoApp.entries.forEach { acento ->
            val paleta = calcularPaletaApariencia(acento = acento, fondoNegroOled = true)
            val contraste = contrasteWcag(paleta.textoSobreAcento, paleta.acento)
            assertTrue(
                "Contraste insuficiente para ${acento.name}: $contraste",
                contraste >= 4.5,
            )
        }

        assertEquals(Color.White, elegirTextoSobreAcento(AcentoApp.VIOLETA.color))
        assertEquals(Color.Black, elegirTextoSobreAcento(AcentoApp.AZUL.color))
        assertEquals(Color.Black, elegirTextoSobreAcento(AcentoApp.TURQUESA.color))
        assertEquals(Color.Black, elegirTextoSobreAcento(AcentoApp.VERDE.color))
        assertEquals(Color.Black, elegirTextoSobreAcento(AcentoApp.NARANJA.color))
        assertEquals(Color.Black, elegirTextoSobreAcento(AcentoApp.ROSA.color))
    }

    @Test
    fun fondoOledActivadoYDesactivadoUsaColoresEsperados() {
        val paletaOled = calcularPaletaApariencia(
            acento = AcentoApp.AZUL,
            fondoNegroOled = true,
        )
        assertEquals(Color(0xFF000000), paletaOled.fondo)
        assertEquals(Color(0xFF121212), paletaOled.superficie)

        val paletaNoOled = calcularPaletaApariencia(
            acento = AcentoApp.AZUL,
            fondoNegroOled = false,
        )
        assertEquals(Color(0xFF0B0B10), paletaNoOled.fondo)
        assertEquals(Color(0xFF191922), paletaNoOled.superficie)

        val esquemaNoOled = crearColorScheme(paletaNoOled)
        assertEquals(Color(0xFF0B0B10), esquemaNoOled.background)
        assertEquals(Color(0xFF0B0B10), esquemaNoOled.surface)
        assertEquals(Color(0xFF191922), esquemaNoOled.surfaceVariant)
    }
}
