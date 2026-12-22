package dev.purpura.tv.datos.chat

import android.content.Context
import android.content.SharedPreferences

class PreferenciaHistorialChat internal constructor(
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
        const val NOMBRE_PREFERENCIAS = "chat_historial"
        const val CLAVE_ACTIVADO = "historial_activado"
    }
}
