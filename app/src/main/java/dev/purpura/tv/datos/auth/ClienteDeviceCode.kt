package dev.purpura.tv.datos.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import kotlin.time.TimeSource

class ClienteDeviceCode(
    private val cliente: OkHttpClient,
    private val clientId: String,
    private val baseId: HttpUrl = BASE_ID_TWITCH.toHttpUrl(),
    private val esperar: suspend (Long) -> Unit = { delay(it) },
) {

    private val json = Json {
        ignoreUnknownKeys = true
    }

    suspend fun iniciar(scopes: List<String>): ResultadoInicio {
        if (clientId.isBlank()) {
            return ResultadoInicio.Error("Client ID no configurado")
        }

        val scopesLimpios = scopes.map { it.trim() }.filter { it.isNotEmpty() }
        val cuerpoFormulario = FormBody.Builder()
            .add("client_id", clientId)
            .add("scopes", scopesLimpios.joinToString(" "))
            .build()

        val url = construirUrl("oauth2", "device")
        val peticion = Request.Builder()
            .url(url)
            .post(cuerpoFormulario)
            .build()

        val respuesta = try {
            ejecutarPeticion(peticion)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            return ResultadoInicio.Error("Error de red al iniciar el flujo de dispositivo")
        }

        if (respuesta.codigo !in 200..299) {
            return ResultadoInicio.Error("Error HTTP ${respuesta.codigo} al iniciar autorización")
        }

        val dto = try {
            json.decodeFromString<RespuestaDeviceDto>(respuesta.cuerpo)
        } catch (_: SerializationException) {
            return ResultadoInicio.Error("Respuesta inválida al iniciar autorización")
        } catch (_: IllegalArgumentException) {
            return ResultadoInicio.Error("Respuesta inválida al iniciar autorización")
        }

        if (dto.deviceCode.isBlank() || dto.userCode.isBlank() || dto.verificationUri.isBlank()) {
            return ResultadoInicio.Error("Datos incompletos en la respuesta de autorización")
        }

        return CodigoDispositivo(
            deviceCode = dto.deviceCode,
            userCode = dto.userCode,
            verificationUri = dto.verificationUri,
            expiraEnSeg = dto.expiresIn,
            intervaloSeg = dto.interval,
            scopes = scopesLimpios,
        )
    }

    suspend fun esperarAutorizacion(codigo: CodigoDispositivo): ResultadoAutorizacion {
        if (clientId.isBlank()) {
            return ResultadoAutorizacion.Error("Client ID no configurado")
        }
        if (codigo.deviceCode.isBlank() || codigo.expiraEnSeg <= 0) {
            return ResultadoAutorizacion.Expirado
        }

        var intervaloSeg = codigo.intervaloSeg.coerceAtLeast(1)
        var esperadoMs = 0L
        val limiteMs = codigo.expiraEnSeg.toLong() * 1_000L
        val inicio = TimeSource.Monotonic.markNow()

        while (true) {
            currentCoroutineContext().ensureActive()

            when (val paso = consultarTokenDispositivo(codigo)) {
                is PasoSondeo.Terminado -> return paso.resultado
                PasoSondeo.Pendiente -> Unit
                PasoSondeo.ReducirVelocidad -> intervaloSeg += INCREMENTO_SLOW_DOWN_SEG
            }

            // Sin red cada consulta también tarda: cuenta el tiempo real, no solo las esperas.
            val transcurridoMs = maxOf(esperadoMs, inicio.elapsedNow().inWholeMilliseconds)
            val esperaMs = intervaloSeg.toLong() * 1_000L
            if (transcurridoMs + esperaMs > limiteMs) {
                return ResultadoAutorizacion.Expirado
            }
            esperar(esperaMs)
            esperadoMs += esperaMs
        }
    }

    suspend fun refrescar(refreshToken: String): ResultadoAutorizacion {
        if (clientId.isBlank()) {
            return ResultadoAutorizacion.Error("Client ID no configurado")
        }
        if (refreshToken.isBlank()) {
            return ResultadoAutorizacion.SesionInvalida
        }

        val cuerpoFormulario = FormBody.Builder()
            .add("client_id", clientId)
            .add("grant_type", GRANT_TYPE_REFRESH_TOKEN)
            .add("refresh_token", refreshToken)
            .build()

        val peticion = Request.Builder()
            .url(construirUrl("oauth2", "token"))
            .post(cuerpoFormulario)
            .build()

        val respuesta = try {
            ejecutarPeticion(peticion)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            return ResultadoAutorizacion.Error("Error de red al refrescar la sesión")
        }

        if (respuesta.codigo == 400 || respuesta.codigo == 401) {
            return ResultadoAutorizacion.SesionInvalida
        }
        if (respuesta.codigo !in 200..299) {
            return ResultadoAutorizacion.Error("Error HTTP ${respuesta.codigo} al refrescar la sesión")
        }

        return decodificarTokens(respuesta.cuerpo, refreshRespaldo = refreshToken)
    }

    suspend fun validar(accessToken: String): ResultadoValidacion {
        if (accessToken.isBlank()) {
            return ResultadoValidacion.Invalido
        }

        val peticion = Request.Builder()
            .url(construirUrl("oauth2", "validate"))
            .get()
            .header("Authorization", "OAuth $accessToken")
            .build()

        val respuesta = try {
            ejecutarPeticion(peticion)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            return ResultadoValidacion.Error("Error de red al validar la sesión")
        }

        if (respuesta.codigo == 401) {
            return ResultadoValidacion.Invalido
        }
        if (respuesta.codigo !in 200..299) {
            return ResultadoValidacion.Error("Error HTTP ${respuesta.codigo} al validar la sesión")
        }

        val dto = try {
            json.decodeFromString<RespuestaValidacionDto>(respuesta.cuerpo)
        } catch (_: SerializationException) {
            return ResultadoValidacion.Error("Respuesta inválida al validar la sesión")
        } catch (_: IllegalArgumentException) {
            return ResultadoValidacion.Error("Respuesta inválida al validar la sesión")
        }

        val login = dto.login.orEmpty()
        val userId = dto.userId.orEmpty()
        if (login.isBlank() || userId.isBlank()) {
            return ResultadoValidacion.Error("Datos incompletos al validar la sesión")
        }

        return ResultadoValidacion.Valido(
            login = login,
            userId = userId,
            expiraEnSeg = dto.expiresIn,
            scopes = dto.scopes.orEmpty(),
        )
    }

    private suspend fun consultarTokenDispositivo(codigo: CodigoDispositivo): PasoSondeo {
        val builder = FormBody.Builder()
            .add("client_id", clientId)
            .add("device_code", codigo.deviceCode)
            .add("grant_type", GRANT_TYPE_DEVICE_CODE)

        val scopesLimpios = codigo.scopes.map { it.trim() }.filter { it.isNotEmpty() }
        if (scopesLimpios.isNotEmpty()) {
            builder.add("scopes", scopesLimpios.joinToString(" "))
        }

        val peticion = Request.Builder()
            .url(construirUrl("oauth2", "token"))
            .post(builder.build())
            .build()

        val respuesta = try {
            ejecutarPeticion(peticion)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            // El código sigue siendo válido: un corte no obliga a pedir otro.
            return PasoSondeo.Pendiente
        }

        if (respuesta.codigo in 200..299) {
            return PasoSondeo.Terminado(decodificarTokens(respuesta.cuerpo))
        }

        val codigoError = extraerCodigoErrorOAuth(respuesta.cuerpo)
        return when (codigoError) {
            ERROR_AUTHORIZATION_PENDING -> PasoSondeo.Pendiente
            ERROR_SLOW_DOWN -> PasoSondeo.ReducirVelocidad
            ERROR_EXPIRED_TOKEN, ERROR_INVALID_DEVICE_CODE -> {
                PasoSondeo.Terminado(ResultadoAutorizacion.Expirado)
            }

            ERROR_ACCESS_DENIED -> PasoSondeo.Terminado(ResultadoAutorizacion.Denegado)
            else -> if (esFalloPasajero(respuesta.codigo)) {
                PasoSondeo.Pendiente
            } else {
                PasoSondeo.Terminado(
                    ResultadoAutorizacion.Error("Error HTTP ${respuesta.codigo} en autorización"),
                )
            }
        }
    }

    private fun esFalloPasajero(codigoHttp: Int): Boolean =
        codigoHttp == HTTP_DEMASIADAS_PETICIONES || codigoHttp in 500..599

    private fun decodificarTokens(
        cuerpo: String,
        refreshRespaldo: String = "",
    ): ResultadoAutorizacion {
        val dto = try {
            json.decodeFromString<RespuestaTokenDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoAutorizacion.Error("Respuesta de tokens inválida")
        } catch (_: IllegalArgumentException) {
            return ResultadoAutorizacion.Error("Respuesta de tokens inválida")
        }

        if (dto.accessToken.isBlank()) {
            return ResultadoAutorizacion.Error("Respuesta de tokens incompleta")
        }

        return ResultadoAutorizacion.Autorizado(
            Tokens(
                access = dto.accessToken,
                refresh = dto.refreshToken?.takeIf { it.isNotBlank() } ?: refreshRespaldo,
                expiraEnSeg = dto.expiresIn,
                scopes = dto.scope.orEmpty(),
            ),
        )
    }

    private fun extraerCodigoErrorOAuth(cuerpo: String): String? {
        if (cuerpo.isBlank()) return null
        val dto = try {
            json.decodeFromString<RespuestaErrorOAuthDto>(cuerpo)
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }

        val candidatos = listOfNotNull(
            dto.message?.trim()?.lowercase()?.takeIf { it.isNotEmpty() },
            dto.error?.trim()?.lowercase()?.takeIf { it.isNotEmpty() },
        )
        return candidatos.firstOrNull { it in CODIGOS_ERROR_CONOCIDOS }
            ?: candidatos.firstOrNull()
    }

    private fun construirUrl(vararg segmentos: String): HttpUrl {
        val builder = baseId.newBuilder()
        for (segmento in segmentos) {
            builder.addPathSegment(segmento)
        }
        return builder.build()
    }

    private suspend fun ejecutarPeticion(peticion: Request): RespuestaHttp =
        withContext(Dispatchers.IO) {
            val llamada = cliente.newCall(peticion)
            try {
                llamada.execute().use { respuesta ->
                    RespuestaHttp(
                        codigo = respuesta.code,
                        cuerpo = respuesta.body.string(),
                    )
                }
            } catch (e: CancellationException) {
                llamada.cancel()
                throw e
            }
        }

    private data class RespuestaHttp(
        val codigo: Int,
        val cuerpo: String,
    )

    private sealed interface PasoSondeo {
        data class Terminado(val resultado: ResultadoAutorizacion) : PasoSondeo
        data object Pendiente : PasoSondeo
        data object ReducirVelocidad : PasoSondeo
    }

    companion object {
        const val BASE_ID_TWITCH = "https://id.twitch.tv"
        const val GRANT_TYPE_DEVICE_CODE = "urn:ietf:params:oauth:grant-type:device_code"
        const val GRANT_TYPE_REFRESH_TOKEN = "refresh_token"

        private const val INCREMENTO_SLOW_DOWN_SEG = 5
        private const val HTTP_DEMASIADAS_PETICIONES = 429
        private const val ERROR_AUTHORIZATION_PENDING = "authorization_pending"
        private const val ERROR_SLOW_DOWN = "slow_down"
        private const val ERROR_EXPIRED_TOKEN = "expired_token"
        private const val ERROR_INVALID_DEVICE_CODE = "invalid device code"
        private const val ERROR_ACCESS_DENIED = "access_denied"
        private val CODIGOS_ERROR_CONOCIDOS = setOf(
            ERROR_AUTHORIZATION_PENDING,
            ERROR_SLOW_DOWN,
            ERROR_EXPIRED_TOKEN,
            ERROR_INVALID_DEVICE_CODE,
            ERROR_ACCESS_DENIED,
        )
    }
}
