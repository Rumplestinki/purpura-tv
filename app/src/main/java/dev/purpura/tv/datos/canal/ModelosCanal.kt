package dev.purpura.tv.datos.canal

import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.helix.PerfilCanal
import dev.purpura.tv.datos.helix.Vod

sealed interface ResultadoListaCanal<out T> {
    data class Ok<T>(
        val elementos: List<T>,
        val cursorSiguiente: String?,
    ) : ResultadoListaCanal<T>

    data object SinSesion : ResultadoListaCanal<Nothing>
    data object SesionCaducada : ResultadoListaCanal<Nothing>
    data class Error(val mensaje: String) : ResultadoListaCanal<Nothing>
}

sealed interface ResultadoCanal {
    data class Ok(
        val perfil: PerfilCanal,
        val vods: ResultadoListaCanal<Vod>,
        val clips: ResultadoListaCanal<Clip>,
    ) : ResultadoCanal

    data object SinSesion : ResultadoCanal
    data object SesionCaducada : ResultadoCanal
    data class Error(val mensaje: String) : ResultadoCanal
}
