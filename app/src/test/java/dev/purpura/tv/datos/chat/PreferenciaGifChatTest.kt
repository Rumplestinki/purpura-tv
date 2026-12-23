package dev.purpura.tv.datos.chat

import dev.purpura.tv.datos.actualizacion.PreferenciasMemoria
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferenciaGifChatTest {

    @Test
    fun quietosPorDefecto() {
        assertFalse(PreferenciaGifChat(PreferenciasMemoria()).animados.value)
    }

    @Test
    fun guardarAvisaAlMomentoYSeRecuerdaAlVolverAAbrir() {
        val prefs = PreferenciasMemoria()
        val preferencia = PreferenciaGifChat(prefs)

        preferencia.guardar(true)
        assertTrue(preferencia.animados.value)
        assertTrue(PreferenciaGifChat(prefs).animados.value)

        preferencia.guardar(false)
        assertFalse(preferencia.animados.value)
        assertFalse(PreferenciaGifChat(prefs).animados.value)
    }
}
