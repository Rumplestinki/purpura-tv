package dev.purpura.tv.datos.chat

import dev.purpura.tv.datos.actualizacion.PreferenciasMemoria
import org.junit.Assert.assertEquals
import org.junit.Test

class PreferenciaEsquinaChatTest {

    @Test
    fun abajoALaDerechaPorDefecto() {
        assertEquals(
            EsquinaChat.ABAJO_DERECHA,
            PreferenciaEsquinaChat(PreferenciasMemoria()).esquina.value,
        )
    }

    @Test
    fun siguienteDaLaVueltaEnElSentidoDelReloj() {
        assertEquals(EsquinaChat.ABAJO_IZQUIERDA, EsquinaChat.ABAJO_DERECHA.siguiente())
        assertEquals(EsquinaChat.ARRIBA_IZQUIERDA, EsquinaChat.ABAJO_IZQUIERDA.siguiente())
        assertEquals(EsquinaChat.ARRIBA_DERECHA, EsquinaChat.ARRIBA_IZQUIERDA.siguiente())
        assertEquals(EsquinaChat.ABAJO_DERECHA, EsquinaChat.ARRIBA_DERECHA.siguiente())
    }

    @Test
    fun guardarAvisaAlMomentoYSeRecuerdaAlVolverAAbrir() {
        val prefs = PreferenciasMemoria()
        val preferencia = PreferenciaEsquinaChat(prefs)

        preferencia.guardar(EsquinaChat.ARRIBA_IZQUIERDA)

        assertEquals(EsquinaChat.ARRIBA_IZQUIERDA, preferencia.esquina.value)
        assertEquals(EsquinaChat.ARRIBA_IZQUIERDA, PreferenciaEsquinaChat(prefs).esquina.value)
    }

    @Test
    fun ciclarPasaALaSiguienteYLaRecuerda() {
        val prefs = PreferenciasMemoria()
        val preferencia = PreferenciaEsquinaChat(prefs)

        preferencia.ciclar()
        preferencia.ciclar()

        assertEquals(EsquinaChat.ARRIBA_IZQUIERDA, preferencia.esquina.value)
        assertEquals(EsquinaChat.ARRIBA_IZQUIERDA, PreferenciaEsquinaChat(prefs).esquina.value)
    }

    @Test
    fun valorGuardadoDesconocidoVaAlaEsquinaPorDefecto() {
        val prefs = PreferenciasMemoria()
        prefs.edit().putString(PreferenciaEsquinaChat.CLAVE_ESQUINA, "centro").apply()

        assertEquals(EsquinaChat.ABAJO_DERECHA, PreferenciaEsquinaChat(prefs).esquina.value)
        assertEquals(EsquinaChat.ABAJO_DERECHA, EsquinaChat.desdeValor(null))
    }

    @Test
    fun ladosYAlturaDeCadaEsquina() {
        assertEquals(
            listOf(false, true, true, false),
            EsquinaChat.entries.map { it.esIzquierda },
        )
        assertEquals(
            listOf(false, false, true, true),
            EsquinaChat.entries.map { it.esArriba },
        )
    }
}
