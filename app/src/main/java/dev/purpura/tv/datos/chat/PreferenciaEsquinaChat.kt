package dev.purpura.tv.datos.chat

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Esquina de la pantalla donde se dibuja el chat superpuesto. */
enum class EsquinaChat(val valorPreferencia: String) {
    ABAJO_DERECHA("abajo_derecha"),
    ABAJO_IZQUIERDA("abajo_izquierda"),
    ARRIBA_IZQUIERDA("arriba_izquierda"),
    ARRIBA_DERECHA("arriba_derecha"),
    ;

    val esIzquierda: Boolean get() = this == ABAJO_IZQUIERDA || this == ARRIBA_IZQUIERDA
    val esArriba: Boolean get() = this == ARRIBA_IZQUIERDA || this == ARRIBA_DERECHA

    /** Sentido del reloj: abajo der. → abajo izq. → arriba izq. → arriba der. → abajo der. */
    fun siguiente(): EsquinaChat = when (this) {
        ABAJO_DERECHA -> ABAJO_IZQUIERDA
        ABAJO_IZQUIERDA -> ARRIBA_IZQUIERDA
        ARRIBA_IZQUIERDA -> ARRIBA_DERECHA
        ARRIBA_DERECHA -> ABAJO_DERECHA
    }

    companion object {
        val PREDETERMINADA = ABAJO_DERECHA

        fun desdeValor(valor: String?): EsquinaChat =
            entries.firstOrNull { it.valorPreferencia == valor } ?: PREDETERMINADA
    }
}

/** Esquina elegida para el chat superpuesto; vale para todos los directos. */
class PreferenciaEsquinaChat internal constructor(
    private val preferencias: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(NOMBRE_PREFERENCIAS, Context.MODE_PRIVATE),
    )

    private val _esquina = MutableStateFlow(
        EsquinaChat.desdeValor(preferencias.getString(CLAVE_ESQUINA, null)),
    )
    val esquina: StateFlow<EsquinaChat> = _esquina.asStateFlow()

    fun guardar(esquina: EsquinaChat) {
        preferencias.edit().putString(CLAVE_ESQUINA, esquina.valorPreferencia).apply()
        _esquina.value = esquina
    }

    /** Pasa a la siguiente esquina y la recuerda. */
    fun ciclar() = guardar(_esquina.value.siguiente())

    companion object {
        const val NOMBRE_PREFERENCIAS = "chat_esquina"
        const val CLAVE_ESQUINA = "esquina"
    }
}
