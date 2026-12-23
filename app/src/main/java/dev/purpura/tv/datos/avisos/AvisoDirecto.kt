package dev.purpura.tv.datos.avisos

import dev.purpura.tv.datos.modelo.Directo

/** Canales que acaban de empezar, de más a menos espectadores. Se crea con [crearAvisoDirecto]. */
data class AvisoDirecto(
    val directos: List<Directo>,
) {
    init {
        require(directos.isNotEmpty()) { "Un aviso necesita al menos un directo" }
    }

    /** El canal que se anuncia por su nombre. */
    val directo: Directo
        get() = directos.first()

    /** Los demás, para «y N más». */
    val otros: Int
        get() = directos.size - 1
}

/** Ordena [directos] por espectadores; sin ninguno no hay aviso. */
fun crearAvisoDirecto(directos: Collection<Directo>): AvisoDirecto? =
    directos
        .sortedByDescending { it.espectadores }
        .takeIf { it.isNotEmpty() }
        ?.let(::AvisoDirecto)
