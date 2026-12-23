package dev.purpura.tv.ui

import androidx.compose.runtime.saveable.SaverScope
import dev.purpura.tv.ui.navegacion.Destino
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SaverDestinoTest {

    @Test
    fun cadaSeccionSeRecuperaTalCual() {
        Destino.entries.forEach { destino ->
            val guardado = with(SaverDestino) { SaverScope { true }.save(destino) }

            assertEquals(destino, SaverDestino.restore(guardado!!))
        }
    }

    @Test
    fun unaSeccionQueYaNoExisteNoSeRecupera() {
        assertNull(SaverDestino.restore("SeccionAntigua"))
    }
}
