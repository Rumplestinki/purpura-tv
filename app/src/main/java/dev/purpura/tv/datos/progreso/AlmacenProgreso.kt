package dev.purpura.tv.datos.progreso

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface PersistenciaProgreso {
    fun leer(): String?
    fun escribir(valor: String)
}

class PersistenciaProgresoSharedPrefs(
    context: Context,
    nombrePrefs: String = AlmacenProgreso.NOMBRE_PREFS,
    private val claveJson: String = CLAVE_LISTA_PROGRESO,
) : PersistenciaProgreso {

    private val preferencias = context.applicationContext.getSharedPreferences(
        nombrePrefs,
        Context.MODE_PRIVATE,
    )

    override fun leer(): String? = preferencias.getString(claveJson, null)

    override fun escribir(valor: String) {
        preferencias.edit().putString(claveJson, valor).apply()
    }

    private companion object {
        const val CLAVE_LISTA_PROGRESO = "lista_progreso_vods"
    }
}

class AlmacenProgreso(
    private val persistencia: PersistenciaProgreso,
    private val reloj: () -> Long = System::currentTimeMillis,
) {

    private val bloqueo = Any()
    private val _progresos = MutableStateFlow(deserializarProgresos(persistencia.leer()))
    val progresos: StateFlow<List<ProgresoVod>> = _progresos.asStateFlow()

    fun guardar(progreso: ProgresoVod) {
        synchronized(bloqueo) {
            val actuales = _progresos.value
            val actualizados = registrarProgreso(actuales, progreso)
            if (actualizados != actuales) {
                _progresos.value = actualizados
                persistencia.escribir(serializarProgresos(actualizados))
            }
        }
    }

    fun guardar(
        idVod: String,
        titulo: String,
        canal: String,
        miniaturaUrl: String?,
        posicionMs: Long,
        duracionMs: Long,
    ) {
        guardar(
            ProgresoVod(
                idVod = idVod,
                titulo = titulo,
                canal = canal,
                miniaturaUrl = miniaturaUrl,
                posicionMs = posicionMs,
                duracionMs = duracionMs,
                actualizadoEn = reloj(),
            ),
        )
    }

    fun quitar(idVod: String) {
        synchronized(bloqueo) {
            val actuales = _progresos.value
            val actualizados = eliminarProgreso(actuales, idVod)
            if (actualizados != actuales) {
                _progresos.value = actualizados
                persistencia.escribir(serializarProgresos(actualizados))
            }
        }
    }

    fun obtenerPorId(idVod: String): ProgresoVod? {
        val idLimpio = idVod.trim()
        if (idLimpio.isEmpty()) return null
        return _progresos.value.firstOrNull { it.idVod == idLimpio }
    }

    companion object {
        const val NOMBRE_PREFS = "progreso_vods"

        @Volatile
        private var instancia: AlmacenProgreso? = null

        fun obtener(context: Context): AlmacenProgreso =
            instancia ?: synchronized(this) {
                instancia ?: AlmacenProgreso(
                    persistencia = PersistenciaProgresoSharedPrefs(context.applicationContext),
                ).also { instancia = it }
            }
    }
}
