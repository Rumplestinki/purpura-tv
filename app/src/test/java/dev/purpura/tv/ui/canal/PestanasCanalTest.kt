package dev.purpura.tv.ui.canal

import org.junit.Assert.assertEquals
import org.junit.Test

class PestanasCanalTest {

    @Test
    fun proximosSinListaVuelveAVideos() {
        assertEquals(PestanaCanal.Videos, pestanaVisible(PestanaCanal.Proximos, mostrarProximos = false))
    }

    @Test
    fun conListaSeQuedaEnProximos() {
        assertEquals(PestanaCanal.Proximos, pestanaVisible(PestanaCanal.Proximos, mostrarProximos = true))
    }

    @Test
    fun lasDemasPestanasNoCambian() {
        listOf(PestanaCanal.Videos, PestanaCanal.Clips, PestanaCanal.AcercaDe).forEach { pestana ->
            assertEquals(pestana, pestanaVisible(pestana, mostrarProximos = false))
            assertEquals(pestana, pestanaVisible(pestana, mostrarProximos = true))
        }
    }
}
