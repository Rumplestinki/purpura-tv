package dev.purpura.tv.player

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter

/**
 * Recuerda la última velocidad de red medida para que el reproductor arranque
 * directamente en una calidad alta en vez de partir de una estimación genérica.
 */
@OptIn(UnstableApi::class)
object MedidorRed {
    private const val PREFS = "red_reproductor"
    private const val CLAVE_BPS = "ultima_bps"

    const val ESTIMACION_POR_DEFECTO_BPS = 6_000_000L
    const val ESTIMACION_MINIMA_BPS = 1_000_000L
    const val ESTIMACION_MAXIMA_BPS = 15_000_000L
    private const val FRACCION_CONSERVADORA = 0.8
    private const val CAMBIO_MINIMO_PARA_GUARDAR = 0.10

    @Volatile
    private var medidor: DefaultBandwidthMeter? = null

    /** Estimación con la que arranca el medidor a partir de lo guardado. */
    fun estimacionInicial(guardadaBps: Long?): Long {
        if (guardadaBps == null || guardadaBps <= 0L) return ESTIMACION_POR_DEFECTO_BPS
        return (guardadaBps * FRACCION_CONSERVADORA).toLong()
            .coerceIn(ESTIMACION_MINIMA_BPS, ESTIMACION_MAXIMA_BPS)
    }

    /** Si merece la pena escribir [nuevaBps] sobre lo [guardadaBps]. */
    fun debeGuardar(guardadaBps: Long?, nuevaBps: Long): Boolean {
        if (nuevaBps <= 0L) return false
        if (guardadaBps == null || guardadaBps <= 0L) return true
        val cambio = kotlin.math.abs(nuevaBps - guardadaBps).toDouble() / guardadaBps
        return cambio >= CAMBIO_MINIMO_PARA_GUARDAR
    }

    /** Medidor único por proceso: conserva lo aprendido entre canales y aperturas. */
    fun obtener(context: Context): DefaultBandwidthMeter {
        medidor?.let { return it }
        synchronized(this) {
            medidor?.let { return it }
            val app = context.applicationContext
            val creado = DefaultBandwidthMeter.Builder(app)
                .setInitialBitrateEstimate(estimacionInicial(leer(prefs(app))))
                .build()
            medidor = creado
            return creado
        }
    }

    fun guardar(context: Context, bps: Long) {
        val prefs = prefs(context.applicationContext)
        if (!debeGuardar(leer(prefs), bps)) return
        prefs.edit().putLong(CLAVE_BPS, bps).apply()
    }

    private fun prefs(app: Context): SharedPreferences =
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun leer(prefs: SharedPreferences): Long? =
        if (prefs.contains(CLAVE_BPS)) prefs.getLong(CLAVE_BPS, 0L) else null
}
