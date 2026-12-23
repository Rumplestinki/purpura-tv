package dev.purpura.tv.datos.chat

import android.content.Context
import dev.purpura.tv.R
import dev.purpura.tv.datos.auth.EstadoSesion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

sealed interface ResultadoEnvio {
    data object Enviado : ResultadoEnvio
    data object SinSesion : ResultadoEnvio
    data object SinPermiso : ResultadoEnvio
    data object DemasiadosMensajes : ResultadoEnvio

    /** Ya hay otro envío en curso: este no ha salido. */
    data object EnCurso : ResultadoEnvio
    data class Rechazado(val motivo: String) : ResultadoEnvio
    data class Error(val mensaje: String) : ResultadoEnvio
}

/** Textos en español; los motivos se indexan por el código de `drop_reason` de Twitch. */
class TextosEnvio(
    val textoVacio: String,
    val textoLargo: String,
    val motivoGenerico: String,
    val prohibido: String,
    val errorRed: String,
    val errorServidor: String,
    val motivos: Map<String, String> = emptyMap(),
) {
    companion object {
        fun desdeRecursos(contexto: Context): TextosEnvio {
            fun texto(id: Int) = contexto.getString(id)
            val duplicado = texto(R.string.enviar_chat_motivo_duplicado)
            val soloSeguidores = texto(R.string.enviar_chat_motivo_solo_seguidores)
            val automod = texto(R.string.enviar_chat_motivo_automod)
            return TextosEnvio(
                textoVacio = texto(R.string.enviar_chat_texto_vacio),
                textoLargo = texto(R.string.enviar_chat_texto_largo),
                motivoGenerico = texto(R.string.enviar_chat_motivo_generico),
                prohibido = texto(R.string.enviar_chat_prohibido),
                errorRed = texto(R.string.enviar_chat_error_red),
                errorServidor = texto(R.string.enviar_chat_error_servidor),
                motivos = mapOf(
                    "msg_duplicate" to duplicado,
                    "msg_slowmode" to texto(R.string.enviar_chat_motivo_modo_lento),
                    "msg_followersonly" to soloSeguidores,
                    "msg_followersonly_followed" to soloSeguidores,
                    "msg_followersonly_zero" to soloSeguidores,
                    "msg_subsonly" to texto(R.string.enviar_chat_motivo_solo_suscriptores),
                    "msg_emoteonly" to texto(R.string.enviar_chat_motivo_solo_emotes),
                    "msg_r9k" to texto(R.string.enviar_chat_motivo_mensaje_unico),
                    "msg_banned" to texto(R.string.enviar_chat_motivo_baneado),
                    "msg_timedout" to texto(R.string.enviar_chat_motivo_silenciado),
                    "msg_channel_suspended" to texto(R.string.enviar_chat_motivo_canal_suspendido),
                    "msg_verified_email" to texto(R.string.enviar_chat_motivo_email_sin_verificar),
                    "msg_rejected" to automod,
                    // Códigos documentados de drop_reason; los msg_* de arriba quedan de respaldo.
                    "user_banned" to texto(R.string.enviar_chat_motivo_baneado),
                    "user_warned" to texto(R.string.enviar_chat_motivo_aviso),
                    "user_timed_out" to texto(R.string.enviar_chat_motivo_silenciado),
                    "emote_only_mode" to texto(R.string.enviar_chat_motivo_solo_emotes),
                    "slow_mode" to texto(R.string.enviar_chat_motivo_modo_lento),
                    "followers_only_mode" to soloSeguidores,
                    "subs_only_mode" to texto(R.string.enviar_chat_motivo_solo_suscriptores),
                    "unique_mode" to texto(R.string.enviar_chat_motivo_mensaje_unico),
                    "verified_account" to texto(R.string.enviar_chat_motivo_cuenta_verificada),
                    "verified_phone_number" to texto(R.string.enviar_chat_motivo_telefono_verificado),
                    "channel_settings" to texto(R.string.enviar_chat_motivo_ajustes_canal),
                    "automod_held" to texto(R.string.enviar_chat_motivo_automod_retenido),
                    "msg_bad_characters" to texto(R.string.enviar_chat_motivo_caracteres),
                    "banned_email_alias" to texto(R.string.enviar_chat_motivo_correo_vetado),
                    "banned_phone_alias" to texto(R.string.enviar_chat_motivo_telefono_vetado),
                    "channel_suspended" to texto(R.string.enviar_chat_motivo_canal_suspendido),
                    "msg_rejected_mandatory" to automod,
                ),
            )
        }
    }
}

/**
 * Envía mensajes al chat con `POST helix/chat/messages`. Solo reintenta tras un 401 (una vez,
 * con el token renovado): ante cualquier otro fallo no se sabe si el mensaje salió y reenviarlo
 * podría duplicarlo.
 */
class EnviadorChat(
    private val cliente: OkHttpClient,
    private val clientId: String,
    private val estado: () -> EstadoSesion,
    private val token: suspend () -> String?,
    private val renovarToken: suspend (String) -> String?,
    private val textos: TextosEnvio,
    private val baseHelix: HttpUrl = BASE_HELIX_TWITCH.toHttpUrl(),
) {

    private val json = Json { ignoreUnknownKeys = true }
    private val idsCanal = ConcurrentHashMap<String, String>()
    private val envioEnCurso = AtomicBoolean(false)

    suspend fun enviar(canalLogin: String, texto: String): ResultadoEnvio {
        if (!envioEnCurso.compareAndSet(false, true)) return ResultadoEnvio.EnCurso
        try {
            return enviarSerializado(canalLogin, texto)
        } finally {
            envioEnCurso.set(false)
        }
    }

    private suspend fun enviarSerializado(canalLogin: String, texto: String): ResultadoEnvio {
        val sesion = estado() as? EstadoSesion.Conectado ?: return ResultadoEnvio.SinSesion
        if (!sesion.puedeEscribir) return ResultadoEnvio.SinPermiso

        val mensaje = normalizar(texto)
        if (mensaje.isEmpty()) return ResultadoEnvio.Rechazado(textos.textoVacio)
        if (mensaje.codePointCount(0, mensaje.length) > MAX_CARACTERES) {
            return ResultadoEnvio.Rechazado(textos.textoLargo)
        }
        val canal = canalLogin.trim().lowercase(Locale.ROOT)
        if (canal.isEmpty()) return ResultadoEnvio.Rechazado(textos.motivoGenerico)

        val inicial = token()?.takeIf { it.isNotBlank() } ?: return sinToken()
        val credencial = Credencial(inicial)

        val idCanal = idsCanal[canal] ?: when (val paso = conRenovacion(credencial) { buscarIdCanal(it, canal) }) {
            is Paso.Ok -> paso.valor.also { idsCanal[canal] = it }
            is Paso.Fin -> return paso.resultado
            Paso.NoAutorizado -> return ResultadoEnvio.SinSesion
        }

        return when (val paso = conRenovacion(credencial) { enviarMensaje(it, idCanal, sesion.userId, mensaje) }) {
            is Paso.Ok -> paso.valor
            is Paso.Fin -> paso.resultado
            Paso.NoAutorizado -> ResultadoEnvio.SinSesion
        }
    }

    // Sin token pero con la sesión abierta: Twitch no contestó, no es que haya caducado.
    private fun sinToken(): ResultadoEnvio =
        if (estado() is EstadoSesion.Conectado) ResultadoEnvio.Error(textos.errorRed) else ResultadoEnvio.SinSesion

    private fun normalizar(texto: String): String =
        texto.replace(SALTOS_DE_LINEA, " ").trim()

    private suspend fun <T> conRenovacion(
        credencial: Credencial,
        bloque: suspend (String) -> Paso<T>,
    ): Paso<T> {
        val primero = bloque(credencial.token)
        if (primero !is Paso.NoAutorizado) return primero
        if (credencial.renovado) return primero
        credencial.renovado = true
        val nuevo = renovarToken(credencial.token)?.takeIf { it.isNotBlank() }
            ?: return Paso.Fin(sinToken())
        credencial.token = nuevo
        return bloque(nuevo)
    }

    private suspend fun buscarIdCanal(accessToken: String, canal: String): Paso<String> {
        val url = baseHelix.newBuilder().addPathSegment("users").addQueryParameter("login", canal).build()
        val peticion = peticionBase(url, accessToken).get().build()
        val respuesta = ejecutar(peticion) ?: return Paso.Fin(ResultadoEnvio.Error(textos.errorRed))
        return when {
            respuesta.codigo == 401 -> Paso.NoAutorizado
            respuesta.codigo == 429 -> Paso.Fin(ResultadoEnvio.DemasiadosMensajes)
            respuesta.codigo !in 200..299 -> Paso.Fin(ResultadoEnvio.Error(textos.errorServidor))
            else -> {
                val id = decodificar<RespuestaUsuariosDto>(respuesta.cuerpo)?.data?.firstOrNull()?.id
                if (id.isNullOrBlank()) Paso.Fin(ResultadoEnvio.Rechazado(textos.motivoGenerico)) else Paso.Ok(id)
            }
        }
    }

    private suspend fun enviarMensaje(
        accessToken: String,
        idCanal: String,
        idRemitente: String,
        mensaje: String,
    ): Paso<ResultadoEnvio> {
        val cuerpo = cuerpoUnicoIntento(
            json.encodeToString(CuerpoEnvioDto(idCanal, idRemitente, mensaje)).toRequestBody(JSON_MEDIA_TYPE),
        )
        val url = baseHelix.newBuilder().addPathSegments("chat/messages").build()
        val peticion = peticionBase(url, accessToken).post(cuerpo).build()
        val respuesta = ejecutar(peticion) ?: return Paso.Fin(ResultadoEnvio.Error(textos.errorRed))
        return when (respuesta.codigo) {
            401 -> Paso.NoAutorizado
            403 -> Paso.Fin(ResultadoEnvio.Rechazado(textos.prohibido))
            422 -> Paso.Fin(ResultadoEnvio.Rechazado(textos.textoLargo))
            429 -> Paso.Fin(ResultadoEnvio.DemasiadosMensajes)
            in 200..299 -> Paso.Ok(interpretarEnvio(respuesta.cuerpo))
            in 400..499 -> Paso.Fin(ResultadoEnvio.Rechazado(textos.motivoGenerico))
            else -> Paso.Fin(ResultadoEnvio.Error(textos.errorServidor))
        }
    }

    // Un 200 no garantiza el envío: hay que mirar is_sent y drop_reason.
    private fun interpretarEnvio(cuerpo: String): ResultadoEnvio {
        val dato = decodificar<RespuestaEnvioDto>(cuerpo)?.data?.firstOrNull()
            ?: return ResultadoEnvio.Error(textos.errorServidor)
        if (dato.isSent) return ResultadoEnvio.Enviado
        val codigo = dato.dropReason?.code?.trim()?.lowercase(Locale.ROOT)
        return ResultadoEnvio.Rechazado(textos.motivos[codigo] ?: textos.motivoGenerico)
    }

    /**
     * OkHttp reenvía solo un POST repetible si la conexión se corta, y el mensaje podría salir
     * dos veces. Con isOneShot solo reintenta si todavía no se envió nada.
     */
    private fun cuerpoUnicoIntento(base: RequestBody): RequestBody = object : RequestBody() {
        override fun contentType() = base.contentType()
        override fun contentLength() = base.contentLength()
        override fun writeTo(sink: BufferedSink) = base.writeTo(sink)
        override fun isOneShot() = true
    }

    private fun peticionBase(url: HttpUrl, accessToken: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("Client-Id", clientId)
            .header("Authorization", "Bearer $accessToken")

    private inline fun <reified T> decodificar(cuerpo: String): T? = try {
        json.decodeFromString<T>(cuerpo)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Devuelve null ante un fallo de red. */
    private suspend fun ejecutar(peticion: Request): RespuestaHttp? =
        withContext(Dispatchers.IO) {
            val llamada = cliente.newCall(peticion)
            try {
                llamada.execute().use { RespuestaHttp(it.code, it.body.string()) }
            } catch (e: CancellationException) {
                llamada.cancel()
                throw e
            } catch (_: IOException) {
                null
            }
        }

    private class Credencial(var token: String, var renovado: Boolean = false)

    private data class RespuestaHttp(val codigo: Int, val cuerpo: String)

    private sealed interface Paso<out T> {
        data class Ok<T>(val valor: T) : Paso<T>
        data class Fin(val resultado: ResultadoEnvio) : Paso<Nothing>
        data object NoAutorizado : Paso<Nothing>
    }

    @Serializable
    private data class CuerpoEnvioDto(
        @SerialName("broadcaster_id") val broadcasterId: String,
        @SerialName("sender_id") val senderId: String,
        @SerialName("message") val message: String,
    )

    @Serializable
    private data class RespuestaEnvioDto(val data: List<DatoEnvioDto>? = null)

    @Serializable
    private data class DatoEnvioDto(
        @SerialName("is_sent") val isSent: Boolean = false,
        @SerialName("drop_reason") val dropReason: MotivoDescarteDto? = null,
    )

    @Serializable
    private data class MotivoDescarteDto(val code: String? = null)

    @Serializable
    private data class RespuestaUsuariosDto(val data: List<UsuarioDto>? = null)

    @Serializable
    private data class UsuarioDto(val id: String? = null)

    companion object {
        const val BASE_HELIX_TWITCH = "https://api.twitch.tv/helix/"
        const val MAX_CARACTERES = 500
        private val SALTOS_DE_LINEA = Regex("\r\n|\r|\n")
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}
