package dev.purpura.tv.ui.theme

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class EstadoApariencia(
    val acento: AcentoApp = AcentoApp.VIOLETA,
    val fondoNegroOled: Boolean = true,
)

interface PersistenciaApariencia {
    fun leerAcento(): String?
    fun escribirAcento(valor: String)
    fun leerFondoNegroOled(): Boolean
    fun escribirFondoNegroOled(activado: Boolean)
}

class PersistenciaAparienciaSharedPrefs(
    context: Context,
    nombrePrefs: String = AlmacenApariencia.NOMBRE_PREFS,
) : PersistenciaApariencia {

    private val preferencias = context.applicationContext.getSharedPreferences(
        nombrePrefs,
        Context.MODE_PRIVATE,
    )

    override fun leerAcento(): String? = preferencias.getString(CLAVE_ACENTO, null)

    override fun escribirAcento(valor: String) {
        preferencias.edit().putString(CLAVE_ACENTO, valor).apply()
    }

    override fun leerFondoNegroOled(): Boolean = preferencias.getBoolean(CLAVE_FONDO_OLED, true)

    override fun escribirFondoNegroOled(activado: Boolean) {
        preferencias.edit().putBoolean(CLAVE_FONDO_OLED, activado).apply()
    }

    companion object {
        const val CLAVE_ACENTO = "acento"
        const val CLAVE_FONDO_OLED = "fondo_negro_oled"
    }
}

class AlmacenApariencia(
    private val persistencia: PersistenciaApariencia,
) {
    private val bloqueo = Any()
    private val _apariencia = MutableStateFlow(
        EstadoApariencia(
            acento = AcentoApp.desdeValor(persistencia.leerAcento()),
            fondoNegroOled = persistencia.leerFondoNegroOled(),
        ),
    )
    val apariencia: StateFlow<EstadoApariencia> = _apariencia.asStateFlow()

    fun guardarAcento(acento: AcentoApp) {
        synchronized(bloqueo) {
            val actual = _apariencia.value
            if (actual.acento != acento) {
                _apariencia.value = actual.copy(acento = acento)
            }
            persistencia.escribirAcento(acento.valorPreferencia)
        }
    }

    fun guardarFondoNegroOled(activado: Boolean) {
        synchronized(bloqueo) {
            val actual = _apariencia.value
            if (actual.fondoNegroOled != activado) {
                _apariencia.value = actual.copy(fondoNegroOled = activado)
            }
            persistencia.escribirFondoNegroOled(activado)
        }
    }

    companion object {
        const val NOMBRE_PREFS = "apariencia"

        @Volatile
        private var instancia: AlmacenApariencia? = null

        fun obtener(context: Context): AlmacenApariencia =
            instancia ?: synchronized(this) {
                instancia ?: AlmacenApariencia(
                    persistencia = PersistenciaAparienciaSharedPrefs(context.applicationContext),
                ).also { instancia = it }
            }
    }
}
