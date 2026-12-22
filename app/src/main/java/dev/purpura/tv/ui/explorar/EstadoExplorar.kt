package dev.purpura.tv.ui.explorar

import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.modelo.Directo

sealed interface EstadoExplorar {
    data object Cargando : EstadoExplorar
    data object SinSesion : EstadoExplorar
    data object SesionCaducada : EstadoExplorar
    data class Error(val mensaje: String) : EstadoExplorar
    data class Listo(
        val categorias: List<Categoria>,
        val hayMasPaginas: Boolean = false,
        val cargandoMas: Boolean = false,
    ) : EstadoExplorar
}

sealed interface EstadoCategoriaDirectos {
    data object Cargando : EstadoCategoriaDirectos
    data object SinSesion : EstadoCategoriaDirectos
    data object SesionCaducada : EstadoCategoriaDirectos
    data class Error(val mensaje: String) : EstadoCategoriaDirectos
    data class Listo(
        val directos: List<Directo>,
        val hayMasPaginas: Boolean = false,
        val cargandoMas: Boolean = false,
    ) : EstadoCategoriaDirectos
}
