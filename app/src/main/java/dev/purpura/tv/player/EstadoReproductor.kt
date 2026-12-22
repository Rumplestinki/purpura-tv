package dev.purpura.tv.player

import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResultadoStream
import java.util.Locale

const val SALTO_TIEMPO_MS: Long = 10_000L

private const val MENSAJE_DEFECTO_RESTRINGIDO =
    "Este video solo está disponible para suscriptores o está restringido"
private const val MENSAJE_DEFECTO_NO_ENCONTRADO =
    "El contenido no está disponible o fue eliminado"

sealed interface EstadoReproductor {
    data object Cargando : EstadoReproductor
    data class Reproduciendo(val url: String) : EstadoReproductor
    data object Desconectado : EstadoReproductor
    data class Error(val motivo: String) : EstadoReproductor
}

val OrigenStream.soportaChat: Boolean
    get() = this is OrigenStream.Directo

val OrigenStream.permiteControlTiempo: Boolean
    get() = this is OrigenStream.Vod || this is OrigenStream.Clip

fun ResultadoStream.aEstado(): EstadoReproductor = when (this) {
    is ResultadoStream.Disponible -> EstadoReproductor.Reproduciendo(urlMaestra)
    ResultadoStream.Desconectado -> EstadoReproductor.Desconectado
    ResultadoStream.Restringido -> EstadoReproductor.Error(MENSAJE_DEFECTO_RESTRINGIDO)
    ResultadoStream.NoEncontrado -> EstadoReproductor.Error(MENSAJE_DEFECTO_NO_ENCONTRADO)
    is ResultadoStream.Error -> EstadoReproductor.Error(motivo)
}

fun calcularNuevaPosicionMs(
    posicionActualMs: Long,
    duracionMs: Long,
    deltaMs: Long,
): Long {
    val posicionSegura = posicionActualMs.coerceAtLeast(0L)
    val objetivo = (posicionSegura + deltaMs).coerceAtLeast(0L)
    return if (duracionMs >= 0L) {
        objetivo.coerceAtMost(duracionMs)
    } else {
        objetivo
    }
}

fun formatearTiempoReproductor(ms: Long): String {
    val segundosTotales = (ms.coerceAtLeast(0L)) / 1_000L
    val horas = segundosTotales / 3_600L
    val minutos = (segundosTotales % 3_600L) / 60L
    val segundos = segundosTotales % 60L
    return if (horas > 0L) {
        String.format(Locale.ROOT, "%d:%02d:%02d", horas, minutos, segundos)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutos, segundos)
    }
}
