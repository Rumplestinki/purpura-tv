package dev.purpura.tv.player

import dev.purpura.tv.player.stream.ResultadoStream

sealed interface EstadoReproductor {
    data object Cargando : EstadoReproductor
    data class Reproduciendo(val url: String) : EstadoReproductor
    data object Desconectado : EstadoReproductor
    data class Error(val motivo: String) : EstadoReproductor
}

fun ResultadoStream.aEstado(): EstadoReproductor = when (this) {
    is ResultadoStream.Disponible -> EstadoReproductor.Reproduciendo(urlMaestra)
    ResultadoStream.Desconectado -> EstadoReproductor.Desconectado
    is ResultadoStream.Error -> EstadoReproductor.Error(motivo)
}
