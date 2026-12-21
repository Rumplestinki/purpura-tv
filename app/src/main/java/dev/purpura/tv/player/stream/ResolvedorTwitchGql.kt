package dev.purpura.tv.player.stream

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Locale
import kotlin.random.Random

/**
 * Resuelve directos de Twitch replicando el flujo GQL + Usher de Streamlink
 * (referencia: streamlink 8.6.3, commit 35e8cc360db9d5e78e6863dce096c7e92f1a63b9).
 */
class ResolvedorTwitchGql(
    private val cliente: OkHttpClient,
    private val baseGql: HttpUrl = URL_GQL_PRODUCCION,
    private val baseUsher: HttpUrl = URL_USHER_PRODUCCION,
) : StreamResolver {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override suspend fun resolverDirecto(login: String): ResultadoStream {
        if (!REGEX_LOGIN.matches(login)) {
            return ResultadoStream.Error("Login de canal inválido")
        }
        val loginNormalizado = login.lowercase(Locale.ROOT)

        return withContext(Dispatchers.IO) {
            try {
                when (val resultadoToken = obtenerTokenAcceso(loginNormalizado)) {
                    is ResultadoToken.Ok -> consultarUsher(
                        login = loginNormalizado,
                        token = resultadoToken.value,
                        signature = resultadoToken.signature,
                    )

                    ResultadoToken.Desconectado -> ResultadoStream.Desconectado
                    is ResultadoToken.Error -> ResultadoStream.Error(resultadoToken.motivo)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                ResultadoStream.Error("Error de red al resolver el directo (${e.javaClass.simpleName})")
            } catch (_: SerializationException) {
                ResultadoStream.Error("Respuesta JSON inválida desde Twitch")
            }
        }
    }

    private fun obtenerTokenAcceso(login: String): ResultadoToken {
        val carga = PeticionPlaybackAccessToken(
            operationName = OPERACION_PLAYBACK_ACCESS_TOKEN,
            extensions = ExtensionesGql(
                persistedQuery = PersistedQueryGql(
                    version = VERSION_PERSISTED_QUERY,
                    sha256Hash = HASH_PLAYBACK_ACCESS_TOKEN,
                ),
            ),
            variables = VariablesPlaybackAccessToken(
                isLive = true,
                login = login,
                isVod = false,
                vodID = "",
                playerType = PLAYER_TYPE,
                platform = PLATFORM_GQL,
            ),
        )

        val cuerpoJson = json.encodeToString(carga)
        val peticion = Request.Builder()
            .url(baseGql)
            .header(CABECERA_CLIENT_ID, CLIENT_ID)
            .post(cuerpoJson.toRequestBody(MEDIA_TYPE_JSON))
            .build()

        cliente.newCall(peticion).execute().use { respuesta ->
            if (!respuesta.isSuccessful) {
                return ResultadoToken.Error("Error HTTP ${respuesta.code} al solicitar token GQL")
            }

            val cuerpo = respuesta.body.string()
            val respuestaGql = json.decodeFromString<RespuestaGqlPlaybackAccessToken>(cuerpo)

            val mensajeError = respuestaGql.errors?.firstOrNull()?.message
                ?: respuestaGql.error?.let { err ->
                    respuestaGql.message?.let { msg -> "$err: $msg" } ?: err
                }
            if (!mensajeError.isNullOrBlank()) {
                return ResultadoToken.Error("Error GQL: $mensajeError")
            }

            val datos = respuestaGql.data
                ?: return ResultadoToken.Error("Respuesta GQL sin campo data")

            val token = datos.streamPlaybackAccessToken
            val value = token?.value
            val signature = token?.signature
            if (value.isNullOrBlank() || signature.isNullOrBlank()) {
                return ResultadoToken.Desconectado
            }

            return ResultadoToken.Ok(value = value, signature = signature)
        }
    }

    private fun consultarUsher(
        login: String,
        token: String,
        signature: String,
    ): ResultadoStream {
        val urlUsher = baseUsher.newBuilder()
            .addPathSegments("api/v2/channel/hls/$login.m3u8")
            .addQueryParameter("platform", PLATFORM_USHER)
            .addQueryParameter("p", Random.nextInt(0, MAX_PARAM_ALEATORIO).toString())
            .addQueryParameter("allow_source", "true")
            .addQueryParameter("allow_audio_only", "true")
            .addQueryParameter("playlist_include_framerate", "true")
            .addQueryParameter("multigroup_video", "true")
            .addQueryParameter("supported_codecs", SUPPORTED_CODECS)
            .addQueryParameter("fast_bread", "true")
            .addQueryParameter("sig", signature)
            .addQueryParameter("token", token)
            .build()

        val peticion = Request.Builder()
            .url(urlUsher)
            .get()
            .build()

        cliente.newCall(peticion).execute().use { respuesta ->
            if (respuesta.code == 404) {
                return ResultadoStream.Desconectado
            }
            if (!respuesta.isSuccessful) {
                return ResultadoStream.Error("Error HTTP ${respuesta.code} al consultar Usher")
            }

            val contenidoPlaylist = respuesta.body.string()
            val variantes = ParserPlaylistMaestra.parsear(contenidoPlaylist)
            return ResultadoStream.Disponible(
                urlMaestra = urlUsher.toString(),
                variantes = variantes,
            )
        }
    }

    private sealed interface ResultadoToken {
        data class Ok(val value: String, val signature: String) : ResultadoToken
        data object Desconectado : ResultadoToken
        data class Error(val motivo: String) : ResultadoToken
    }

    companion object {
        val URL_GQL_PRODUCCION: HttpUrl = "https://gql.twitch.tv/gql".toHttpUrl()
        val URL_USHER_PRODUCCION: HttpUrl = "https://usher.ttvnw.net".toHttpUrl()

        const val CLIENT_ID = "kimne78kx3ncx6brgo4mv6wki5h1ko"
        const val OPERACION_PLAYBACK_ACCESS_TOKEN = "PlaybackAccessToken"
        const val HASH_PLAYBACK_ACCESS_TOKEN =
            "ed230aa1e33e07eebb8928504583da78a5173989fadfb1ac94be06a04f3cdbe9"
        const val VERSION_PERSISTED_QUERY = 1

        private const val CABECERA_CLIENT_ID = "Client-ID"
        private const val PLAYER_TYPE = "embed"
        private const val PLATFORM_GQL = "site"
        private const val PLATFORM_USHER = "web"
        private const val SUPPORTED_CODECS = "h264"
        private const val MAX_PARAM_ALEATORIO = 999_999

        private val REGEX_LOGIN = Regex("^[a-zA-Z0-9_]{1,25}$")
        private val MEDIA_TYPE_JSON = "application/json; charset=utf-8".toMediaType()
    }
}
