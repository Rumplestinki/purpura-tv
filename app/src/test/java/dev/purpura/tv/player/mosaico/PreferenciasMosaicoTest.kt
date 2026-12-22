package dev.purpura.tv.player.mosaico

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class PreferenciasMosaicoTest {

    @Test
    fun valorAusenteDevuelveDerecha() {
        val prefs = PreferenciasMemoria()
        val preferencias = PreferenciasMosaico(prefs)

        assertEquals(PosicionSecundarios.Derecha, preferencias.leerPosicion())
    }

    @Test
    fun guardaYLeeTodasLasPosicionesEnClaveMosaicoPosicion() {
        val prefs = PreferenciasMemoria()
        val preferencias = PreferenciasMosaico(prefs)

        PosicionSecundarios.entries.forEach { posicion ->
            preferencias.guardarPosicion(posicion)
            assertEquals(posicion, preferencias.leerPosicion())
            assertEquals(
                PreferenciasMosaico.codificarPosicion(posicion),
                prefs.getString(PreferenciasMosaico.CLAVE_POSICION, null),
            )
        }
    }

    @Test
    fun valorDesconocidoOVacioDevuelveDerecha() {
        val prefs = PreferenciasMemoria()
        val preferencias = PreferenciasMosaico(prefs)

        prefs.edit().putString(PreferenciasMosaico.CLAVE_POSICION, "diagonal").apply()
        assertEquals(PosicionSecundarios.Derecha, preferencias.leerPosicion())

        prefs.edit().putString(PreferenciasMosaico.CLAVE_POSICION, "   ").apply()
        assertEquals(PosicionSecundarios.Derecha, preferencias.leerPosicion())
    }

    @Test
    fun decodificarPosicionAceptaMayusculasYEspacios() {
        assertEquals(PosicionSecundarios.Abajo, PreferenciasMosaico.decodificarPosicion("  Abajo "))
        assertEquals(PosicionSecundarios.Izquierda, PreferenciasMosaico.decodificarPosicion("IZQUIERDA"))
        assertEquals(PosicionSecundarios.Arriba, PreferenciasMosaico.decodificarPosicion("Arriba"))
        assertEquals(PosicionSecundarios.Derecha, PreferenciasMosaico.decodificarPosicion(null))
    }

    private class PreferenciasMemoria : SharedPreferences {
        private val valores = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = valores.toMutableMap()

        override fun getString(key: String?, defValue: String?): String? =
            (valores[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (valores[key] as? Set<String>)?.toMutableSet() ?: defValues

        override fun getInt(key: String?, defValue: Int): Int =
            (valores[key] as? Int) ?: defValue

        override fun getLong(key: String?, defValue: Long): Long =
            (valores[key] as? Long) ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float =
            (valores[key] as? Float) ?: defValue

        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (valores[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = key in valores

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val cambios = mutableMapOf<String, Any?>()
            private val eliminados = mutableSetOf<String>()
            private var limpiar = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) cambios[key] = value
            }

            override fun putStringSet(
                key: String?,
                values: MutableSet<String>?,
            ): SharedPreferences.Editor = apply {
                if (key != null) cambios[key] = values?.toSet()
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) cambios[key] = value
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) cambios[key] = value
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) cambios[key] = value
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) cambios[key] = value
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) eliminados.add(key)
            }

            override fun clear(): SharedPreferences.Editor = apply {
                limpiar = true
            }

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
