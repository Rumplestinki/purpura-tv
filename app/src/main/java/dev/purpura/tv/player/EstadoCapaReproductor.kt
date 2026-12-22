package dev.purpura.tv.player

class EstadoCapaReproductor(
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
    val duracionAutoOcultadoMs: Long = DURACION_AUTO_OCULTADO_MS,
) {
    private enum class ListaAbierta {
        NINGUNA,
        CALIDAD,
        CHAT,
    }

    var capaVisible: Boolean = false
        private set

    private var listaAbierta: ListaAbierta = ListaAbierta.NINGUNA

    val listaCalidadAbierta: Boolean
        get() = listaAbierta == ListaAbierta.CALIDAD

    val listaChatAbierta: Boolean
        get() = listaAbierta == ListaAbierta.CHAT

    val hayListaAbierta: Boolean
        get() = listaAbierta != ListaAbierta.NINGUNA

    var silenciado: Boolean = false
        private set

    var ultimaInteraccionMs: Long = 0L
        private set

    fun pulsarOk(): Boolean {
        if (!capaVisible) {
            capaVisible = true
            listaAbierta = ListaAbierta.NINGUNA
            ultimaInteraccionMs = ahoraMs()
            return true
        }
        ultimaInteraccionMs = ahoraMs()
        return false
    }

    fun abrirListaCalidad() {
        capaVisible = true
        listaAbierta = ListaAbierta.CALIDAD
        ultimaInteraccionMs = ahoraMs()
    }

    fun cerrarListaCalidad() {
        if (listaAbierta == ListaAbierta.CALIDAD) {
            listaAbierta = ListaAbierta.NINGUNA
            ultimaInteraccionMs = ahoraMs()
        }
    }

    fun abrirListaChat() {
        capaVisible = true
        listaAbierta = ListaAbierta.CHAT
        ultimaInteraccionMs = ahoraMs()
    }

    fun cerrarListaChat() {
        if (listaAbierta == ListaAbierta.CHAT) {
            listaAbierta = ListaAbierta.NINGUNA
            ultimaInteraccionMs = ahoraMs()
        }
    }

    fun alElegirCalidad() {
        listaAbierta = ListaAbierta.NINGUNA
        if (capaVisible) {
            ultimaInteraccionMs = ahoraMs()
        }
    }

    fun alternarSilencio(): Boolean {
        silenciado = !silenciado
        if (capaVisible) {
            ultimaInteraccionMs = ahoraMs()
        }
        return silenciado
    }

    fun volumenReproductor(): Float = if (silenciado) 0f else 1f

    fun registrarInteraccion() {
        if (capaVisible) {
            ultimaInteraccionMs = ahoraMs()
        }
    }

    fun ocultar() {
        capaVisible = false
        listaAbierta = ListaAbierta.NINGUNA
    }

    fun debeInterceptarAtras(): Boolean = capaVisible || hayListaAbierta

    fun atras(): Boolean {
        if (hayListaAbierta) {
            listaAbierta = ListaAbierta.NINGUNA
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
        if (hayListaAbierta) return duracionAutoOcultadoMs
        val transcurrido = (ahoraMs() - ultimaInteraccionMs).coerceAtLeast(0L)
        return (duracionAutoOcultadoMs - transcurrido).coerceAtLeast(0L)
    }

    fun evaluarTemporizador(): Boolean {
        if (!capaVisible || hayListaAbierta) return false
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
