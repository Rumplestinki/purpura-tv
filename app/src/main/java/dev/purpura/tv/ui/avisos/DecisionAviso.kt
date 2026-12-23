package dev.purpura.tv.ui.avisos

import dev.purpura.tv.datos.avisos.AvisoDirecto
import dev.purpura.tv.datos.avisos.crearAvisoDirecto
import dev.purpura.tv.datos.modelo.Directo

/** Un aviso guardado durante más tiempo ya no es noticia. */
internal const val VIGENCIA_AVISO_PENDIENTE_MS: Long = 5L * 60L * 1000L

/** Canal nuevo que llegó con un panel abierto y espera a que se cierre. */
internal data class DirectoPendiente(
    val directo: Directo,
    val llegadaMs: Long,
)

internal data class DecisionAviso(
    val mostrar: AvisoDirecto?,
    val pendientes: List<DirectoPendiente>,
)

/**
 * Junta los canales [nuevos] con los guardados (sin repetir canal y sin los caducados) y decide:
 * con un panel abierto se guardan todos; si no, se anuncian los que no se están viendo ya.
 *
 * Los que se ven se quitan al anunciar y no al guardar: con el panel abierto se puede añadir un
 * directo al mosaico, y entonces su aviso ya sobra.
 */
internal fun decidirAviso(
    pendientes: List<DirectoPendiente>,
    nuevos: List<Directo>,
    canalesEnPantalla: Collection<String>,
    panelAbierto: Boolean,
    ahoraMs: Long,
): DecisionAviso {
    val vigentes = pendientes.filter { ahoraMs - it.llegadaMs <= VIGENCIA_AVISO_PENDIENTE_MS }
    val juntos = (nuevos.map { DirectoPendiente(it, ahoraMs) } + vigentes)
        .distinctBy { claveCanal(it.directo.login) }
    if (panelAbierto) {
        return DecisionAviso(mostrar = null, pendientes = juntos)
    }
    val vistos = canalesEnPantalla.mapTo(mutableSetOf(), ::claveCanal)
    return DecisionAviso(
        mostrar = crearAvisoDirecto(
            juntos.map { it.directo }.filterNot { claveCanal(it.login) in vistos },
        ),
        pendientes = emptyList(),
    )
}

private fun claveCanal(login: String): String = login.trim().lowercase()
