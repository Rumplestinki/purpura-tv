package dev.purpura.tv.datos.seguidos

import dev.purpura.tv.datos.helix.CanalSeguido
import dev.purpura.tv.datos.helix.PerfilBreve
import dev.purpura.tv.datos.helix.ResultadoHelix
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

internal sealed interface Preparacion {
    class Fallo(val estado: EstadoSeguidos<Nothing>) : Preparacion
    class Lista(val sesion: SesionSeguidos, val canales: List<CanalSeguido>) : Preparacion
}

/**
 * Una lista que Twitch obliga a pedir canal por canal ([R] es lo que da cada canal, [T] lo que se
 * enseña). Pide [tamanoTanda] canales cada vez, [concurrencia] a la vez, y publica el resultado
 * en [estado].
 */
internal class ListaPorTandas<R : Any, T>(
    private val cache: CacheTemporal<String, R>,
    private val pedir: suspend (token: String, canal: CanalSeguido) -> ResultadoHelix<R>,
    /** Suma el [lote] a lo ya [acumulado]. Con el `perfiles` de cada canal por id. */
    private val combinar: (acumulado: List<T>, lote: List<Pair<CanalSeguido, R>>, perfiles: Map<String, PerfilBreve>) -> List<T>,
    private val perfiles: suspend (token: String, ids: List<String>) -> Map<String, PerfilBreve>,
    /** Donde se ordena y se mezcla, lejos del hilo de la pantalla. */
    private val despachador: CoroutineDispatcher = Dispatchers.Default,
    private val cuentaActual: () -> String?,
    private val mensajeError: String,
    private val mensajeLimite: String,
    private val maximoElementos: Int = Int.MAX_VALUE,
    private val tamanoTanda: Int = TAMANO_TANDA,
    private val concurrencia: Int = PETICIONES_A_LA_VEZ,
) {
    private class Corriente<T>(val userId: String, val orden: List<CanalSeguido>) {
        val procesados = HashSet<String>()
        var mostrados: List<T> = emptyList()
    }

    private class Salida<R>(val canal: CanalSeguido, val datos: R?, val procesado: Boolean)

    private class ResultadoTanda<R>(val salidas: List<Salida<R>>, val parada: Parada?) {
        val fallos get() = salidas.count { it.procesado && it.datos == null }
    }

    private class Avance(val parada: Parada?, val fallos: Int)

    private val _estado = MutableStateFlow<EstadoSeguidos<T>>(EstadoSeguidos.Cargando)
    val estado: StateFlow<EstadoSeguidos<T>> = _estado.asStateFlow()

    private val cerrojo = Mutex()

    @Volatile
    private var corriente: Corriente<T>? = null

    /** Vuelve a «cargando» y olvida lo mostrado (cambio de cuenta). */
    fun reiniciar(nuevo: EstadoSeguidos<Nothing> = EstadoSeguidos.Cargando) {
        corriente = null
        _estado.value = nuevo
    }

    /** Pide la primera tanda, desde cero. [preparar] da la sesión y los canales, o el estado de fallo. */
    suspend fun cargar(preparar: suspend () -> Preparacion, ordenar: (List<CanalSeguido>) -> List<CanalSeguido>) {
        cerrojo.withLock { cargarConCerrojo(preparar, ordenar) }
    }

    private suspend fun cargarConCerrojo(
        preparar: suspend () -> Preparacion,
        ordenar: (List<CanalSeguido>) -> List<CanalSeguido>,
    ) {
        val previo = _estado.value
        if (previo !is EstadoSeguidos.Lista) _estado.value = EstadoSeguidos.Cargando
        var terminado = false
        try {
            when (val preparacion = preparar()) {
                is Preparacion.Fallo -> publicar(preparacion.estado)
                is Preparacion.Lista -> cargarPrimera(preparacion, ordenar)
            }
            terminado = true
        } finally {
            // Si la pantalla se cierra a medias, la lista vuelve a como estaba.
            if (!terminado) _estado.value = previo
        }
    }

    /** Pide la siguiente tanda sin tocar lo ya mostrado. Si ya hay una en curso, no hace nada. */
    suspend fun cargarMas(sesionDe: suspend () -> SesionSeguidos?) {
        if (!cerrojo.tryLock()) return
        try {
            val actual = corriente ?: return
            val antes = _estado.value as? EstadoSeguidos.Lista<T> ?: return
            if (!antes.hayMas) return
            var terminado = false
            _estado.value = antes.copy(cargandoMas = true)
            try {
                val sesion = sesionDe()?.takeIf { it.userId == actual.userId }
                if (sesion != null) avanzar(actual, sesion)
                terminado = true
                if (vigente(actual)) _estado.value = EstadoSeguidos.Lista(actual.mostrados, hayMas(actual))
            } finally {
                if (!terminado) _estado.value = antes
            }
        } finally {
            cerrojo.unlock()
        }
    }

    private suspend fun cargarPrimera(
        preparacion: Preparacion.Lista,
        ordenar: (List<CanalSeguido>) -> List<CanalSeguido>,
    ) {
        val orden = withContext(despachador) { ordenar(preparacion.canales) }
        val nueva = Corriente<T>(preparacion.sesion.userId, orden)
        val avance = avanzar(nueva, preparacion.sesion)
        if (!vigente(nueva)) return
        corriente = nueva
        publicar(
            when {
                nueva.mostrados.isNotEmpty() -> EstadoSeguidos.Lista(nueva.mostrados, hayMas(nueva))
                avance.parada == Parada.SESION_CADUCADA -> EstadoSeguidos.SinSesion
                avance.parada == Parada.LIMITE -> EstadoSeguidos.Error(mensajeLimite)
                avance.fallos > 0 -> EstadoSeguidos.Error(mensajeError)
                else -> EstadoSeguidos.Vacio
            },
        )
    }

    private fun publicar(estado: EstadoSeguidos<T>) {
        _estado.value = estado
    }

    private fun vigente(c: Corriente<T>): Boolean = cuentaActual() == c.userId

    private fun hayMas(c: Corriente<T>): Boolean =
        c.mostrados.size < maximoElementos && c.orden.any { it.id !in c.procesados }

    /**
     * Pide tandas hasta que algo cambie en la lista: una tanda de canales sin nada no es una lista
     * vacía si quedan más canales. Se detiene en un 429, en una sesión caducada, si toda la tanda
     * falla o tras [MAXIMO_TANDAS_POR_LLAMADA] tandas.
     */
    private suspend fun avanzar(c: Corriente<T>, sesion: SesionSeguidos): Avance {
        var parada: Parada? = null
        var fallos = 0
        var tandas = 0
        while (c.mostrados.size < maximoElementos && tandas < MAXIMO_TANDAS_POR_LLAMADA) {
            val lote = c.orden.filter { it.id !in c.procesados }.take(tamanoTanda)
            if (lote.isEmpty()) break
            val tanda = pedirTanda(sesion, lote)
            c.procesados += tanda.salidas.filter { it.procesado }.map { it.canal.id }
            val conDatos = tanda.salidas.mapNotNull { salida -> salida.datos?.let { salida.canal to it } }
            val datosDeCanales: Map<String, PerfilBreve> =
                if (conDatos.isEmpty()) emptyMap() else perfiles(sesion.token, conDatos.map { it.first.id })
            val antes = c.mostrados
            c.mostrados = withContext(despachador) { combinar(antes, conDatos, datosDeCanales) }
            tandas++
            fallos += tanda.fallos
            parada = tanda.parada
            if (parada != null || tanda.fallos == lote.size || c.mostrados != antes) break
        }
        return Avance(parada, fallos)
    }

    private suspend fun pedirTanda(sesion: SesionSeguidos, lote: List<CanalSeguido>): ResultadoTanda<R> {
        val semaforo = Semaphore(concurrencia)
        val parada = AtomicReference<Parada?>(null)
        val salidas = coroutineScope {
            lote.map { canal ->
                async {
                    cache.obtener(canal.id)?.let { return@async Salida(canal, it, procesado = true) }
                    semaforo.withPermit {
                        if (parada.get() != null) return@withPermit Salida<R>(canal, null, procesado = false)
                        when (val respuesta = sesion.pedir { token -> pedir(token, canal) }) {
                            is ResultadoHelix.Ok -> {
                                cache.guardar(canal.id, respuesta.datos)
                                Salida(canal, respuesta.datos, procesado = true)
                            }
                            ResultadoHelix.NoAutorizado -> {
                                parada.compareAndSet(null, Parada.SESION_CADUCADA)
                                Salida<R>(canal, null, procesado = false)
                            }
                            is ResultadoHelix.LimiteExcedido -> {
                                parada.compareAndSet(null, Parada.LIMITE)
                                Salida<R>(canal, null, procesado = false)
                            }
                            // Un canal que falla se salta.
                            is ResultadoHelix.Error -> Salida<R>(canal, null, procesado = true)
                        }
                    }
                }
            }.awaitAll()
        }
        return ResultadoTanda(salidas, parada.get())
    }

    companion object {
        const val TAMANO_TANDA = 20
        const val PETICIONES_A_LA_VEZ = 4

        /** Tandas seguidas por llamada (100 canales): Twitch corta con 429 si se pide más de golpe. */
        const val MAXIMO_TANDAS_POR_LLAMADA = 5
    }
}
