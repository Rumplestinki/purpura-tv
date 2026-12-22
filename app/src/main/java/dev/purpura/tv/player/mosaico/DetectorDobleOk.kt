package dev.purpura.tv.player.mosaico

const val VENTANA_DOBLE_OK_MS = 500L

/**
 * Dice si un OK corto es el segundo de un doble OK sobre el mismo recuadro. No espera ni
 * programa nada: el primer OK ya actuó; esto solo recuerda el último.
 * Tras un doble OK se reinicia, así que un tercer OK rápido cuenta como primero.
 */
class DetectorDobleOk(
    private val ventanaMs: Long = VENTANA_DOBLE_OK_MS,
) {
    private var ultimoLogin: String? = null
    private var ultimoMs: Long = 0L

    /** Registra un OK corto en [login] a las [ahoraMs]; `true` si es el segundo de un doble OK. */
    fun registrar(login: String, ahoraMs: Long): Boolean {
        val esSegundo = ultimoLogin == login && ahoraMs - ultimoMs in 0 until ventanaMs
        if (esSegundo) {
            reiniciar()
        } else {
            ultimoLogin = login
            ultimoMs = ahoraMs
        }
        return esSegundo
    }

    fun reiniciar() {
        ultimoLogin = null
        ultimoMs = 0L
    }
}
