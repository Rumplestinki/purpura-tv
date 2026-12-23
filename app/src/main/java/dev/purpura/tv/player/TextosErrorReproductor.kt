package dev.purpura.tv.player

import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import dev.purpura.tv.R
import dev.purpura.tv.player.stream.OrigenStream

private const val PROFUNDIDAD_MAXIMA_CAUSAS = 16

/** @param codigoError el `errorCode` de la PlaybackException de Media3. */
@StringRes
internal fun mapearMotivoError(codigoError: Int): Int = when (codigoError) {
    in 2000..2999 -> R.string.reproductor_error_red
    in 3000..3999 -> R.string.reproductor_error_formato
    in 4000..4999 -> R.string.reproductor_error_decodificador
    else -> R.string.reproductor_error_generico
}

@StringRes
internal fun mensajeRestringido(origen: OrigenStream): Int =
    if (origen is OrigenStream.Directo) {
        R.string.reproductor_error_directo_restringido
    } else {
        R.string.reproductor_error_vod_restringido
    }

@StringRes
internal fun mensajeNoEncontrado(origen: OrigenStream): Int = when (origen) {
    is OrigenStream.Clip -> R.string.reproductor_error_clip_no_encontrado
    is OrigenStream.Vod -> R.string.reproductor_error_vod_no_encontrado
    is OrigenStream.Directo -> R.string.reproductor_error_generico
}

/** Texto para un Intent sin canal o sin id; null si el origen se puede resolver. */
@StringRes
internal fun mensajeOrigenVacio(origen: OrigenStream): Int? = when (origen) {
    is OrigenStream.Directo -> R.string.reproductor_error_canal_vacio.takeIf { origen.login.isBlank() }
    is OrigenStream.Vod -> R.string.reproductor_error_vod_vacio.takeIf { origen.id.isBlank() }
    is OrigenStream.Clip -> R.string.reproductor_error_clip_vacio.takeIf { origen.id.isBlank() }
}

@OptIn(UnstableApi::class)
internal fun extraerCodigoHttp(error: Throwable?): Int? {
    var causa: Throwable? = error
    var profundidad = 0
    while (causa != null && profundidad < PROFUNDIDAD_MAXIMA_CAUSAS) {
        if (causa is HttpDataSource.InvalidResponseCodeException) {
            return causa.responseCode
        }
        val siguiente = causa.cause
        if (siguiente === causa) break
        causa = siguiente
        profundidad += 1
    }
    return null
}
