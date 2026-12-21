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
)

@Serializable
internal data class TokenAccesoReproduccion(
    val value: String? = null,
    val signature: String? = null,
)

@Serializable
internal data class ErrorGql(
    val message: String? = null,
)
