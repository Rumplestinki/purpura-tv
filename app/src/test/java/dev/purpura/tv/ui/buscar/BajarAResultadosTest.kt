package dev.purpura.tv.ui.buscar

import androidx.compose.ui.focus.FocusRequester
import org.junit.Assert.assertEquals
import org.junit.Test

class BajarAResultadosTest {

    @Test
    fun siLaPrimeraTarjetaYaNoExisteBajaALaFila() {
        var bajadas = 0

        // Sin elemento enlazado, como la primera tarjeta cuando la fila está desplazada.
        bajarAResultados(FocusRequester()) { bajadas++ }

        assertEquals(1, bajadas)
    }
}
