package dev.purpura.tv.datos.actualizacion

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Instant
import java.time.format.DateTimeParseException

/** Consulta la última release publicada en GitHub, sin token y sin datos del usuario. */
class ClienteActualizaciones(
    private val cliente: OkHttpClient,
    private val versionInstalada: VersionApp,
    private val urlUltimaRelease: HttpUrl = URL_ULTIMA_RELEASE.toHttpUrl(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun buscar(): ResultadoActualizacion = withContext(Dispatchers.IO) {
        val peticion = Request.Builder()
            .url(urlUltimaRelease)
            .get()
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "PurpuraTV/$versionInstalada")
            .build()

        try {
            cliente.newCall(peticion).execute().use { respuesta ->
                when {
                    respuesta.code == 404 -> ResultadoActualizacion.SinPublicar
                    respuesta.code == 403 || respuesta.code == 429 ->
                        ResultadoActualizacion.Error("Límite de consultas de GitHub")
                    !respuesta.isSuccessful ->
                        ResultadoActualizacion.Error("Error HTTP ${respuesta.code} al buscar actualizaciones")
                    else -> interpretar(respuesta.body?.string().orEmpty())
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            ResultadoActualizacion.Error("Error de red al buscar actualizaciones")
        }
    }

    private fun interpretar(cuerpo: String): ResultadoActualizacion {
        val release = try {
            json.decodeFromString<ReleaseGithubDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoActualizacion.Error("Respuesta inválida de GitHub")
        } catch (_: IllegalArgumentException) {
            return ResultadoActualizacion.Error("Respuesta inválida de GitHub")
        }
        val version = VersionApp.analizar(release.etiqueta)
            ?: return ResultadoActualizacion.Error("Versión publicada no válida")
        if (version <= versionInstalada) return ResultadoActualizacion.AlDia

        val apk = release.assets
            .firstOrNull { it.name?.endsWith(".apk", ignoreCase = true) == true }
            ?.aApkValido()
            ?: return ResultadoActualizacion.Error("La versión publicada no tiene un APK válido")
        return ResultadoActualizacion.Disponible(
            version = version,
            novedades = release.body.orEmpty(),
            fecha = release.publicadoEn?.let { analizarFecha(it) },
            apk = apk,
        )
    }

    private fun analizarFecha(texto: String): Instant? = try {
        Instant.parse(texto)
    } catch (_: DateTimeParseException) {
        null
    }

    companion object {
        const val URL_ULTIMA_RELEASE =
            "https://api.github.com/repos/Rumplestinki/purpura-tv/releases/latest"
        const val PREFIJO_DESCARGA =
            "https://github.com/Rumplestinki/purpura-tv/releases/download/"
        private val PATRON_DIGEST = Regex("""sha256:([0-9a-fA-F]{64})""")

        /** Solo vale con `digest` SHA-256 y URL del propio repositorio. */
        private fun AssetGithubDto.aApkValido(): ApkPublicado? {
            val nombre = name?.takeIf { it.endsWith(".apk", ignoreCase = true) } ?: return null
            val url = urlDescarga?.takeIf { it.startsWith(PREFIJO_DESCARGA) && it.length > PREFIJO_DESCARGA.length && ".." !in it }
                ?: return null
            val sha = PATRON_DIGEST.matchEntire(digest.orEmpty())?.groupValues?.get(1) ?: return null
            val tamano = size?.takeIf { it > 0 } ?: return null
            return ApkPublicado(nombre = nombre, tamano = tamano, url = url, sha256 = sha.lowercase())
        }
    }
}
