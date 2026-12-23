package dev.purpura.tv.datos.chat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Pide los mensajes recientes de un canal a recent-messages.robotty.de.
 *
 * Privacidad: el servicio solo recibe el nombre del canal. La petición no lleva
 * token, Client ID, login ni cabeceras propias, y no se guarda nada en disco.
 */
class HistorialChat(
    private val cliente: OkHttpClient,
    private val activado: () -> Boolean,
    private val urlBase: String = URL_BASE,
    private val limiteTotalMs: Long = LIMITE_TOTAL_MS,
    private val dispatcherIo: CoroutineDispatcher = Dispatchers.IO,
) {
    @Serializable
    private data class Respuesta(
        val messages: List<String>? = null,
        val error: String? = null,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /** Líneas IRC en bruto, de la más antigua a la más nueva. Vacía ante cualquier fallo. */
    suspend fun cargar(canal: String): List<String> {
        if (!esCanalValido(canal)) return emptyList()
        return try {
            withContext(dispatcherIo) {
                if (!activado()) return@withContext emptyList()
                val respuesta = pedir(canal) ?: return@withContext emptyList()
                if (respuesta.error != null) return@withContext emptyList()
                respuesta.messages.orEmpty()
                    .filter { it.isNotBlank() }
                    .takeLast(LIMITE_MENSAJES)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Mensajes y avisos de `USERNOTICE` ya parseados y marcados como históricos. */
    suspend fun cargarMensajes(
        canal: String,
        buscarEmote: (String) -> Segmento.Emote? = { null },
        buscarBits: (String) -> Segmento.Bits? = { null },
        miLogin: String? = null,
    ): List<MensajeChat> = parsearLineas(cargar(canal), buscarEmote, buscarBits, miLogin)

    private suspend fun pedir(canal: String): Respuesta? {
        val url = "${urlBase.trimEnd('/')}/$canal?limit=$LIMITE_MENSAJES" +
            "&hide_moderated_messages=true&hide_moderation_messages=true"
        val peticion = Request.Builder().url(url).build()
        val llamada = cliente.newBuilder()
            .callTimeout(limiteTotalMs, TimeUnit.MILLISECONDS)
            .build()
            .newCall(peticion)
        val texto = suspendCancellableCoroutine<String?> { continuacion ->
            continuacion.invokeOnCancellation { llamada.cancel() }
            llamada.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuacion.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val cuerpo = response.use { leerCuerpo(it) }
                    continuacion.resume(cuerpo)
                }
            })
        } ?: return null
        return try {
            json.decodeFromString<Respuesta>(texto)
        } catch (_: Exception) {
            null
        }
    }

    private fun leerCuerpo(respuesta: Response): String? = try {
        val cuerpo = respuesta.body
        if (!respuesta.isSuccessful) {
            null
        } else {
            val fuente = cuerpo.source()
            fuente.request(MAX_BYTES + 1)
            if (fuente.buffer.size > MAX_BYTES) null else fuente.buffer.readUtf8()
        }
    } catch (_: IOException) {
        null
    }

    companion object {
        const val URL_BASE = "https://recent-messages.robotty.de/api/v2/recent-messages"
        const val LIMITE_MENSAJES = 80
        const val LIMITE_TOTAL_MS = 6_000L
        private const val MAX_BYTES = 2L * 1024 * 1024
        private const val LONGITUD_MAX_CANAL = 25

        internal fun esCanalValido(canal: String): Boolean =
            canal.isNotEmpty() &&
                canal.length <= LONGITUD_MAX_CANAL &&
                canal.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' }

        internal fun parsearLineas(
            lineas: List<String>,
            buscarEmote: (String) -> Segmento.Emote? = { null },
            buscarBits: (String) -> Segmento.Bits? = { null },
            miLogin: String? = null,
            filtroRegalos: FiltroRegalosMultiples = FiltroRegalosMultiples(),
        ): List<MensajeChat> {
            return lineas.mapNotNull { linea ->
                try {
                    when (val parseado = ParserIrc.parsear(linea, buscarEmote, buscarBits, miLogin)) {
                        is MensajeIrc.PrivMsg -> parseado.mensaje.copy(esHistorico = true)
                        is MensajeIrc.UserNotice -> {
                            if (filtroRegalos.debeEmitir(parseado)) {
                                parseado.mensaje.copy(esHistorico = true)
                            } else {
                                null
                            }
                        }
                        else -> null
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
        }
    }
}
