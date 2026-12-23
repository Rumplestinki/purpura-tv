package dev.purpura.tv.ui.buscar

/**
 * Búsqueda pedida con «Buscar» o con una reciente: el foco espera en el campo a que responda.
 * [estadoPrevio] es lo que había en pantalla al pedirla; pasa a `null` en cuanto empieza a cargar.
 */
internal data class BusquedaPedida(
    val consulta: String,
    val estadoPrevio: EstadoBusqueda?,
)

internal enum class DestinoFocoBusqueda {
    /** Aún no hay respuesta: el foco no se mueve. */
    ESPERAR,

    /** Primer resultado o, si falló, el botón «Reintentar». */
    PRIMERA_FILA,

    /** Ya no hay nada que esperar y el foco se queda donde está. */
    NO_MOVER,
}

/** A dónde va el foco con [estado]; sin [pedida] (o si la persona ya se movió) no se toca. */
internal fun decidirFocoBusqueda(
    estado: EstadoBusqueda,
    pedida: BusquedaPedida?,
): DestinoFocoBusqueda = when {
    pedida == null -> DestinoFocoBusqueda.NO_MOVER
    // Todavía se ve lo de antes: ir ahí perdería el foco al empezar a cargar.
    estado === pedida.estadoPrevio -> DestinoFocoBusqueda.ESPERAR
    else -> when (estado) {
        EstadoBusqueda.Inicial,
        EstadoBusqueda.Cargando,
        -> DestinoFocoBusqueda.ESPERAR

        is EstadoBusqueda.Resultados -> if (estado.canales.isEmpty() && estado.categorias.isEmpty()) {
            DestinoFocoBusqueda.NO_MOVER
        } else {
            DestinoFocoBusqueda.PRIMERA_FILA
        }

        is EstadoBusqueda.Error -> DestinoFocoBusqueda.PRIMERA_FILA

        EstadoBusqueda.SinResultados,
        EstadoBusqueda.SinSesion,
        EstadoBusqueda.SesionCaducada,
        -> DestinoFocoBusqueda.NO_MOVER
    }
}
