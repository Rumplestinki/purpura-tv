package dev.purpura.tv.ui.ajustes

import android.content.Context
import android.content.SharedPreferences

/** Opción «Menos retraso en los directos»; se aplica al abrir el siguiente directo. */
class PreferenciaMenosRetraso internal constructor(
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
        const val NOMBRE_PREFERENCIAS = "latencia_directos"
        const val CLAVE_ACTIVADO = "menos_retraso_activado"
    }
}
