package dev.purpura.tv.player

class EstadoCapaReproductor(
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
    val duracionAutoOcultadoMs: Long = DURACION_AUTO_OCULTADO_MS,
) {
    var capaVisible: Boolean = false
        private set

    var listaCalidadAbierta: Boolean = false
        private set

    var ultimaInteraccionMs: Long = 0L
        private set

    fun pulsarOk(): Boolean {
        if (!capaVisible) {
            capaVisible = true
            listaCalidadAbierta = false
            ultimaInteraccionMs = ahoraMs()
            return true
        }
        ultimaInteraccionMs = ahoraMs()
        return false
    }

    fun abrirListaCalidad() {
        capaVisible = true
        listaCalidadAbierta = true
        ultimaInteraccionMs = ahoraMs()
    }

    fun cerrarListaCalidad() {
        if (listaCalidadAbierta) {
            listaCalidadAbierta = false
            ultimaInteraccionMs = ahoraMs()
        }
    }

    fun alElegirCalidad() {
        listaCalidadAbierta = false
        if (capaVisible) {
            ultimaInteraccionMs = ahoraMs()
        }
    }

    fun registrarInteraccion() {
        if (capaVisible) {
            ultimaInteraccionMs = ahoraMs()
        }
    }

    fun ocultar() {
        capaVisible = false
        listaCalidadAbierta = false
    }

    fun debeInterceptarAtras(): Boolean = capaVisible || listaCalidadAbierta

    fun atras(): Boolean {
        if (listaCalidadAbierta) {
            listaCalidadAbierta = false
            ultimaInteraccionMs = ahoraMs()
            return true
        }
        if (capaVisible) {
            capaVisible = false
            return true
        }
        return false
    }

    fun tiempoRestanteOcultadoMs(): Long {
        if (!capaVisible) return 0L
        val transcurrido = (ahoraMs() - ultimaInteraccionMs).coerceAtLeast(0L)
        return (duracionAutoOcultadoMs - transcurrido).coerceAtLeast(0L)
    }

    fun evaluarTemporizador(): Boolean {
        if (!capaVisible) return false
        if (tiempoRestanteOcultadoMs() == 0L) {
            ocultar()
            return true
        }
        return false
    }

    companion object {
        const val DURACION_AUTO_OCULTADO_MS: Long = 5_000L
    }
}
