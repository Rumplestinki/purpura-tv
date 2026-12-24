package dev.purpura.tv.datos.catalogo

import dev.purpura.tv.datos.actualizacion.PreferenciasMemoria
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreferenciaIdiomaDirectosTest {

    @Test
    fun empiezaConTodosLosIdiomas() {
        assertNull(PreferenciaIdiomaDirectos(PreferenciasMemoria()).leer())
    }

    @Test
    fun recuerdaElIdiomaYTambienVolverATodos() {
        val prefs = PreferenciasMemoria()

        PreferenciaIdiomaDirectos(prefs).guardar(IdiomaDirecto.ESPANOL)
        assertEquals(IdiomaDirecto.ESPANOL, PreferenciaIdiomaDirectos(prefs).leer())

        PreferenciaIdiomaDirectos(prefs).guardar(null)
        assertNull(PreferenciaIdiomaDirectos(prefs).leer())
    }

    @Test
    fun unValorDesconocidoEsTodos() {
        val prefs = PreferenciasMemoria()
        prefs.edit().putString(PreferenciaIdiomaDirectos.CLAVE_IDIOMA, "XX").apply()

        assertNull(PreferenciaIdiomaDirectos(prefs).leer())
    }
}
