package dev.purpura.tv.datos.chat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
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
 *
 * El servicio es gratuito y de terceros: cada canal se pide como mucho una vez por
 * [INTERVALO_MINIMO_MS]. Quien vuelva antes recibe la misma respuesta.
 */
class HistorialChat(
    private val cliente: OkHttpClient,
    private val activado: () -> Boolean,
    private val urlBase: String = URL_BASE,
    private val limiteTotalMs: Long = LIMITE_TOTAL_MS,
    private val dispatcherIo: CoroutineDispatcher = Dispatchers.IO,
    private val ahoraMs: () -> Long = { System.nanoTime() / NANOS_POR_MS },
) {
    private class Peticion(val pedidaEnMs: Long, val lineas: Deferred<List<String>>)

    /** Aparte de quien llama: salir del canal a medias no gasta en balde la petición del minuto. */
    private val alcance = CoroutineScope(SupervisorJob() + dispatcherIo)
    private val recientes = HashMap<String, Peticion>()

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

    /**
     * Líneas IRC en bruto, de la más antigua a la más nueva. Vacía ante cualquier fallo.
     *
     * Con [trasUnCorte] pide más mensajes e incluye los moderados, marcados, para saber cuáles
     * hay que quitar de la pantalla.
     */
    suspend fun cargar(canal: String, trasUnCorte: Boolean = false): List<String> {
        if (!esCanalValido(canal)) return emptyList()
        return try {
            withContext(dispatcherIo) {
                if (activado()) lineasDelMinuto(canal, trasUnCorte).await() else emptyList()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Lo que falta para poder pedir [canal] otra vez; 0 si ya se puede. */
    fun esperaParaPedir(canal: String): Long = synchronized(recientes) {
        val anterior = recientes[canal] ?: return@synchronized 0L
        (INTERVALO_MINIMO_MS - (ahoraMs() - anterior.pedidaEnMs)).coerceAtLeast(0L)
    }

    private fun lineasDelMinuto(canal: String, trasUnCorte: Boolean): Deferred<List<String>> =
        synchronized(recientes) {
            val ahora = ahoraMs()
            recientes.values.removeAll { ahora - it.pedidaEnMs >= INTERVALO_MINIMO_MS }
            recientes.getOrPut(canal) {
                Peticion(ahora, alcance.async { pedirLineas(canal, trasUnCorte) })
            }.lineas
        }

    private suspend fun pedirLineas(canal: String, trasUnCorte: Boolean): List<String> = try {
        val limite = if (trasUnCorte) LIMITE_TRAS_CORTE else LIMITE_MENSAJES
        val respuesta = pedir(canal, limite, ocultarModerados = !trasUnCorte)
        if (respuesta == null || respuesta.error != null) {
            emptyList()
        } else {
            respuesta.messages.orEmpty().filter { it.isNotBlank() }.takeLast(limite)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    /** Mensajes y avisos de `USERNOTICE` ya parseados y marcados como históricos. */
    suspend fun cargarMensajes(
        canal: String,
        buscarEmote: (String) -> Segmento.Emote? = { null },
        buscarBits: (String) -> Segmento.Bits? = { null },
        miLogin: String? = null,
    ): List<MensajeChat> = parsearLineas(cargar(canal), buscarEmote, buscarBits, miLogin)

    private suspend fun pedir(canal: String, limite: Int, ocultarModerados: Boolean): Respuesta? {
        val url = "${urlBase.trimEnd('/')}/$canal?limit=$limite" +
            "&hide_moderated_messages=$ocultarModerados&hide_moderation_messages=true"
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

        /** Los que caben en el chat: en uno rápido, 80 no llegan a cubrir el corte. */
        const val LIMITE_TRAS_CORTE = 150
        const val INTERVALO_MINIMO_MS = 60_000L
        const val LIMITE_TOTAL_MS = 6_000L
        private const val MAX_BYTES = 2L * 1024 * 1024
        private const val LONGITUD_MAX_CANAL = 25
        private const val NANOS_POR_MS = 1_000_000L
        private const val ETIQUETA_MODERADO = "rm-deleted"

        internal fun esCanalValido(canal: String): Boolean =
            canal.isNotEmpty() &&
                canal.length <= LONGITUD_MAX_CANAL &&
                canal.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' }

        private fun estaModerada(tags: Map<String, String>): Boolean = tags[ETIQUETA_MODERADO] == "1"

        /** Mensajes que el servicio marca de forma expresa como retirados por la moderación. */
        internal fun idsModerados(lineas: List<String>): Set<String> = lineas.mapNotNullTo(HashSet()) { linea ->
            val tags = ParserIrc.parsearLinea(linea)?.tags.orEmpty()
            tags["id"]?.takeIf { it.isNotBlank() && estaModerada(tags) }
        }

        internal fun parsearLineas(
            lineas: List<String>,
            buscarEmote: (String) -> Segmento.Emote? = { null },
            buscarBits: (String) -> Segmento.Bits? = { null },
            miLogin: String? = null,
            filtroRegalos: FiltroRegalosMultiples = FiltroRegalosMultiples(),
        ): List<MensajeChat> {
            return lineas.mapNotNull { linea ->
                try {
                    // Solo se parsea dos veces la línea que puede llevar la marca
                    if (ETIQUETA_MODERADO in linea &&
                        estaModerada(ParserIrc.parsearLinea(linea)?.tags.orEmpty())
                    ) {
                        return@mapNotNull null
                    }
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
