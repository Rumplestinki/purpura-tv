package dev.purpura.tv.player.stream

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Locale
import kotlin.random.Random

/**
 * Resuelve directos, VODs y clips de Twitch replicando el flujo GQL + Usher de Streamlink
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

    override suspend fun resolver(origen: OrigenStream): ResultadoStream = when (origen) {
        is OrigenStream.Directo -> resolverDirecto(origen.login)
        is OrigenStream.Vod -> resolverVod(origen.id)
        is OrigenStream.Clip -> resolverClip(origen.id)
    }

    override suspend fun resolverDirecto(login: String): ResultadoStream {
        if (!REGEX_LOGIN.matches(login)) {
            return ResultadoStream.Error("Login de canal inválido")
        }
        val loginNormalizado = login.lowercase(Locale.ROOT)

        return withContext(Dispatchers.IO) {
            try {
                when (val resultadoToken = obtenerTokenAccesoDirecto(loginNormalizado)) {
                    is ResultadoToken.Ok -> consultarUsherDirecto(
                        login = loginNormalizado,
                        token = resultadoToken.value,
                        signature = resultadoToken.signature,
                    )

                    ResultadoToken.NoDisponible -> ResultadoStream.Desconectado
                    ResultadoToken.Restringido -> ResultadoStream.Restringido
                    is ResultadoToken.Error ->
                        ResultadoStream.Error(resultadoToken.motivo, resultadoToken.esDeRed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                ResultadoStream.Error("Error de red al resolver el directo (${e.javaClass.simpleName})", esDeRed = true)
            } catch (_: SerializationException) {
                ResultadoStream.Error("Respuesta JSON inválida desde Twitch")
            }
        }
    }

    private suspend fun resolverVod(id: String): ResultadoStream {
        val vodId = id.trim()
        if (!REGEX_VOD_ID.matches(vodId)) {
            return ResultadoStream.Error("Identificador de video inválido")
        }

        return withContext(Dispatchers.IO) {
            try {
                when (val resultadoToken = obtenerTokenAccesoVod(vodId)) {
                    is ResultadoToken.Ok -> consultarUsherVod(
                        vodId = vodId,
                        token = resultadoToken.value,
                        signature = resultadoToken.signature,
                    )

                    ResultadoToken.NoDisponible -> ResultadoStream.NoEncontrado
                    ResultadoToken.Restringido -> ResultadoStream.Restringido
                    is ResultadoToken.Error ->
                        ResultadoStream.Error(resultadoToken.motivo, resultadoToken.esDeRed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                ResultadoStream.Error("Error de red al resolver el video (${e.javaClass.simpleName})", esDeRed = true)
            } catch (_: SerializationException) {
                ResultadoStream.Error("Respuesta JSON inválida desde Twitch")
            }
        }
    }

    private suspend fun resolverClip(id: String): ResultadoStream {
        val slug = id.trim()
        if (!REGEX_CLIP_ID.matches(slug)) {
            return ResultadoStream.Error("Identificador de clip inválido")
        }

        return withContext(Dispatchers.IO) {
            try {
                consultarGqlClip(slug)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                ResultadoStream.Error("Error de red al resolver el clip (${e.javaClass.simpleName})", esDeRed = true)
            } catch (_: SerializationException) {
                ResultadoStream.Error("Respuesta JSON inválida desde Twitch")
            }
        }
    }

    private fun obtenerTokenAccesoDirecto(login: String): ResultadoToken {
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
        return ejecutarPeticionToken(carga, CLAVE_TOKEN_DIRECTO)
    }

    private fun obtenerTokenAccesoVod(vodId: String): ResultadoToken {
        val carga = PeticionPlaybackAccessToken(
            operationName = OPERACION_PLAYBACK_ACCESS_TOKEN,
            extensions = ExtensionesGql(
                persistedQuery = PersistedQueryGql(
                    version = VERSION_PERSISTED_QUERY,
                    sha256Hash = HASH_PLAYBACK_ACCESS_TOKEN,
                ),
            ),
            variables = VariablesPlaybackAccessToken(
                isLive = false,
                login = "",
                isVod = true,
                vodID = vodId,
                playerType = PLAYER_TYPE,
                platform = PLATFORM_GQL,
            ),
        )
        return ejecutarPeticionToken(carga, CLAVE_TOKEN_VOD)
    }

    private fun ejecutarPeticionToken(
        carga: PeticionPlaybackAccessToken,
        clave: String,
    ): ResultadoToken {
        val cuerpoJson = json.encodeToString(carga)
        val peticion = Request.Builder()
            .url(baseGql)
            .header(CABECERA_CLIENT_ID, CLIENT_ID)
            .post(cuerpoJson.toRequestBody(MEDIA_TYPE_JSON))
            .build()

        cliente.newCall(peticion).execute().use { respuesta ->
            if (!respuesta.isSuccessful) {
                return ResultadoToken.Error("Error HTTP ${respuesta.code} al solicitar token GQL", esDeRed = respuesta.code >= 500)
            }

            val cuerpo = respuesta.body.string()
            val respuestaGql = json.decodeFromString<RespuestaGqlPlaybackAccessToken>(cuerpo)

            val mensajeError = extraerErrorGql(respuestaGql.errors, respuestaGql.error, respuestaGql.message)
            if (!mensajeError.isNullOrBlank()) {
                return ResultadoToken.Error("Error GQL: $mensajeError")
            }

            // Solo un `null` explícito significa «no está en vivo». Si falta la clave o algún campo,
            // Twitch cambió la respuesta: decir «desconectado» en todos los canales sería falso.
            val elemento = respuestaGql.data?.get(clave)
                ?: return ResultadoToken.Error(MENSAJE_RESPUESTA_CAMBIADA)
            if (elemento is JsonNull) return ResultadoToken.NoDisponible

            val token = json.decodeFromJsonElement<TokenAccesoReproduccion>(elemento)
            if (estaRestringido(token)) {
                return ResultadoToken.Restringido
            }
            val value = token.value
            val signature = token.signature
            if (value.isNullOrBlank() || signature.isNullOrBlank()) {
                return ResultadoToken.Error(MENSAJE_RESPUESTA_CAMBIADA)
            }

            return ResultadoToken.Ok(value = value, signature = signature)
        }
    }

    private fun consultarUsherDirecto(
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
            when (respuesta.code) {
                403 -> return ResultadoStream.Restringido
                404 -> return ResultadoStream.Desconectado
            }
            if (!respuesta.isSuccessful) {
                return ResultadoStream.Error("Error HTTP ${respuesta.code} al consultar Usher", esDeRed = respuesta.code >= 500)
            }

            val contenidoPlaylist = respuesta.body.string()
            val variantes = ParserPlaylistMaestra.parsear(contenidoPlaylist)
            return ResultadoStream.Disponible(
                urlMaestra = urlUsher.toString(),
                variantes = variantes,
                formato = FormatoStream.HLS,
            )
        }
    }

    private fun consultarUsherVod(
        vodId: String,
        token: String,
        signature: String,
    ): ResultadoStream {
        val urlUsher = baseUsher.newBuilder()
            .addPathSegments("vod/$vodId.m3u8")
            .addQueryParameter("sig", signature)
            .addQueryParameter("token", token)
            .addQueryParameter("allow_source", "true")
            .addQueryParameter("allow_audio_only", "true")
            .addQueryParameter("playlist_include_framerate", "true")
            .addQueryParameter("player", PLAYER_USHER_VOD)
            .addQueryParameter("p", Random.nextInt(0, MAX_PARAM_ALEATORIO).toString())
            .build()

        val peticion = Request.Builder()
            .url(urlUsher)
            .get()
            .build()

        cliente.newCall(peticion).execute().use { respuesta ->
            when (respuesta.code) {
                403 -> return ResultadoStream.Restringido
                404 -> return ResultadoStream.NoEncontrado
            }
            if (!respuesta.isSuccessful) {
                return ResultadoStream.Error("Error HTTP ${respuesta.code} al consultar Usher", esDeRed = respuesta.code >= 500)
            }

            val contenidoPlaylist = respuesta.body.string()
            val variantes = ParserPlaylistMaestra.parsear(contenidoPlaylist)
            return ResultadoStream.Disponible(
                urlMaestra = urlUsher.toString(),
                variantes = variantes,
                formato = FormatoStream.HLS,
            )
        }
    }

    private fun consultarGqlClip(slug: String): ResultadoStream {
        val carga = PeticionClipAccessToken(
            operationName = OPERACION_VIDEO_ACCESS_TOKEN_CLIP,
            extensions = ExtensionesGql(
                persistedQuery = PersistedQueryGql(
                    version = VERSION_PERSISTED_QUERY,
                    sha256Hash = HASH_VIDEO_ACCESS_TOKEN_CLIP,
                ),
            ),
            variables = VariablesClipAccessToken(slug = slug),
        )

        val cuerpoJson = json.encodeToString(carga)
        val peticion = Request.Builder()
            .url(baseGql)
            .header(CABECERA_CLIENT_ID, CLIENT_ID)
            .post(cuerpoJson.toRequestBody(MEDIA_TYPE_JSON))
            .build()

        cliente.newCall(peticion).execute().use { respuesta ->
            if (!respuesta.isSuccessful) {
                return ResultadoStream.Error("Error HTTP ${respuesta.code} al solicitar token del clip", esDeRed = respuesta.code >= 500)
            }

            val cuerpo = respuesta.body.string()
            val respuestaGql = json.decodeFromString<RespuestaGqlClip>(cuerpo)

            val mensajeError = extraerErrorGql(respuestaGql.errors, respuestaGql.error, respuestaGql.message)
            if (!mensajeError.isNullOrBlank()) {
                return ResultadoStream.Error("Error GQL: $mensajeError")
            }

            val clip = respuestaGql.data?.clip ?: return ResultadoStream.NoEncontrado
            val tokenAcceso = clip.playbackAccessToken ?: return ResultadoStream.NoEncontrado
            if (estaRestringido(tokenAcceso)) {
                return ResultadoStream.Restringido
            }

            val token = tokenAcceso.value
            val signature = tokenAcceso.signature
            if (token.isNullOrBlank() || signature.isNullOrBlank()) {
                return ResultadoStream.NoEncontrado
            }

            val variantes = clip.videoQualities.orEmpty()
                .mapNotNull { calidad -> construirVarianteClip(calidad, signature, token) }
                .sortedWith(
                    compareByDescending<VarianteStream> { it.alto ?: 0 }
                        .thenByDescending { (it.fps ?: 0.0) >= 50.0 }
                        .thenByDescending { it.fps ?: 0.0 },
                )

            if (variantes.isEmpty()) {
                return ResultadoStream.NoEncontrado
            }

            return ResultadoStream.Disponible(
                urlMaestra = variantes.first().url,
                variantes = variantes,
                formato = FormatoStream.MP4,
            )
        }
    }

    private fun construirVarianteClip(
        calidad: CalidadClipGql,
        signature: String,
        token: String,
    ): VarianteStream? {
        val urlBase = calidad.sourceURL?.trim()?.takeIf { it.isNotBlank() }?.toHttpUrlOrNull()
            ?: return null
        val urlFirmada = urlBase.newBuilder()
            .addQueryParameter("sig", signature)
            .addQueryParameter("token", token)
            .build()
            .toString()

        val alto = calidad.quality?.trim()?.toIntOrNull()
        val fps = calidad.frameRate
        val nombre = when {
            alto != null && fps != null && fps >= 50.0 -> "${alto}p60"
            alto != null -> "${alto}p"
            !calidad.quality.isNullOrBlank() -> calidad.quality.trim()
            else -> "video"
        }

        return VarianteStream(
            nombre = nombre,
            ancho = null,
            alto = alto,
            bitrate = null,
            fps = fps,
            url = urlFirmada,
        )
    }

    private fun estaRestringido(token: TokenAccesoReproduccion): Boolean {
        if (token.authorization?.isForbidden == true) {
            return true
        }
        val valor = token.value?.trim().orEmpty()
        if (valor.startsWith("{")) {
            val interno = runCatching {
                json.decodeFromString<TokenValorInterno>(valor)
            }.getOrNull()
            if (interno?.authorization?.forbidden == true || interno?.authorization?.isForbidden == true) {
                return true
            }
        }
        return false
    }

    private fun extraerErrorGql(
        errors: List<ErrorGql>?,
        error: String?,
        message: String?,
    ): String? = errors?.firstOrNull()?.message
        ?: error?.let { err ->
            message?.let { msg -> "$err: $msg" } ?: err
        }

    private sealed interface ResultadoToken {
        data class Ok(val value: String, val signature: String) : ResultadoToken
        data object NoDisponible : ResultadoToken
        data object Restringido : ResultadoToken
        data class Error(val motivo: String, val esDeRed: Boolean = false) : ResultadoToken
    }

    companion object {
        val URL_GQL_PRODUCCION: HttpUrl = "https://gql.twitch.tv/gql".toHttpUrl()
        val URL_USHER_PRODUCCION: HttpUrl = "https://usher.ttvnw.net".toHttpUrl()

        const val CLIENT_ID = "kimne78kx3ncx6brgo4mv6wki5h1ko"
        const val OPERACION_PLAYBACK_ACCESS_TOKEN = "PlaybackAccessToken"
        const val HASH_PLAYBACK_ACCESS_TOKEN =
            "ed230aa1e33e07eebb8928504583da78a5173989fadfb1ac94be06a04f3cdbe9"
        const val OPERACION_VIDEO_ACCESS_TOKEN_CLIP = "VideoAccessToken_Clip"
        const val HASH_VIDEO_ACCESS_TOKEN_CLIP =
            "36b89d2507fce29e5ca551df756d27c1cfe079e2609642b4390aa4c35796eb11"
        const val VERSION_PERSISTED_QUERY = 1
        const val MENSAJE_RESPUESTA_CAMBIADA =
            "Twitch cambió algo y la app necesita actualizarse."

        private const val CLAVE_TOKEN_DIRECTO = "streamPlaybackAccessToken"
        private const val CLAVE_TOKEN_VOD = "videoPlaybackAccessToken"
        private const val CABECERA_CLIENT_ID = "Client-ID"
        private const val PLAYER_TYPE = "embed"
        private const val PLATFORM_GQL = "site"
        private const val PLATFORM_USHER = "web"
        private const val PLAYER_USHER_VOD = "twitchweb"
        private const val SUPPORTED_CODECS = "h264"
        private const val MAX_PARAM_ALEATORIO = 999_999

        private val REGEX_LOGIN = Regex("^[a-zA-Z0-9_]{1,25}$")
        private val REGEX_VOD_ID = Regex("^[0-9]{1,20}$")
        private val REGEX_CLIP_ID = Regex("^[a-zA-Z0-9_-]{1,128}$")
        private val MEDIA_TYPE_JSON = "application/json; charset=utf-8".toMediaType()
    }
}
