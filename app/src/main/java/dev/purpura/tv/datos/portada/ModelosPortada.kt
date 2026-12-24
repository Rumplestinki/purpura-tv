package dev.purpura.tv.datos.portada

import androidx.compose.runtime.Immutable
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.modelo.Directo

/** Lo que enseña Inicio: el carrusel de arriba y las filas, ya en su orden. */
@Immutable
data class Portada(
    val destacados: List<Directo> = emptyList(),
    val filas: List<FilaPortada> = emptyList(),
) {
    val estaVacia: Boolean get() = destacados.isEmpty() && filas.isEmpty()
}

@Immutable
sealed interface FilaPortada {
    val motivo: MotivoFila

    /** Único en la portada e igual de una carga a otra: sirve de clave de la lista. */
    val id: String get() = motivo.id

    @Immutable
    data class DeDirectos(override val motivo: MotivoFila, val directos: List<Directo>) : FilaPortada

    @Immutable
    data class DeCategorias(override val motivo: MotivoFila, val categorias: List<Categoria>) : FilaPortada

    @Immutable
    data class DeClips(override val motivo: MotivoFila, val clips: List<ClipPortada>) : FilaPortada
}

/** Por qué sale una fila. El título lo pone la pantalla. */
@Immutable
sealed interface MotivoFila {
    val id: String

    data object PodrianGustarte : MotivoFila {
        override val id = "podrian-gustarte"
    }

    /** [codigoPais] en ISO 3166 de dos letras, como `MX`. */
    data class DeTuPais(val codigoPais: String) : MotivoFila {
        override val id get() = ID_CERCANOS
    }

    /** Ocupa el sitio de [DeTuPais] cuando no hay bastantes directos del país. */
    data class EnTuIdioma(val idioma: String) : MotivoFila {
        override val id get() = ID_CERCANOS
    }

    data object CategoriasParaTi : MotivoFila {
        override val id = "categorias"
    }

    data object Drops : MotivoFila {
        override val id = "drops"
    }

    data class DeCategoria(val categoria: Categoria) : MotivoFila {
        override val id get() = "categoria-${categoria.id}"
    }

    data class DeTema(val tema: TemaPortada) : MotivoFila {
        override val id get() = "tema-${tema.name}"
    }

    data object EnTendencia : MotivoFila {
        override val id = "tendencia"
    }

    data object ClipsPopulares : MotivoFila {
        override val id = "clips"
    }

    private companion object {
        const val ID_CERCANOS = "cercanos"
    }
}

@Immutable
data class ClipPortada(
    val clip: Clip,
    val idCanal: String,
    val loginCanal: String,
    val nombreCanal: String,
    val avatarUrl: String?,
    val esPartner: Boolean,
)

@Immutable
sealed interface EstadoPortada {
    data object Cargando : EstadoPortada

    /** Con [faltanFilas], la carga sigue y puede agregar más filas al final. */
    data class Lista(val portada: Portada, val faltanFilas: Boolean) : EstadoPortada

    data object SinSesion : EstadoPortada
    data object SesionCaducada : EstadoPortada
    data class Error(val fallo: FalloPortada) : EstadoPortada
}

enum class FalloPortada { SIN_RESPUESTA, LIMITE_EXCEDIDO }
