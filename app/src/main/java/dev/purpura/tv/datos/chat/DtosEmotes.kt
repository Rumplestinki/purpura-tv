package dev.purpura.tv.datos.chat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class ConjuntoEmotes7TvDto(
    val emotes: List<Emote7TvDto>? = null,
)

@Serializable
internal data class Usuario7TvDto(
    @SerialName("emote_set")
    val emoteSet: ConjuntoEmotes7TvDto? = null,
)

@Serializable
internal data class Emote7TvDto(
    val id: String = "",
    val name: String = "",
)

@Serializable
internal data class EmoteBttvDto(
    val id: String = "",
    val code: String = "",
)

@Serializable
internal data class UsuarioBttvDto(
    val channelEmotes: List<EmoteBttvDto>? = null,
    val sharedEmotes: List<EmoteBttvDto>? = null,
)

@Serializable
internal data class RespuestaGlobalFfzDto(
    @SerialName("default_sets")
    val defaultSets: List<Int>? = null,
    val sets: Map<String, ConjuntoFfzDto>? = null,
)

@Serializable
internal data class RespuestaCanalFfzDto(
    val sets: Map<String, ConjuntoFfzDto>? = null,
)

@Serializable
internal data class ConjuntoFfzDto(
    val emoticons: List<EmoteFfzDto>? = null,
)

@Serializable
internal data class EmoteFfzDto(
    val name: String = "",
    val urls: Map<String, String?>? = null,
)
