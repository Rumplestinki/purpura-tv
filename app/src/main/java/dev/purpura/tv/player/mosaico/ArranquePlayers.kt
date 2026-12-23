package dev.purpura.tv.player.mosaico

/**
 * Recuadros que aún no tienen player. Mientras el mosaico arranca se puede añadir un directo, que
 * crea el suyo al momento: el arranque no debe volver a crearlo ni devolverlo a «Cargando».
 */
internal fun recuadrosSinPlayer(
    recuadros: List<RecuadroMosaico>,
    loginsConPlayer: Set<String>,
): List<RecuadroMosaico> = recuadros.filterNot { it.login in loginsConPlayer }
