package dev.purpura.tv.ui.inicio

import androidx.compose.runtime.Immutable
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.portada.EstadoPortada
import dev.purpura.tv.datos.portada.FilaPortada
import dev.purpura.tv.datos.progreso.ProgresoVod

internal const val FILA_DESTACADOS = "destacados"
internal const val FILA_CONTINUAR_VIENDO = "continuar_viendo"
internal const val FILA_REINTENTAR = "reintentar"
private const val PREFIJO_ESQUELETO = "esqueleto"
private const val FILAS_ESQUELETO_INICIALES = 2

/** Cómo va la portada, vista junto con la sesión. */
enum class FasePortada { CARGANDO, LISTA, VACIA, SIN_SESION, SIN_CONEXION, ERROR }

enum class EstadoPantallaInicio {
    BIENVENIDA,
    VACIO_CON_SESION,
    SIN_CONEXION,
    ERROR,
    CONTENIDO,
}

/** Cada elemento de la columna de Inicio. [idsFoco] vacío: no recibe el foco. */
@Immutable
internal sealed interface ElementoInicio {
    /** Clave en la columna y nombre de la fila para el foco. */
    val clave: String
    val idsFoco: List<String>

    /** El carrusel es un solo elemento enfocable. */
    data class Destacados(val directos: List<Directo>) : ElementoInicio {
        override val clave get() = FILA_DESTACADOS
        override val idsFoco get() = listOf(FILA_DESTACADOS)
    }

    /**
     * El carrusel sin datos. Con su misma clave y su foco: al llegar los destacados, nada se mueve y
     * el foco sigue ahí.
     */
    data object EsqueletoDestacados : ElementoInicio {
        override val clave get() = FILA_DESTACADOS
        override val idsFoco get() = listOf(FILA_DESTACADOS)
    }

    data class ContinuarViendo(val progresos: List<ProgresoVod>) : ElementoInicio {
        override val clave get() = FILA_CONTINUAR_VIENDO
        override val idsFoco = progresos.map { it.idVod }
    }

    data class DePortada(val fila: FilaPortada, val conAyuda: Boolean) : ElementoInicio {
        override val clave get() = fila.id
        override val idsFoco = when (fila) {
            is FilaPortada.DeDirectos -> fila.directos.map { it.login }
            is FilaPortada.DeCategorias -> fila.categorias.map { it.id }
            is FilaPortada.DeClips -> fila.clips.map { it.clip.id }
        }
    }

    data class EsqueletoFila(val numero: Int) : ElementoInicio {
        override val clave get() = "$PREFIJO_ESQUELETO-$numero"
        override val idsFoco get() = emptyList<String>()
    }

    data object Reintentar : ElementoInicio {
        override val clave get() = FILA_REINTENTAR
        override val idsFoco get() = listOf(FILA_REINTENTAR)
    }
}

internal fun resolverFasePortada(portada: EstadoPortada, sesion: EstadoSesion?): FasePortada {
    val hayPortada = portada is EstadoPortada.Lista && !portada.portada.estaVacia
    return when (sesion) {
        EstadoSesion.Restaurando -> if (hayPortada) FasePortada.LISTA else FasePortada.CARGANDO
        EstadoSesion.SinConexion -> if (hayPortada) FasePortada.LISTA else FasePortada.SIN_CONEXION
        is EstadoSesion.Conectado, null -> when (portada) {
            EstadoPortada.Cargando -> FasePortada.CARGANDO
            // Con la sesión recién abierta, la portada aún no se ha enterado.
            EstadoPortada.SinSesion -> if (sesion == null) FasePortada.SIN_SESION else FasePortada.CARGANDO
            EstadoPortada.SesionCaducada -> FasePortada.SIN_SESION
            is EstadoPortada.Error -> FasePortada.ERROR
            is EstadoPortada.Lista -> when {
                hayPortada -> FasePortada.LISTA
                portada.faltanFilas -> FasePortada.CARGANDO
                else -> FasePortada.VACIA
            }
        }
        // La portada de una cuenta que ya se cerró no se enseña.
        is EstadoSesion.SinSesion,
        is EstadoSesion.EsperandoAprobacion,
        EstadoSesion.PidiendoCodigo,
        is EstadoSesion.Error,
        -> FasePortada.SIN_SESION
    }
}

/** Lo que se ve en Inicio, de arriba abajo. Mientras carga, los huecos guardan el sitio de lo que falta. */
internal fun construirColumna(
    progresos: List<ProgresoVod>,
    portada: EstadoPortada,
    fase: FasePortada,
): List<ElementoInicio> {
    val continuar = progresos.takeIf { it.isNotEmpty() }?.let { ElementoInicio.ContinuarViendo(it) }
    return when (fase) {
        FasePortada.CARGANDO ->
            listOfNotNull(ElementoInicio.EsqueletoDestacados, continuar) +
                List(FILAS_ESQUELETO_INICIALES) { ElementoInicio.EsqueletoFila(it) }

        FasePortada.LISTA -> {
            val lista = portada as? EstadoPortada.Lista ?: return listOfNotNull(continuar)
            val destacados = lista.portada.destacados
                .takeIf { it.isNotEmpty() }
                ?.let { ElementoInicio.Destacados(it) }
            val primeraDeDirectos = lista.portada.filas.firstOrNull { it is FilaPortada.DeDirectos }?.id
            listOfNotNull(destacados, continuar) +
                lista.portada.filas.map { ElementoInicio.DePortada(it, conAyuda = it.id == primeraDeDirectos) } +
                listOfNotNull(ElementoInicio.EsqueletoFila(0).takeIf { lista.faltanFilas })
        }

        FasePortada.SIN_SESION -> listOfNotNull(continuar)

        FasePortada.VACIA, FasePortada.SIN_CONEXION, FasePortada.ERROR ->
            if (continuar == null) emptyList() else listOf(continuar, ElementoInicio.Reintentar)
    }
}

internal fun filasDeFoco(columna: List<ElementoInicio>): FilasInicio =
    FilasInicio(columna.map { FilaFoco(it.clave, it.idsFoco) })

/** Con algo en la columna se ve la columna, también mientras carga. */
internal fun resolverEstadoPantallaInicio(filas: FilasInicio, fase: FasePortada): EstadoPantallaInicio = when {
    !filas.estaVacio -> EstadoPantallaInicio.CONTENIDO
    else -> when (fase) {
        FasePortada.CARGANDO -> EstadoPantallaInicio.CONTENIDO
        FasePortada.SIN_SESION -> EstadoPantallaInicio.BIENVENIDA
        FasePortada.SIN_CONEXION -> EstadoPantallaInicio.SIN_CONEXION
        FasePortada.ERROR -> EstadoPantallaInicio.ERROR
        FasePortada.LISTA, FasePortada.VACIA -> EstadoPantallaInicio.VACIO_CON_SESION
    }
}
