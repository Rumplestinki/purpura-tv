package dev.purpura.tv.ui.reproductor

import org.junit.Assert.assertEquals
import org.junit.Test

class DecisionTeclaCampoTest {

    @Test
    fun abajoConTextoVaAEnviar() {
        assertEquals(AccionTeclaCampo.IR_A_ENVIAR, decidirTeclaCampo(TeclaPanelEscribir.ABAJO, puedeEnviar = true))
    }

    @Test
    fun abajoSinPoderEnviarSeConsumeSinMoverElFoco() {
        assertEquals(AccionTeclaCampo.CONSUMIR, decidirTeclaCampo(TeclaPanelEscribir.ABAJO, puedeEnviar = false))
    }

    @Test
    fun lasDemasTeclasLasResuelveElCampo() {
        for (tecla in listOf(
            TeclaPanelEscribir.ARRIBA,
            TeclaPanelEscribir.IZQUIERDA,
            TeclaPanelEscribir.DERECHA,
            TeclaPanelEscribir.OTRA,
        )) {
            assertEquals(AccionTeclaCampo.DEJAR_PASAR, decidirTeclaCampo(tecla, puedeEnviar = true))
            assertEquals(AccionTeclaCampo.DEJAR_PASAR, decidirTeclaCampo(tecla, puedeEnviar = false))
        }
    }
}
