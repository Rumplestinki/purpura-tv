package dev.purpura.tv.datos.progreso

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

const val MINIMO_PROGRESO_GUARDABLE_MS: Long = 30_000L
const val UMBRAL_COMPLETADO_PORCENTAJE: Long = 95L
const val MAX_PROGRESOS_VOD: Int = 20

private val JsonProgreso = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

sealed interface TiempoRestante {
    data object MenosDeUnMinuto : TiempoRestante
    data class SoloMinutos(val minutos: Long) : TiempoRestante
    data class SoloHoras(val horas: Long) : TiempoRestante
    data class HorasYMinutos(val horas: Long, val minutos: Long) : TiempoRestante
}

fun esVodTerminado(posicionMs: Long, duracionMs: Long): Boolean {
    if (duracionMs <= 0L || posicionMs <= 0L) return false
    if (posicionMs >= duracionMs) return true
    return if (duracionMs <= Long.MAX_VALUE / 100L) {
        posicionMs * 100L >= duracionMs * UMBRAL_COMPLETADO_PORCENTAJE
    } else {
        (posicionMs.toDouble() / duracionMs.toDouble()) >= (UMBRAL_COMPLETADO_PORCENTAJE / 100.0)
    }
}

fun esProgresoGuardable(posicionMs: Long, duracionMs: Long): Boolean {
    if (duracionMs <= 0L) return false
    if (esVodTerminado(posicionMs, duracionMs)) return false
    return posicionMs >= MINIMO_PROGRESO_GUARDABLE_MS
}

fun registrarProgreso(
    actuales: List<ProgresoVod>,
    nuevo: ProgresoVod,
    maximo: Int = MAX_PROGRESOS_VOD,
): List<ProgresoVod> {
    val idLimpio = nuevo.idVod.trim()
    if (idLimpio.isEmpty() || nuevo.duracionMs <= 0L) {
        return actuales
    }
    if (esVodTerminado(nuevo.posicionMs, nuevo.duracionMs)) {
        return eliminarProgreso(actuales, idLimpio)
    }
    if (nuevo.posicionMs < MINIMO_PROGRESO_GUARDABLE_MS) {
        return actuales
    }

    val previo = actuales.firstOrNull { it.idVod == idLimpio }
    val normalizado = ProgresoVod(
        idVod = idLimpio,
        titulo = nuevo.titulo.trim().ifBlank { previo?.titulo.orEmpty() },
        canal = nuevo.canal.trim().ifBlank { previo?.canal.orEmpty() },
        miniaturaUrl = nuevo.miniaturaUrl?.trim()?.takeIf { it.isNotBlank() } ?: previo?.miniaturaUrl,
        posicionMs = nuevo.posicionMs.coerceIn(0L, nuevo.duracionMs),
        duracionMs = nuevo.duracionMs,
        actualizadoEn = nuevo.actualizadoEn,
    )

    val sinDuplicado = actuales.filterNot { it.idVod == idLimpio }
    return (listOf(normalizado) + sinDuplicado)
        .sortedByDescending { it.actualizadoEn }
        .take(maximo.coerceAtLeast(0))
}

fun eliminarProgreso(
    actuales: List<ProgresoVod>,
    idVod: String,
): List<ProgresoVod> {
    val idLimpio = idVod.trim()
    if (idLimpio.isEmpty()) return actuales
    return actuales.filterNot { it.idVod == idLimpio }
}

fun normalizarListaProgresos(
    lista: List<ProgresoVod>,
    maximo: Int = MAX_PROGRESOS_VOD,
): List<ProgresoVod> {
    val unicos = LinkedHashMap<String, ProgresoVod>()
    lista
        .asSequence()
        .filter { it.idVod.isNotBlank() && esProgresoGuardable(it.posicionMs, it.duracionMs) }
        .sortedByDescending { it.actualizadoEn }
        .forEach { item ->
            val idLimpio = item.idVod.trim()
            if (idLimpio !in unicos) {
                unicos[idLimpio] = item.copy(
                    idVod = idLimpio,
                    titulo = item.titulo.trim(),
                    canal = item.canal.trim(),
                    miniaturaUrl = item.miniaturaUrl?.trim()?.takeIf { it.isNotBlank() },
                    posicionMs = item.posicionMs.coerceIn(0L, item.duracionMs),
                )
            }
        }
    return unicos.values.take(maximo.coerceAtLeast(0))
}

fun serializarProgresos(lista: List<ProgresoVod>): String =
    JsonProgreso.encodeToString(lista)

fun deserializarProgresos(json: String?): List<ProgresoVod> {
    val limpio = json?.trim().orEmpty()
    if (limpio.isEmpty()) return emptyList()
    return runCatching {
        normalizarListaProgresos(JsonProgreso.decodeFromString<List<ProgresoVod>>(limpio))
    }.getOrDefault(emptyList())
}

fun calcularFraccionProgreso(posicionMs: Long, duracionMs: Long): Float {
    if (duracionMs <= 0L) return 0f
    return (posicionMs.coerceAtLeast(0L).toFloat() / duracionMs.toFloat()).coerceIn(0f, 1f)
}

fun calcularTiempoRestante(posicionMs: Long, duracionMs: Long): TiempoRestante {
    val restanteMs = (duracionMs.coerceAtLeast(0L) - posicionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    val minutosTotales = restanteMs / 60_000L
    if (minutosTotales < 1L) {
        return TiempoRestante.MenosDeUnMinuto
    }
    val horas = minutosTotales / 60L
    val minutos = minutosTotales % 60L
    return when {
        horas == 0L -> TiempoRestante.SoloMinutos(minutos)
        minutos == 0L -> TiempoRestante.SoloHoras(horas)
        else -> TiempoRestante.HorasYMinutos(horas, minutos)
    }
}

fun formatearTiempoRestante(posicionMs: Long, duracionMs: Long): String =
    when (val restante = calcularTiempoRestante(posicionMs, duracionMs)) {
        TiempoRestante.MenosDeUnMinuto -> "Queda menos de 1 min"
        is TiempoRestante.SoloMinutos -> if (restante.minutos == 1L) {
            "Queda 1 min"
        } else {
            "Quedan ${restante.minutos} min"
        }
        is TiempoRestante.SoloHoras -> if (restante.horas == 1L) {
            "Queda 1 h"
        } else {
            "Quedan ${restante.horas} h"
        }
        is TiempoRestante.HorasYMinutos -> if (restante.horas == 1L) {
            "Queda 1 h ${restante.minutos} min"
        } else {
            "Quedan ${restante.horas} h ${restante.minutos} min"
        }
    }

fun formatearPosicionContinuar(posicionMs: Long): String {
    val segundosTotales = posicionMs.coerceAtLeast(0L) / 1_000L
    val horas = segundosTotales / 3_600L
    val minutos = (segundosTotales % 3_600L) / 60L
    val segundos = segundosTotales % 60L
    return if (horas > 0L) {
        String.format(Locale.ROOT, "%d:%02d:%02d", horas, minutos, segundos)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutos, segundos)
    }
}

fun formatearAvisoContinuandoDesde(posicionMs: Long): String =
    "Continuando desde ${formatearPosicionContinuar(posicionMs)}"
