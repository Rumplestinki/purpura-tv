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

    fun leerPosicionConChat(): PosicionSecundarios =
        decodificarPosicion(
            preferencias.getString(CLAVE_POSICION_CON_CHAT, null),
            POSICION_CON_CHAT_POR_DEFECTO,
        )

    fun guardarPosicionConChat(posicion: PosicionSecundarios) {
        preferencias.edit()
            .putString(CLAVE_POSICION_CON_CHAT, codificarPosicion(posicion))
            .apply()
    }

    fun leerChatVisible(): Boolean = preferencias.getBoolean(CLAVE_CHAT_VISIBLE, false)

    fun guardarChatVisible(visible: Boolean) {
        preferencias.edit()
            .putBoolean(CLAVE_CHAT_VISIBLE, visible)
            .apply()
    }

    fun leerMaxEstable(): Int? {
        if (!preferencias.contains(CLAVE_MAX_ESTABLE)) return null
        val valor = preferencias.getInt(CLAVE_MAX_ESTABLE, -1)
        return valor.takeIf { it in MIN_DIRECTOS_MOSAICO..MAX_DIRECTOS_MOSAICO }
    }

    fun registrarFalloConDirectos(cantidadAntesDeQuitar: Int): Int {
        val objetivo = (cantidadAntesDeQuitar - 1)
            .coerceIn(MIN_DIRECTOS_MOSAICO, MAX_DIRECTOS_MOSAICO)
        val actual = leerMaxEstable()
        val nuevoMax = actual?.let { minOf(it, objetivo) } ?: objetivo
        guardarMaxEstable(nuevoMax)
        return nuevoMax
    }

    fun registrarEstabilidadConDirectos(cantidadEstable: Int): Int? {
        if (cantidadEstable < MIN_DIRECTOS_MOSAICO) return leerMaxEstable()
        val candidato = cantidadEstable.coerceIn(MIN_DIRECTOS_MOSAICO, MAX_DIRECTOS_MOSAICO)
        val actual = leerMaxEstable()
        if (actual != null && actual >= candidato) return actual
        guardarMaxEstable(candidato)
        return candidato
    }

    fun limpiarMaxEstable() {
        preferencias.edit()
            .remove(CLAVE_MAX_ESTABLE)
            .apply()
    }

    private fun guardarMaxEstable(maxEstable: Int) {
        preferencias.edit()
            .putInt(CLAVE_MAX_ESTABLE, maxEstable.coerceIn(MIN_DIRECTOS_MOSAICO, MAX_DIRECTOS_MOSAICO))
            .apply()
    }

    companion object {
        const val NOMBRE_ARCHIVO = "purpura_mosaico"
        const val CLAVE_POSICION = "mosaico_posicion"
        const val CLAVE_POSICION_CON_CHAT = "mosaico_posicion_con_chat"
        const val CLAVE_CHAT_VISIBLE = "mosaico_chat_visible"
        const val CLAVE_MAX_ESTABLE = "mosaico_max_estable"

        fun codificarPosicion(posicion: PosicionSecundarios): String = when (posicion) {
            PosicionSecundarios.Derecha -> "derecha"
            PosicionSecundarios.Abajo -> "abajo"
            PosicionSecundarios.Izquierda -> "izquierda"
            PosicionSecundarios.Arriba -> "arriba"
        }

        fun decodificarPosicion(
            valor: String?,
            porDefecto: PosicionSecundarios = PosicionSecundarios.Derecha,
        ): PosicionSecundarios =
            when (valor?.trim()?.lowercase()) {
                "derecha" -> PosicionSecundarios.Derecha
                "abajo" -> PosicionSecundarios.Abajo
                "izquierda" -> PosicionSecundarios.Izquierda
                "arriba" -> PosicionSecundarios.Arriba
                else -> porDefecto
            }
    }
}
