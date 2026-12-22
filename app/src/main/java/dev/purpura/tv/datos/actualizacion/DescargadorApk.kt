package dev.purpura.tv.datos.actualizacion

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Baja el APK a una carpeta propia y comprueba tamaño, SHA-256, paquete y `versionCode`
 * antes de entregarlo. Ante cualquier fallo o cancelación borra lo descargado.
 */
class DescargadorApk(
    cliente: OkHttpClient,
    private val carpeta: File,
    private val inspector: InspectorApk,
    private val paqueteEsperado: String,
    private val versionCodeInstalado: Long,
    /** Qué direcciones se aceptan, también tras cada redirección. */
    private val urlPermitida: (HttpUrl) -> Boolean = HttpUrl::isHttps,
) : FuenteApk {

    // Las redirecciones se siguen a mano para comprobar cada salto.
    private val cliente = cliente.newBuilder().followRedirects(false).followSslRedirects(false).build()

    override suspend fun obtener(
        apk: ApkPublicado,
        alProgresar: (Int) -> Unit,
        alComprobar: () -> Unit,
    ): ResultadoDescarga = withContext(Dispatchers.IO) {
        val destino = File(carpeta, NOMBRE_ARCHIVO)
        try {
            val resultado = descargar(apk, destino, alProgresar, alComprobar)
            if (resultado is ResultadoDescarga.Fallo) destino.delete()
            resultado
        } catch (e: CancellationException) {
            destino.delete()
            throw e
        } catch (e: IOException) {
            destino.delete()
            ResultadoDescarga.Fallo(motivoDe(e))
        }
    }

    /** Borra los restos de descargas anteriores. */
    fun limpiar() {
        carpeta.listFiles()?.forEach { it.delete() }
    }

    private suspend fun descargar(
        apk: ApkPublicado,
        destino: File,
        alProgresar: (Int) -> Unit,
        alComprobar: () -> Unit,
    ): ResultadoDescarga {
        val inicio = apk.url.toHttpUrlOrNull()
        if (inicio == null || !urlPermitida(inicio) || apk.tamano <= 0L) {
            return ResultadoDescarga.Fallo(MotivoFallo.Otro)
        }
        if (!carpeta.isDirectory && !carpeta.mkdirs()) return ResultadoDescarga.Fallo(MotivoFallo.Otro)
        limpiar()
        if (carpeta.usableSpace < apk.tamano) return ResultadoDescarga.Fallo(MotivoFallo.SinEspacio)

        val respuesta = abrir(inicio) ?: return ResultadoDescarga.Fallo(MotivoFallo.Otro)
        val sha = respuesta.use { copiar(it, destino, apk.tamano, alProgresar) }
            ?: return ResultadoDescarga.Fallo(MotivoFallo.Danado)

        alComprobar()
        if (destino.length() != apk.tamano || !sha.equals(apk.sha256, ignoreCase = true)) {
            return ResultadoDescarga.Fallo(MotivoFallo.Danado)
        }
        val info = inspector.leer(destino)
        if (info == null || info.paquete != paqueteEsperado || info.versionCode <= versionCodeInstalado) {
            return ResultadoDescarga.Fallo(MotivoFallo.Danado)
        }
        return ResultadoDescarga.Listo(destino)
    }

    /** Sigue hasta [MAX_REDIRECCIONES] saltos, todos permitidos; `null` si no se llega a un 200. */
    private fun abrir(inicio: HttpUrl): Response? {
        var url = inicio
        repeat(MAX_REDIRECCIONES + 1) {
            val respuesta = cliente.newCall(
                Request.Builder().url(url).get().header("User-Agent", "PurpuraTV").build(),
            ).execute()
            if (respuesta.isSuccessful) return respuesta
            val siguiente = if (respuesta.isRedirect) respuesta.header("Location")?.let { respuesta.request.url.resolve(it) } else null
            respuesta.close()
            if (siguiente == null || !urlPermitida(siguiente)) return null
            url = siguiente
        }
        return null
    }

    /** Devuelve el SHA-256 en hexadecimal, o `null` si el servidor manda más de lo anunciado. */
    private suspend fun copiar(
        respuesta: Response,
        destino: File,
        esperado: Long,
        alProgresar: (Int) -> Unit,
    ): String? {
        val cuerpo = respuesta.body ?: throw IOException("Respuesta sin cuerpo")
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(TAMANO_BUFFER)
        var total = 0L
        var ultimo = -1
        alProgresar(0)
        cuerpo.byteStream().use { entrada ->
            destino.outputStream().use { salida ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val leidos = entrada.read(buffer)
                    if (leidos < 0) break
                    total += leidos
                    if (total > esperado) return null
                    digest.update(buffer, 0, leidos)
                    salida.write(buffer, 0, leidos)
                    val porcentaje = (total * 100 / esperado).toInt()
                    if (porcentaje != ultimo) {
                        ultimo = porcentaje
                        alProgresar(porcentaje)
                    }
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun motivoDe(e: IOException): MotivoFallo {
        val mensaje = e.message.orEmpty()
        return if (mensaje.contains("ENOSPC") || mensaje.contains("No space", ignoreCase = true)) {
            MotivoFallo.SinEspacio
        } else {
            MotivoFallo.SinConexion
        }
    }

    companion object {
        const val NOMBRE_ARCHIVO = "actualizacion.apk"
        const val NOMBRE_CARPETA = "actualizacion"
        private const val MAX_REDIRECCIONES = 5
        private const val TAMANO_BUFFER = 64 * 1024
    }
}
