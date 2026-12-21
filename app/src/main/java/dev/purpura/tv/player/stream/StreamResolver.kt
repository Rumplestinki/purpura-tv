package dev.purpura.tv.player.stream

interface StreamResolver {
    suspend fun resolverDirecto(login: String): ResultadoStream
}

sealed interface ResultadoStream {
    data class Disponible(
        val urlMaestra: String,
        val variantes: List<VarianteStream>,
    ) : ResultadoStream

    data object Desconectado : ResultadoStream

    data class Error(val motivo: String) : ResultadoStream
}

data class VarianteStream(
    val nombre: String,
    val ancho: Int?,
    val alto: Int?,
    val bitrate: Int?,
    val fps: Double?,
    val url: String,
)
