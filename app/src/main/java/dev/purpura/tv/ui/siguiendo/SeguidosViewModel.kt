package dev.purpura.tv.ui.siguiendo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.helix.categoriasPorId
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.seguidos.CanalSeguidoEnLista
import dev.purpura.tv.datos.seguidos.CategoriaSeguida
import dev.purpura.tv.datos.seguidos.EstadoSeguidos
import dev.purpura.tv.datos.seguidos.ProximoSeguido
import dev.purpura.tv.datos.seguidos.RepositorioCanalesSeguidos
import dev.purpura.tv.datos.seguidos.VideoSeguido
import dev.purpura.tv.datos.seguidos.categoriasEnVivoSeguidas
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Los directos ordenados por espectadores y la lista de la que salieron. */
class EnVivoOrdenado(val origen: List<Directo>, val ordenado: List<Directo>)

/**
 * Lo que Siguiendo muestra además de quién está en vivo: canales, videos, próximos directos y
 * categorías. Los directos los da `SiguiendoViewModel`; aquí llegan con [alCambiarEnVivo].
 *
 * Los videos y los próximos empiezan de cero cada vez que se piden, así que no se piden de nuevo
 * mientras la lista tenga menos de 15 minutos: se encogería y el foco saltaría.
 */
class SeguidosViewModel internal constructor(
    private val repositorio: RepositorioCanalesSeguidos,
    /** Carátulas por id de categoría; el token lo renueva quien llama. */
    private val caratulas: suspend (List<String>) -> Map<String, String?>,
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
    private val despachador: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    val canales: StateFlow<EstadoSeguidos<CanalSeguidoEnLista>> = repositorio.canales
    val videos: StateFlow<EstadoSeguidos<VideoSeguido>> = repositorio.videos
    val proximos: StateFlow<EstadoSeguidos<ProximoSeguido>> = repositorio.proximos

    private val _categorias = MutableStateFlow<EstadoSeguidos<CategoriaSeguida>>(EstadoSeguidos.Cargando)
    val categorias: StateFlow<EstadoSeguidos<CategoriaSeguida>> = _categorias.asStateFlow()

    private val _enVivoOrdenado = MutableStateFlow<EnVivoOrdenado?>(null)
    val enVivoOrdenado: StateFlow<EnVivoOrdenado?> = _enVivoOrdenado.asStateFlow()

    /** La pestaña abierta: sobrevive a que la pantalla se vuelva a montar (p. ej. al volver del mosaico). */
    var pestanaGuardada: PestanaSiguiendo = PestanaSiguiendo.RESUMEN

    /** `null` hasta la primera lista: una lista vacía también es una lista. */
    private var ultimaLista: List<Directo>? = null
    private val enVivo: List<Directo> get() = ultimaLista.orEmpty()
    private var trabajoOrden: Job? = null
    private var trabajoCanales: Job? = null
    private var trabajoCategorias: Job? = null
    private var trabajoVideos: Job? = null
    private var trabajoProximos: Job? = null
    private var videosCargadosEn: Long? = null
    private var proximosCargadosEn: Long? = null
    private val caratulasConocidas = HashMap<String, String?>()

    /** Quién está en vivo ha cambiado (o se ha refrescado): ordena, vuelve a leer canales y categorías. */
    fun alCambiarEnVivo(directos: List<Directo>) {
        if (directos === ultimaLista) return
        ultimaLista = directos
        ordenarEnVivo(directos)
        trabajoCanales?.cancel()
        trabajoCanales = viewModelScope.launch { repositorio.cargarCanales(directos) }
        recalcularCategorias(directos)
    }

    /** Pide lo que la pestaña necesita y todavía no tiene; lo que ya está al día no se toca. */
    fun alAbrirPestana(pestana: PestanaSiguiendo) {
        pestanaGuardada = pestana
        when (pestana) {
            PestanaSiguiendo.RESUMEN -> {
                asegurarVideos()
                asegurarProximos()
            }
            PestanaSiguiendo.VIDEOS -> asegurarVideos()
            PestanaSiguiendo.EN_VIVO, PestanaSiguiendo.CATEGORIAS, PestanaSiguiendo.CANALES -> Unit
        }
    }

    fun cargarMasVideos() {
        viewModelScope.launch { repositorio.cargarMasVideos() }
    }

    fun reintentar(pestana: PestanaSiguiendo) {
        when (pestana) {
            PestanaSiguiendo.RESUMEN -> {
                cargarVideos()
                cargarProximos()
                recargarCanales()
            }
            PestanaSiguiendo.VIDEOS -> cargarVideos()
            PestanaSiguiendo.CANALES -> recargarCanales()
            PestanaSiguiendo.CATEGORIAS -> recalcularCategorias(enVivo)
            PestanaSiguiendo.EN_VIVO -> Unit
        }
    }

    private fun ordenarEnVivo(directos: List<Directo>) {
        trabajoOrden?.cancel()
        trabajoOrden = viewModelScope.launch {
            val ordenado = withContext(despachador) { ordenarEnVivoPorEspectadores(directos) }
            _enVivoOrdenado.value = EnVivoOrdenado(directos, ordenado)
        }
    }

    private fun recargarCanales() {
        trabajoCanales?.cancel()
        val directos = enVivo
        trabajoCanales = viewModelScope.launch { repositorio.cargarCanales(directos) }
    }

    private fun asegurarVideos() {
        if (debeCargarLista(videos.value, videosCargadosEn, ahoraMs(), trabajoVideos?.isActive == true)) {
            cargarVideos()
        }
    }

    private fun asegurarProximos() {
        if (debeCargarLista(proximos.value, proximosCargadosEn, ahoraMs(), trabajoProximos?.isActive == true)) {
            cargarProximos()
        }
    }

    private fun cargarVideos() {
        if (trabajoVideos?.isActive == true) return
        val directos = enVivo
        trabajoVideos = viewModelScope.launch {
            repositorio.cargarVideos(directos)
            videosCargadosEn = ahoraMs()
        }
    }

    private fun cargarProximos() {
        if (trabajoProximos?.isActive == true) return
        val directos = enVivo
        trabajoProximos = viewModelScope.launch {
            repositorio.cargarProximos(directos)
            proximosCargadosEn = ahoraMs()
        }
    }

    private fun recalcularCategorias(directos: List<Directo>) {
        trabajoCategorias?.cancel()
        trabajoCategorias = viewModelScope.launch {
            val lista = categoriasEnVivoSeguidas(directos, despachador, ::caratulasConCache)
            _categorias.value = if (lista.isEmpty()) {
                EstadoSeguidos.Vacio
            } else {
                EstadoSeguidos.Lista(elementos = lista, hayMas = false)
            }
        }
    }

    /** Solo pide las carátulas que aún no conoce: la lista se refresca cada pocos minutos. */
    private suspend fun caratulasConCache(ids: List<String>): Map<String, String?> {
        val faltan = ids.filter { it !in caratulasConocidas }
        if (faltan.isNotEmpty()) {
            if (caratulasConocidas.size > MAXIMO_CARATULAS) caratulasConocidas.clear()
            caratulasConocidas.putAll(caratulas(faltan))
        }
        return ids.associateWith { caratulasConocidas[it] }
    }

    companion object {
        private const val MAXIMO_CARATULAS = 500

        fun factory(
            gestorSesion: GestorSesion,
            clienteHelix: ClienteHelix,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(SeguidosViewModel::class.java)) {
                    return SeguidosViewModel(
                        repositorio = RepositorioCanalesSeguidos(gestorSesion, clienteHelix),
                        caratulas = caratulasDeHelix(gestorSesion, clienteHelix),
                    ) as T
                }
                throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
            }
        }
    }
}

private const val CATEGORIAS_POR_PETICION = 100

/** Las carátulas salen de Helix por id; un 401 renueva el token una vez y, si falla, se queda sin carátulas. */
internal fun caratulasDeHelix(
    gestorSesion: GestorSesion,
    clienteHelix: ClienteHelix,
): suspend (List<String>) -> Map<String, String?> = { ids ->
    var token = gestorSesion.tokenVigente()
    val resultado = HashMap<String, String?>()
    for (lote in ids.distinct().chunked(CATEGORIAS_POR_PETICION)) {
        val actual = token?.takeIf { it.isNotBlank() } ?: break
        var respuesta = clienteHelix.categoriasPorId(actual, lote)
        if (respuesta is ResultadoHelix.NoAutorizado) {
            val nuevo = gestorSesion.renovarToken(actual)?.takeIf { it.isNotBlank() } ?: break
            token = nuevo
            respuesta = clienteHelix.categoriasPorId(nuevo, lote)
        }
        if (respuesta is ResultadoHelix.Ok) {
            respuesta.datos.forEach { resultado[it.id] = it.caratulaUrl }
        }
    }
    resultado
}
