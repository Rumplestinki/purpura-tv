package dev.purpura.tv.player.mosaico

import android.content.Context
import android.content.SharedPreferences

class PreferenciasMosaico(
    private val preferencias: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(NOMBRE_ARCHIVO, Context.MODE_PRIVATE),
    )

    fun leerPosicion(): PosicionSecundarios =
        decodificarPosicion(preferencias.getString(CLAVE_POSICION, null))

    fun guardarPosicion(posicion: PosicionSecundarios) {
        preferencias.edit()
            .putString(CLAVE_POSICION, codificarPosicion(posicion))
            .apply()
    }

    companion object {
        const val NOMBRE_ARCHIVO = "purpura_mosaico"
        const val CLAVE_POSICION = "mosaico_posicion"

        fun codificarPosicion(posicion: PosicionSecundarios): String = when (posicion) {
            PosicionSecundarios.Derecha -> "derecha"
            PosicionSecundarios.Abajo -> "abajo"
            PosicionSecundarios.Izquierda -> "izquierda"
            PosicionSecundarios.Arriba -> "arriba"
        }

        fun decodificarPosicion(valor: String?): PosicionSecundarios =
            when (valor?.trim()?.lowercase()) {
                "derecha" -> PosicionSecundarios.Derecha
                "abajo" -> PosicionSecundarios.Abajo
                "izquierda" -> PosicionSecundarios.Izquierda
                "arriba" -> PosicionSecundarios.Arriba
                else -> PosicionSecundarios.Derecha
            }
    }
}
