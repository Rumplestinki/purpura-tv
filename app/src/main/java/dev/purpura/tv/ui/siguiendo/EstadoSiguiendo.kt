package dev.purpura.tv.ui.siguiendo

import dev.purpura.tv.datos.modelo.Directo

sealed interface EstadoSiguiendo {
    data object Cargando : EstadoSiguiendo
    data object SinSesion : EstadoSiguiendo
    data object SesionCaducada : EstadoSiguiendo
    data class Error(val mensaje: String) : EstadoSiguiendo
    data class Listo(
        val enVivo: List<Directo>,
        val recomendados: List<Directo>,
        /** `false` si falló alguna página: faltan seguidos que siguen en directo. */
        val completo: Boolean = true,
    ) : EstadoSiguiendo
}
