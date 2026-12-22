package dev.purpura.tv.datos.auth

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

sealed interface ResultadoInicio {
    data class Error(val mensaje: String) : ResultadoInicio
}

data class CodigoDispositivo(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiraEnSeg: Int,
    val intervaloSeg: Int,
    val scopes: List<String> = emptyList(),
) : ResultadoInicio {
    override fun toString(): String =
        "CodigoDispositivo(userCode=$userCode, verificationUri=$verificationUri, " +
            "expiraEnSeg=$expiraEnSeg, intervaloSeg=$intervaloSeg, scopes=$scopes)"
}

@Serializable
data class Tokens(
    val access: String,
    val refresh: String,
    val expiraEnSeg: Int,
    val scopes: List<String>,
) {
    override fun toString(): String =
        "Tokens(access=***, refresh=***, expiraEnSeg=$expiraEnSeg, scopes=$scopes)"
}

sealed interface ResultadoAutorizacion {
    data class Autorizado(val tokens: Tokens) : ResultadoAutorizacion
    data object Expirado : ResultadoAutorizacion
    data object Denegado : ResultadoAutorizacion
    data object SesionInvalida : ResultadoAutorizacion
    data class Error(val mensaje: String) : ResultadoAutorizacion
}

sealed interface ResultadoValidacion {
    data class Valido(
        val login: String,
        val userId: String,
        val expiraEnSeg: Int,
        val scopes: List<String> = emptyList(),
    ) : ResultadoValidacion

    data object Invalido : ResultadoValidacion
    data class Error(val mensaje: String) : ResultadoValidacion
}

@Serializable
internal data class RespuestaDeviceDto(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_uri") val verificationUri: String,
    @SerialName("expires_in") val expiresIn: Int,
    @SerialName("interval") val interval: Int,
)

@Serializable
internal data class RespuestaTokenDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Int = 0,
    @SerialName("scope") val scope: List<String>? = null,
)

@Serializable
internal data class RespuestaValidacionDto(
    @SerialName("login") val login: String? = null,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("expires_in") val expiresIn: Int = 0,
    @SerialName("scopes") val scopes: List<String>? = null,
)

@Serializable
internal data class RespuestaErrorOAuthDto(
    @SerialName("status") val status: Int? = null,
    @SerialName("message") val message: String? = null,
    @SerialName("error") val error: String? = null,
)
