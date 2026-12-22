package dev.purpura.tv.player.mosaico

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class DatosCapacidadDispositivo(
    val nombreCodec: String? = null,
    val tieneDecodificadorHardware: Boolean? = null,
    val maxInstanciasAvc: Int? = null,
    val soporta1080p60: Boolean? = null,
    val soporta480p30: Boolean? = null,
    val esBajaRam: Boolean = false,
)

@Immutable
data class RecomendacionMosaico(
    val maxDirectos: Int,
    val calidadInicial: CalidadSecundario,
) {
    companion object {
        val POR_DEFECTO = RecomendacionMosaico(
            maxDirectos = MAX_DIRECTOS_MOSAICO,
            calidadInicial = CalidadSecundario.P480,
        )

        val CONSERVADORA = RecomendacionMosaico(
            maxDirectos = MIN_DIRECTOS_MOSAICO,
            calidadInicial = CalidadSecundario.P360,
        )
    }
}

private val PREFIJOS_CODEC_SOFTWARE = listOf(
    "omx.google.",
    "c2.android.",
    "c2.google.",
    "omx.ffmpeg.",
    "omx.sec.avc.sw",
    "omx.avcodec.",
    "omx.sprd.soft.",
)

internal fun esDecodificadorHardwarePorNombre(nombreCodec: String?): Boolean {
    val limpio = nombreCodec?.trim()?.lowercase().orEmpty()
    if (limpio.isBlank()) return false
    if (PREFIJOS_CODEC_SOFTWARE.any { limpio.startsWith(it) }) return false
    if (limpio.contains(".sw.") || limpio.endsWith(".sw") || limpio.contains("software")) {
        return false
    }
    return true
}

fun estimarRecomendacionMosaico(datos: DatosCapacidadDispositivo?): RecomendacionMosaico {
    if (datos == null) return RecomendacionMosaico.POR_DEFECTO
    if (datos.esBajaRam) return RecomendacionMosaico.CONSERVADORA

    val esHardware = datos.tieneDecodificadorHardware ?: return RecomendacionMosaico.POR_DEFECTO
    if (!esHardware) return RecomendacionMosaico.CONSERVADORA

    if (datos.soporta480p30 == false) return RecomendacionMosaico.CONSERVADORA

    val instancias = datos.maxInstanciasAvc?.takeIf { it > 0 }
    if (instancias == null) {
        return if (datos.soporta1080p60 == false) {
            RecomendacionMosaico(
                maxDirectos = 3,
                calidadInicial = CalidadSecundario.P480,
            )
        } else {
            RecomendacionMosaico.POR_DEFECTO
        }
    }

    return when {
        instancias <= 1 -> RecomendacionMosaico.CONSERVADORA
        instancias == 2 -> RecomendacionMosaico(
            maxDirectos = 2,
            calidadInicial = CalidadSecundario.P480,
        )

        instancias == 3 -> RecomendacionMosaico(
            maxDirectos = 3,
            calidadInicial = if (datos.soporta1080p60 == false) {
                CalidadSecundario.P360
            } else {
                CalidadSecundario.P480
            },
        )

        else -> {
            val maxPorRendimiento = if (datos.soporta1080p60 == false) 3 else MAX_DIRECTOS_MOSAICO
            RecomendacionMosaico(
                maxDirectos = maxPorRendimiento.coerceIn(MIN_DIRECTOS_MOSAICO, MAX_DIRECTOS_MOSAICO),
                calidadInicial = CalidadSecundario.P480,
            )
        }
    }
}

fun combinarRecomendacionConAprendizaje(
    estimacion: RecomendacionMosaico,
    maxEstableAprendido: Int?,
): RecomendacionMosaico {
    val aprendido = maxEstableAprendido?.coerceIn(MIN_DIRECTOS_MOSAICO, MAX_DIRECTOS_MOSAICO)
        ?: return estimacion
    return estimacion.copy(maxDirectos = aprendido)
}

object CapacidadDispositivo {
    const val TAG = "MosaicoCapacidad"

    @Volatile
    private var estimacionCacheada: RecomendacionMosaico? = null

    private val candado = Any()

    fun estimacionEnMemoria(): RecomendacionMosaico? = estimacionCacheada

    suspend fun obtenerEstimacion(
        context: Context,
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
    ): RecomendacionMosaico {
        estimacionCacheada?.let { return it }
        val appContext = context.applicationContext
        return withContext(dispatcher) {
            estimacionCacheada?.let { return@withContext it }
            synchronized(candado) {
                estimacionCacheada?.let { return@synchronized it }
                val datos = leerDatosDispositivo(appContext)
                val recomendacion = estimarRecomendacionMosaico(datos)
                estimacionCacheada = recomendacion
                registrarDiagnostico(datos, recomendacion)
                recomendacion
            }
        }
    }

    suspend fun obtenerRecomendacionFinal(
        context: Context,
        preferencias: PreferenciasMosaico,
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
    ): RecomendacionMosaico {
        val estimacion = obtenerEstimacion(context, dispatcher)
        val maxEstable = withContext(dispatcher) {
            preferencias.leerMaxEstable()
        }
        val final = combinarRecomendacionConAprendizaje(estimacion, maxEstable)
        if (maxEstable != null && final.maxDirectos != estimacion.maxDirectos) {
            Log.i(
                TAG,
                "Recomendación ajustada por aprendizaje: maxDirectos=${final.maxDirectos} " +
                    "(estimado=${estimacion.maxDirectos}, calidadInicial=${final.calidadInicial.etiqueta})",
            )
        }
        return final
    }

    private fun leerDatosDispositivo(context: Context): DatosCapacidadDispositivo {
        val esBajaRam = runCatching {
            (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)
                ?.isLowRamDevice == true
        }.getOrDefault(false)

        val decodificadores = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .asSequence()
                .filter { !it.isEncoder }
                .filter { info ->
                    info.supportedTypes.any { tipo ->
                        tipo.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true)
                    }
                }
                .mapNotNull { info -> extraerDatosCodecAvc(info, esBajaRam) }
                .toList()
        }.getOrElse { error ->
            Log.w(TAG, "No se pudo consultar MediaCodecList para video/avc: ${error.javaClass.simpleName}")
            return DatosCapacidadDispositivo(esBajaRam = esBajaRam)
        }

        if (decodificadores.isEmpty()) {
            return DatosCapacidadDispositivo(esBajaRam = esBajaRam)
        }

        return decodificadores.maxWith(
            compareBy<DatosCapacidadDispositivo> { it.tieneDecodificadorHardware == true }
                .thenBy { it.maxInstanciasAvc ?: 0 }
                .thenBy { it.soporta1080p60 == true }
                .thenBy { it.soporta480p30 == true },
        )
    }

    private fun extraerDatosCodecAvc(
        info: MediaCodecInfo,
        esBajaRam: Boolean,
    ): DatosCapacidadDispositivo? {
        val capacidades = runCatching {
            info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
        }.getOrNull() ?: return null

        val esHardware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isHardwareAccelerated
        } else {
            esDecodificadorHardwarePorNombre(info.name)
        }

        val maxInstancias = runCatching {
            capacidades.maxSupportedInstances.takeIf { it > 0 }
        }.getOrNull()

        val videoCaps = capacidades.videoCapabilities
        val soporta1080p60 = videoCaps?.let { caps ->
            runCatching { caps.areSizeAndRateSupported(1920, 1080, 60.0) }.getOrNull()
        }
        val soporta480p30 = videoCaps?.let { caps ->
            runCatching {
                caps.areSizeAndRateSupported(854, 480, 30.0) ||
                    caps.areSizeAndRateSupported(848, 480, 30.0) ||
                    caps.areSizeAndRateSupported(640, 480, 30.0)
            }.getOrNull()
        }

        return DatosCapacidadDispositivo(
            nombreCodec = info.name,
            tieneDecodificadorHardware = esHardware,
            maxInstanciasAvc = maxInstancias,
            soporta1080p60 = soporta1080p60,
            soporta480p30 = soporta480p30,
            esBajaRam = esBajaRam,
        )
    }

    private fun registrarDiagnostico(
        datos: DatosCapacidadDispositivo,
        recomendacion: RecomendacionMosaico,
    ) {
        Log.i(
            TAG,
            "Capacidad AVC: codec=${datos.nombreCodec ?: "desconocido"}, " +
                "hw=${datos.tieneDecodificadorHardware}, " +
                "instancias=${datos.maxInstanciasAvc}, " +
                "1080p60=${datos.soporta1080p60}, " +
                "480p30=${datos.soporta480p30}, " +
                "lowRam=${datos.esBajaRam} -> " +
                "recomendado=${recomendacion.maxDirectos} directos, " +
                "calidadInicial=${recomendacion.calidadInicial.etiqueta}",
        )
    }
}
