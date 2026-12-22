package dev.purpura.tv.ui.navegacion

/** Qué hace la tecla Atrás cuando ningún panel propio la ha consumido. */
enum class AccionAtras {
    AbrirMenu,
    PedirSalida,
    CancelarSalida,
}

class EstadoNavegacion(
    destinoInicial: Destino = Destino.Inicio,
) {
    var destinoActual: Destino = destinoInicial
        private set

    fun ir(destino: Destino) {
        destinoActual = destino
    }

    /** Decide sin cambiar de sección: contenido abre el menú, menú pide salir, diálogo cancela. */
    fun atras(focoEnMenu: Boolean, dialogoSalirAbierto: Boolean = false): AccionAtras = when {
        dialogoSalirAbierto -> AccionAtras.CancelarSalida
        focoEnMenu -> AccionAtras.PedirSalida
        else -> AccionAtras.AbrirMenu
    }
}
