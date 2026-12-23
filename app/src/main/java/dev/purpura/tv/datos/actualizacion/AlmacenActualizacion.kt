package dev.purpura.tv.datos.actualizacion

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant

/** Preferencias de actualización: aviso activado, última comprobación y última versión encontrada. */
class AlmacenActualizacion internal constructor(
    private val preferencias: SharedPreferences,
    private val versionInstalada: VersionApp,
) {
    constructor(context: Context, versionInstalada: VersionApp) : this(
        context.applicationContext.getSharedPreferences(NOMBRE_PREFERENCIAS, Context.MODE_PRIVATE),
        versionInstalada,
    )

    private val _disponible = MutableStateFlow(leerDisponible())

    /** Versión nueva recordada; `null` si no hay o si la instalada ya es igual o mayor. */
    val disponible: StateFlow<VersionDisponible?> = _disponible.asStateFlow()

    private val _avisar = MutableStateFlow(preferencias.getBoolean(CLAVE_AVISAR, true))

    /** Si la persona quiere que se le avise de versiones nuevas. */
    val avisar: StateFlow<Boolean> = _avisar.asStateFlow()

    fun avisarActivado(): Boolean = _avisar.value

    fun guardarAvisar(activado: Boolean) {
        preferencias.edit().putBoolean(CLAVE_AVISAR, activado).apply()
        _avisar.value = activado
    }

    fun ultimaComprobacionMs(): Long = preferencias.getLong(CLAVE_ULTIMA_COMPROBACION, 0L)

    fun guardarComprobacion(ahoraMs: Long, encontrada: VersionDisponible?) {
        val editor = preferencias.edit().putLong(CLAVE_ULTIMA_COMPROBACION, ahoraMs)
        if (encontrada == null) {
            editor.remove(CLAVE_VERSION).remove(CLAVE_NOVEDADES).remove(CLAVE_FECHA)
                .remove(CLAVE_APK_NOMBRE).remove(CLAVE_APK_TAMANO).remove(CLAVE_APK_URL).remove(CLAVE_APK_SHA)
        } else {
            editor.putString(CLAVE_VERSION, encontrada.version.toString())
                .putString(CLAVE_NOVEDADES, encontrada.novedades)
                .putString(CLAVE_FECHA, encontrada.fecha?.toString())
                .putString(CLAVE_APK_NOMBRE, encontrada.apk.nombre)
                .putLong(CLAVE_APK_TAMANO, encontrada.apk.tamano)
                .putString(CLAVE_APK_URL, encontrada.apk.url)
                .putString(CLAVE_APK_SHA, encontrada.apk.sha256)
        }
        editor.apply()
        _disponible.value = leerDisponible()
    }

    private fun leerDisponible(): VersionDisponible? {
        val version = VersionApp.analizar(preferencias.getString(CLAVE_VERSION, null)) ?: return null
        if (version <= versionInstalada) return null
        val apk = ApkPublicado(
            nombre = preferencias.getString(CLAVE_APK_NOMBRE, null) ?: return null,
            tamano = preferencias.getLong(CLAVE_APK_TAMANO, 0L),
            url = preferencias.getString(CLAVE_APK_URL, null) ?: return null,
            sha256 = preferencias.getString(CLAVE_APK_SHA, null) ?: return null,
        )
        return VersionDisponible(
            version = version,
            novedades = preferencias.getString(CLAVE_NOVEDADES, null).orEmpty(),
            fecha = preferencias.getString(CLAVE_FECHA, null)?.let { runCatching { Instant.parse(it) }.getOrNull() },
            apk = apk,
        )
    }

    companion object {
        const val NOMBRE_PREFERENCIAS = "actualizacion"
        const val CLAVE_AVISAR = "actualizacion_avisar"
        const val CLAVE_ULTIMA_COMPROBACION = "actualizacion_ultima_comprobacion_ms"
        const val CLAVE_VERSION = "actualizacion_version"
        const val CLAVE_NOVEDADES = "actualizacion_novedades"
        const val CLAVE_FECHA = "actualizacion_fecha"
        const val CLAVE_APK_NOMBRE = "actualizacion_apk_nombre"
        const val CLAVE_APK_TAMANO = "actualizacion_apk_tamano"
        const val CLAVE_APK_URL = "actualizacion_apk_url"
        const val CLAVE_APK_SHA = "actualizacion_apk_sha256"
    }
}
