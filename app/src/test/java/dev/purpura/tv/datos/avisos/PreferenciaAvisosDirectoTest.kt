package dev.purpura.tv.datos.avisos

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferenciaAvisosDirectoTest {

    @Test
    fun activadaPorDefectoCuandoNoHayValorGuardado() {
        val prefs = PreferenciasMemoria()
        val preferencia = PreferenciaAvisosDirecto(prefs)

        assertTrue(preferencia.activado())
    }

    @Test
    fun guardaYLeeValorConSuPropiaClave() {
        val prefs = PreferenciasMemoria()
        val preferencia = PreferenciaAvisosDirecto(prefs)

        preferencia.guardar(false)
        assertFalse(preferencia.activado())
        assertEquals(false, prefs.getBoolean(PreferenciaAvisosDirecto.CLAVE_ACTIVADO, true))

        preferencia.guardar(true)
        assertTrue(preferencia.activado())
        assertEquals(true, prefs.getBoolean(PreferenciaAvisosDirecto.CLAVE_ACTIVADO, false))
    }

    private class PreferenciasMemoria : SharedPreferences {
        private val valores = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = valores.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = (valores[key] as? String) ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (valores[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = (valores[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (valores[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (valores[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (valores[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = key in valores

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val cambios = mutableMapOf<String, Any?>()
            private val eliminados = mutableSetOf<String>()
            private var limpiar = false

            override fun putString(key: String?, value: String?) = apply { if (key != null) cambios[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {
                if (key != null) cambios[key] = values?.toSet()
            }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) cambios[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) cambios[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) cambios[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) cambios[key] = value }
            override fun remove(key: String?) = apply { if (key != null) eliminados.add(key) }
            override fun clear() = apply { limpiar = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (limpiar) valores.clear()
                eliminados.forEach { valores.remove(it) }
                valores.putAll(cambios)
            }
        }

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit
    }
}
