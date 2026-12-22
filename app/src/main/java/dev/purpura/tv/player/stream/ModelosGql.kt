package dev.purpura.tv.player.stream

import kotlinx.serialization.Serializable

@Serializable
internal data class PeticionPlaybackAccessToken(
    val operationName: String,
    val extensions: ExtensionesGql,
    val variables: VariablesPlaybackAccessToken,
)

@Serializable
internal data class ExtensionesGql(
    val persistedQuery: PersistedQueryGql,
)

@Serializable
internal data class PersistedQueryGql(
    val version: Int,
    val sha256Hash: String,
)

@Serializable
internal data class VariablesPlaybackAccessToken(
    val isLive: Boolean,
    val login: String,
    val isVod: Boolean,
    val vodID: String,
    val playerType: String,
    val platform: String,
)

@Serializable
internal data class RespuestaGqlPlaybackAccessToken(
    val data: DatosPlaybackAccessToken? = null,
    val errors: List<ErrorGql>? = null,
    val error: String? = null,
    val message: String? = null,
)

@Serializable
internal data class DatosPlaybackAccessToken(
    val streamPlaybackAccessToken: TokenAccesoReproduccion? = null,
    val videoPlaybackAccessToken: TokenAccesoReproduccion? = null,
)

@Serializable
internal data class TokenAccesoReproduccion(
    val value: String? = null,
    val signature: String? = null,
    val authorization: AutorizacionPlayback? = null,
)

@Serializable
internal data class AutorizacionPlayback(
    val isForbidden: Boolean? = null,
    val forbiddenReasonCode: String? = null,
)

@Serializable
internal data class TokenValorInterno(
    val authorization: AutorizacionTokenInterno? = null,
)

@Serializable
internal data class AutorizacionTokenInterno(
    val forbidden: Boolean? = null,
    val isForbidden: Boolean? = null,
)

@Serializable
internal data class PeticionClipAccessToken(
    val operationName: String,
    val extensions: ExtensionesGql,
    val variables: VariablesClipAccessToken,
)

@Serializable
internal data class VariablesClipAccessToken(
    val slug: String,
)

@Serializable
internal data class RespuestaGqlClip(
    val data: DatosClipGql? = null,
    val errors: List<ErrorGql>? = null,
    val error: String? = null,
    val message: String? = null,
)

@Serializable
internal data class DatosClipGql(
    val clip: ClipGql? = null,
)

@Serializable
internal data class ClipGql(
    val id: String? = null,
    val playbackAccessToken: TokenAccesoReproduccion? = null,
    val videoQualities: List<CalidadClipGql>? = null,
)

@Serializable
internal data class CalidadClipGql(
    val frameRate: Double? = null,
    val quality: String? = null,
    val sourceURL: String? = null,
)

@Serializable
internal data class ErrorGql(
    val message: String? = null,
)
