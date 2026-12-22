package dev.purpura.tv.datos.avisos

import android.content.Context
import android.content.SharedPreferences

class PreferenciaAvisosDirecto internal constructor(
    private val preferencias: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(NOMBRE_PREFERENCIAS, Context.MODE_PRIVATE),
    )

    fun activado(): Boolean = preferencias.getBoolean(CLAVE_ACTIVADO, true)

    fun guardar(activado: Boolean) {
        preferencias.edit().putBoolean(CLAVE_ACTIVADO, activado).apply()
    }

    companion object {
        const val NOMBRE_PREFERENCIAS = "avisos_directo"
        const val CLAVE_ACTIVADO = "avisos_directo_activado"
    }
}
