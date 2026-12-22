package dev.purpura.tv.datos.actualizacion

import kotlinx.coroutines.flow.StateFlow

/** Une el cliente de GitHub con lo recordado: regla de 24 h, búsqueda manual y versión recordada. */
class BuscadorActualizaciones(
    private val almacen: AlmacenActualizacion,
    private val buscarEnRed: suspend () -> ResultadoActualizacion,
    private val ahoraMs: () -> Long = System::currentTimeMillis,
) {
    val disponible: StateFlow<VersionDisponible?> get() = almacen.disponible

    /** Al abrir la app: solo si el aviso está activo y pasaron 24 h. Los fallos se callan. */
    suspend fun comprobarSiToca() {
        if (!debeComprobarAutomaticamente(almacen.avisarActivado(), almacen.ultimaComprobacionMs(), ahoraMs())) return
        buscar()
    }

    /** Búsqueda pedida por el usuario: sin límite de tiempo. */
    suspend fun buscar(): ResultadoActualizacion {
        val resultado = buscarEnRed()
        when (resultado) {
            is ResultadoActualizacion.Disponible ->
                almacen.guardarComprobacion(ahoraMs(), resultado.aVersionDisponible())
            ResultadoActualizacion.AlDia, ResultadoActualizacion.SinPublicar ->
                almacen.guardarComprobacion(ahoraMs(), null)
            is ResultadoActualizacion.Error -> Unit
        }
        return resultado
    }

    companion object {
        const val INTERVALO_MS = 24L * 60 * 60 * 1000

        /** Un reloj atrasado (última comprobación en el futuro) también cuenta como «toca». */
        fun debeComprobarAutomaticamente(avisar: Boolean, ultimaMs: Long, ahoraMs: Long): Boolean =
            avisar && (ultimaMs <= 0L || ultimaMs > ahoraMs || ahoraMs - ultimaMs >= INTERVALO_MS)
    }
}
