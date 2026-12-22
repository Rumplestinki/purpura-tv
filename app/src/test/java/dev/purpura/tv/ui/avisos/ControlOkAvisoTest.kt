package dev.purpura.tv.ui.avisos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlOkAvisoTest {

    @Test
    fun pulsacionCortaMenorA600MsRetieneEnDownYEntregaCortaEnUp() {
        val control = ControlOkAviso()

        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(
                esTeclaOk = true,
                tipo = TipoEventoTeclaAviso.DOWN,
                repeatCount = 0,
                tarjetaVisible = true,
                ahoraMs = 1_000L,
            ),
        )
        assertTrue(control.hayPulsacionRetenida)

        assertEquals(
            AccionOkAviso.ENTREGAR_CORTA,
            control.procesarEvento(
                esTeclaOk = true,
                tipo = TipoEventoTeclaAviso.UP,
                tarjetaVisible = true,
                ahoraMs = 1_599L,
            ),
        )
        assertFalse(control.hayPulsacionRetenida)
    }

    @Test
    fun pulsacionLargaDe600MsOMasAbreElDirecto() {
        val control = ControlOkAviso()

        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(
                esTeclaOk = true,
                tipo = TipoEventoTeclaAviso.DOWN,
                repeatCount = 0,
                tarjetaVisible = true,
                ahoraMs = 1_000L,
            ),
        )
        assertEquals(
            AccionOkAviso.ABRIR,
            control.procesarEvento(
                esTeclaOk = true,
                tipo = TipoEventoTeclaAviso.UP,
                tarjetaVisible = true,
                ahoraMs = 1_600L,
            ),
        )
        assertFalse(control.hayPulsacionRetenida)
    }

    @Test
    fun eventosRepetidosMientrasSeMantienePulsadoAbrenUnaSolaVezYConsumenHastaUp() {
        val control = ControlOkAviso()

        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 0, tarjetaVisible = true, ahoraMs = 0L),
        )
        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 1, tarjetaVisible = true, ahoraMs = 300L),
        )
        assertEquals(
            AccionOkAviso.ABRIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 2, tarjetaVisible = true, ahoraMs = 600L),
        )
        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 3, tarjetaVisible = true, ahoraMs = 700L),
        )
        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 4, tarjetaVisible = true, ahoraMs = 800L),
        )
        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.UP, tarjetaVisible = true, ahoraMs = 900L),
        )
    }

    @Test
    fun temporizadorDePulsacionLargaAbreUnaVezYConsumeRepeticionesYUp() {
        val control = ControlOkAviso()

        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 0, tarjetaVisible = true, ahoraMs = 100L),
        )
        assertEquals(AccionOkAviso.CONSUMIR, control.alComprobarTiempo(tarjetaVisible = true, ahoraMs = 699L))
        assertEquals(AccionOkAviso.ABRIR, control.alComprobarTiempo(tarjetaVisible = true, ahoraMs = 700L))
        assertEquals(AccionOkAviso.CONSUMIR, control.alComprobarTiempo(tarjetaVisible = true, ahoraMs = 800L))
        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 1, tarjetaVisible = true, ahoraMs = 850L),
        )
        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.UP, tarjetaVisible = true, ahoraMs = 900L),
        )
    }

    @Test
    fun tarjetaQueDesapareceAMitadConOkPulsadoAcabaComoCortaYNuncaAbre() {
        val control = ControlOkAviso()

        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 0, tarjetaVisible = true, ahoraMs = 0L),
        )

        // La tarjeta desaparece mientras el usuario mantiene OK pulsado
        control.alDesaparecerTarjeta()

        // Aunque pase de 600 ms con repeticiones o comprobación de tiempo, nunca abre
        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 1, tarjetaVisible = false, ahoraMs = 700L),
        )
        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.alComprobarTiempo(tarjetaVisible = false, ahoraMs = 750L),
        )

        // Al soltar OK acaba como pulsación corta
        assertEquals(
            AccionOkAviso.ENTREGAR_CORTA,
            control.procesarEvento(true, TipoEventoTeclaAviso.UP, tarjetaVisible = false, ahoraMs = 800L),
        )
    }

    @Test
    fun tarjetaOcultaEnUpAunqueNoSeLlamoAlDesaparecerAcabaComoCortaYNuncaAbre() {
        val control = ControlOkAviso()

        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 0, tarjetaVisible = true, ahoraMs = 0L),
        )
        assertEquals(
            AccionOkAviso.ENTREGAR_CORTA,
            control.procesarEvento(true, TipoEventoTeclaAviso.UP, tarjetaVisible = false, ahoraMs = 900L),
        )
    }

    @Test
    fun sinTarjetaALaVistaNoInterviene() {
        val control = ControlOkAviso()

        assertEquals(
            AccionOkAviso.PASAR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 0, tarjetaVisible = false, ahoraMs = 0L),
        )
        assertEquals(
            AccionOkAviso.PASAR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 1, tarjetaVisible = false, ahoraMs = 700L),
        )
        assertEquals(
            AccionOkAviso.PASAR,
            control.procesarEvento(true, TipoEventoTeclaAviso.UP, tarjetaVisible = false, ahoraMs = 800L),
        )
        assertFalse(control.hayPulsacionRetenida)
    }

    @Test
    fun teclaDistintaDeOkPasaSiempreSinAlterarLaPulsacionDeOk() {
        val control = ControlOkAviso()

        assertEquals(
            AccionOkAviso.PASAR,
            control.procesarEvento(false, TipoEventoTeclaAviso.DOWN, repeatCount = 0, tarjetaVisible = true, ahoraMs = 0L),
        )
        assertEquals(
            AccionOkAviso.PASAR,
            control.procesarEvento(false, TipoEventoTeclaAviso.UP, tarjetaVisible = true, ahoraMs = 100L),
        )

        // Incluso con OK retenido, otras teclas pasan siempre y OK conserva su estado
        assertEquals(
            AccionOkAviso.CONSUMIR,
            control.procesarEvento(true, TipoEventoTeclaAviso.DOWN, repeatCount = 0, tarjetaVisible = true, ahoraMs = 200L),
        )
        assertEquals(
            AccionOkAviso.PASAR,
            control.procesarEvento(false, TipoEventoTeclaAviso.DOWN, repeatCount = 0, tarjetaVisible = true, ahoraMs = 300L),
        )
        assertEquals(
            AccionOkAviso.PASAR,
            control.procesarEvento(false, TipoEventoTeclaAviso.UP, tarjetaVisible = true, ahoraMs = 350L),
        )
        assertEquals(
            AccionOkAviso.ENTREGAR_CORTA,
            control.procesarEvento(true, TipoEventoTeclaAviso.UP, tarjetaVisible = true, ahoraMs = 500L),
        )
    }
}
