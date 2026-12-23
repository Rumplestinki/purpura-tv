package dev.purpura.tv.datos.chat

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Si los GIF del chat se animan. Quietos por defecto: animarlos gasta memoria en teles modestas. */
class PreferenciaGifChat internal constructor(
    private val preferencias: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(NOMBRE_PREFERENCIAS, Context.MODE_PRIVATE),
    )

    private val _animados = MutableStateFlow(preferencias.getBoolean(CLAVE_ANIMADOS, false))
    val animados: StateFlow<Boolean> = _animados.asStateFlow()

    fun guardar(animados: Boolean) {
        preferencias.edit().putBoolean(CLAVE_ANIMADOS, animados).apply()
        _animados.value = animados
    }

    companion object {
        const val NOMBRE_PREFERENCIAS = "chat_gif"
        const val CLAVE_ANIMADOS = "gif_animados"
    }
}
