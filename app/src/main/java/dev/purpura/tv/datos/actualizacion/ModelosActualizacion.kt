package dev.purpura.tv.datos.actualizacion

import java.time.Instant

/** APK publicado en la release; solo se crea si pasó todas las comprobaciones. */
data class ApkPublicado(
    val nombre: String,
    val tamano: Long,
    val url: String,
    /** SHA-256 en hexadecimal minúscula (64 caracteres). */
    val sha256: String,
)

data class VersionDisponible(
    val version: VersionApp,
    val novedades: String,
    val fecha: Instant?,
    val apk: ApkPublicado,
)

sealed interface ResultadoActualizacion {
    data object AlDia : ResultadoActualizacion
    data class Disponible(
        val version: VersionApp,
        val novedades: String,
        val fecha: Instant?,
        val apk: ApkPublicado,
    ) : ResultadoActualizacion

    /** El repositorio aún no tiene versiones publicadas (o no es público). */
    data object SinPublicar : ResultadoActualizacion
    data class Error(val motivo: String) : ResultadoActualizacion
}

internal fun ResultadoActualizacion.Disponible.aVersionDisponible() =
    VersionDisponible(version = version, novedades = novedades, fecha = fecha, apk = apk)

internal fun VersionDisponible.aResultado() =
    ResultadoActualizacion.Disponible(version = version, novedades = novedades, fecha = fecha, apk = apk)
