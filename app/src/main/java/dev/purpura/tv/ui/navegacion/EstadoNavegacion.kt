package dev.purpura.tv.ui.navegacion

class EstadoNavegacion(
    destinoInicial: Destino = Destino.Inicio,
) {
    var destinoActual: Destino = destinoInicial
        private set

    fun ir(destino: Destino) {
        destinoActual = destino
    }

    fun debeInterceptarAtras(focoEnMenu: Boolean = false): Boolean =
        focoEnMenu || destinoActual != Destino.Inicio

    fun atras(focoEnMenu: Boolean = false): Boolean {
        if (focoEnMenu) {
            return true
        }
        if (destinoActual != Destino.Inicio) {
            destinoActual = Destino.Inicio
            return true
        }
        return false
    }
}
