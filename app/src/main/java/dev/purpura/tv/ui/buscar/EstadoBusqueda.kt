package dev.purpura.tv.ui.buscar

import dev.purpura.tv.datos.helix.CanalBusqueda
import dev.purpura.tv.datos.helix.Categoria

sealed interface EstadoBusqueda {
    data object Inicial : EstadoBusqueda
    data object Cargando : EstadoBusqueda
    data object SinSesion : EstadoBusqueda
    data object SesionCaducada : EstadoBusqueda
    data class Error(val mensaje: String) : EstadoBusqueda
    data object SinResultados : EstadoBusqueda
    data class Resultados(
        val canales: List<CanalBusqueda>,
        val categorias: List<Categoria>,
    ) : EstadoBusqueda
}
