package dev.purpura.tv.datos.catalogo

import android.content.Context
import android.content.SharedPreferences

/** Último idioma elegido en Explorar; `null` es «todos». */
class PreferenciaIdiomaDirectos internal constructor(
    private val preferencias: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(NOMBRE_PREFERENCIAS, Context.MODE_PRIVATE),
    )

    fun leer(): IdiomaDirecto? {
        val guardado = preferencias.getString(CLAVE_IDIOMA, null) ?: return null
        return IdiomaDirecto.entries.firstOrNull { it.valorWeb == guardado }
    }

    fun guardar(idioma: IdiomaDirecto?) {
        preferencias.edit().putString(CLAVE_IDIOMA, idioma?.valorWeb).apply()
    }

    companion object {
        const val NOMBRE_PREFERENCIAS = "explorar_filtros"
        const val CLAVE_IDIOMA = "idioma"
    }
}
