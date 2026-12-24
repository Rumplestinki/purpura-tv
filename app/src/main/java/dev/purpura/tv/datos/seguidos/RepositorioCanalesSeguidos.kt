package dev.purpura.tv.datos.seguidos

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.explorar.ProveedorSesionExplorar
import dev.purpura.tv.datos.helix.CanalSeguido
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.DirectoProgramado
import dev.purpura.tv.datos.helix.PerfilBreve
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.helix.VideoDeCanal
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.perfiles.PerfilesCanales
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Lo que Siguiendo necesita además de quién está en vivo: la lista de canales que sigues, sus
 * videos más recientes y sus próximos directos.
 *
 * Los tres cargan con una función `cargar…` y se leen en su [StateFlow]. Los videos y los próximos
 * se piden canal por canal en tandas; `cargarMas…` pide la siguiente. Si la corrutina que llama se
 * cancela (se cierra la pantalla), las peticiones pendientes se cancelan con ella.
 */
class RepositorioCanalesSeguidos internal constructor(
    private val proveedorSesion: ProveedorSesionExplorar,
    private val fuente: FuenteSeguidosHelix,
    private val perfiles: PerfilesCanales? = null,
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
    /** Para los canales y para cuando no hay token. */
    private val mensajeError: String = MENSAJE_ERROR_GENERICO,
    private val mensajeLimiteExcedido: String = MENSAJE_LIMITE_EXCEDIDO,
    /** Donde se ordena y se mezcla; las pruebas ponen uno propio. */
    private val despachador: CoroutineDispatcher = Dispatchers.Default,
) {

    constructor(
        gestorSesion: GestorSesion,
        clienteHelix: ClienteHelix,
        mensajeError: String = MENSAJE_ERROR_GENERICO,
        mensajeLimiteExcedido: String = MENSAJE_LIMITE_EXCEDIDO,
    ) : this(
        proveedorSesion = object : ProveedorSesionExplorar {
            override val estadoActual: EstadoSesion
                get() = gestorSesion.estado.value

            override suspend fun tokenVigente(): String? = gestorSesion.tokenVigente()

            override suspend fun renovarToken(tokenRechazado: String): String? =
                gestorSesion.renovarToken(tokenRechazado)
        },
        fuente = fuenteSeguidosDe(clienteHelix),
        perfiles = clienteHelix.perfiles,
        mensajeError = mensajeError,
        mensajeLimiteExcedido = mensajeLimiteExcedido,
    )

    private val cacheCanales = CacheTemporal<String, List<CanalSeguido>>(DURACION_CANALES_MS, 1, ahoraMs)
    private val cacheVideos = CacheTemporal<String, List<VideoDeCanal>>(DURACION_VIDEOS_MS, MAXIMO_EN_CACHE, ahoraMs)
    private val cacheProximos =
        CacheTemporal<String, List<DirectoProgramado>>(DURACION_PROXIMOS_MS, MAXIMO_EN_CACHE, ahoraMs)

    @Volatile
    private var cuenta: String? = null

    private val cerrojoCanales = Mutex()
    private val _canales = MutableStateFlow<EstadoSeguidos<CanalSeguidoEnLista>>(EstadoSeguidos.Cargando)

    /** Canales que sigues: en vivo primero, por espectadores; luego por nombre. */
    val canales: StateFlow<EstadoSeguidos<CanalSeguidoEnLista>> = _canales.asStateFlow()

    private val listaVideos = ListaPorTandas<List<VideoDeCanal>, VideoSeguido>(
        cache = cacheVideos,
        pedir = { token, canal -> fuente.videosDeCanal(token, canal.id, VIDEOS_POR_CANAL) },
        combinar = ::sumarVideos,
        perfiles = ::perfilesDe,
        despachador = despachador,
        cuentaActual = { cuenta },
        mensajeError = MENSAJE_ERROR_VIDEOS,
        mensajeLimite = mensajeLimiteExcedido,
        maximoElementos = MAXIMO_VIDEOS,
    )

    private val listaProximos = ListaPorTandas<List<DirectoProgramado>, ProximoSeguido>(
        cache = cacheProximos,
        pedir = { token, canal -> fuente.proximos(token, canal.id) },
        combinar = ::sumarProximos,
        perfiles = ::perfilesDe,
        despachador = despachador,
        cuentaActual = { cuenta },
        mensajeError = MENSAJE_ERROR_PROXIMOS,
        mensajeLimite = mensajeLimiteExcedido,
    )

    /** Videos más recientes de tus canales, del más nuevo al más viejo dentro de cada tanda. */
    val videos: StateFlow<EstadoSeguidos<VideoSeguido>> = listaVideos.estado

    /** Próximos directos de los siguientes 7 días, del más cercano al más lejano (máximo 20). */
    val proximos: StateFlow<EstadoSeguidos<ProximoSeguido>> = listaProximos.estado

    suspend fun cargarCanales(enVivo: List<Directo>) {
        cerrojoCanales.withLock { cargarCanalesConCerrojo(enVivo) }
    }

    private suspend fun cargarCanalesConCerrojo(enVivo: List<Directo>) {
        val previo = _canales.value
        if (previo !is EstadoSeguidos.Lista) _canales.value = EstadoSeguidos.Cargando
        var terminado = false
        try {
            _canales.value = when (val preparacion = preparar()) {
                is Preparacion.Fallo -> preparacion.estado
                is Preparacion.Lista -> estadoDeCanales(preparacion, enVivo)
            }
            terminado = true
        } finally {
            // Si la pantalla se cierra a medias, la lista vuelve a como estaba.
            if (!terminado) _canales.value = previo
        }
    }

    /** Primera tanda de videos; con eso basta para Resumen. */
    suspend fun cargarVideos(enVivo: List<Directo>) =
        listaVideos.cargar(preparar = ::preparar) { ordenarParaTandas(it, enVivo) }

    suspend fun cargarMasVideos() = listaVideos.cargarMas(::sesionAbierta)

    /** Primera tanda de próximos directos. */
    suspend fun cargarProximos(enVivo: List<Directo>) =
        listaProximos.cargar(preparar = ::preparar) { ordenarParaTandas(it, enVivo) }

    suspend fun cargarMasProximos() = listaProximos.cargarMas(::sesionAbierta)

    private suspend fun estadoDeCanales(
        preparacion: Preparacion.Lista,
        enVivo: List<Directo>,
    ): EstadoSeguidos<CanalSeguidoEnLista> {
        if (preparacion.canales.isEmpty()) return EstadoSeguidos.Vacio
        val perfiles = perfilesDe(preparacion.sesion.token, preparacion.canales.map { it.id })
        val ordenados = withContext(despachador) { ordenarCanalesSeguidos(preparacion.canales, enVivo, perfiles) }
        return EstadoSeguidos.Lista(elementos = ordenados, hayMas = false)
    }

    // --- Sesión y canales -------------------------------------------------------------------

    /** Abre la sesión y trae la lista de canales (de la caché si sigue vigente). */
    private suspend fun preparar(): Preparacion {
        val sesion = when (val apertura = abrirSesion()) {
            is Apertura.Fallo -> return Preparacion.Fallo(apertura.estado)
            is Apertura.Abierta -> apertura.sesion
        }
        return when (val lista = listaDeCanales(sesion)) {
            is ListaCanales.Fallo -> Preparacion.Fallo(estadoDeParada(lista.parada))
            is ListaCanales.Ok -> Preparacion.Lista(sesion, lista.canales)
        }
    }

    private suspend fun sesionAbierta(): SesionSeguidos? = (abrirSesion() as? Apertura.Abierta)?.sesion

    private sealed interface Apertura {
        class Fallo(val estado: EstadoSeguidos<Nothing>) : Apertura
        class Abierta(val sesion: SesionSeguidos) : Apertura
    }

    private suspend fun abrirSesion(): Apertura {
        val conectado = proveedorSesion.estadoActual as? EstadoSesion.Conectado
        alinearCuenta(conectado?.userId)
        if (conectado == null) return Apertura.Fallo(EstadoSeguidos.SinSesion)

        val token = proveedorSesion.tokenVigente()
        if (token.isNullOrBlank()) {
            // Sin token pero con la sesión abierta: Twitch no contestó, no es que haya caducado.
            return Apertura.Fallo(
                if (proveedorSesion.estadoActual is EstadoSesion.Conectado) {
                    EstadoSeguidos.Error(mensajeError)
                } else {
                    EstadoSeguidos.SinSesion
                },
            )
        }
        return Apertura.Abierta(SesionSeguidos(conectado.userId, token, proveedorSesion))
    }

    /** Al cambiar de cuenta (o cerrar sesión) no queda nada de la anterior, ni en caché ni en pantalla. */
    private fun alinearCuenta(userId: String?) {
        if (userId == cuenta) return
        cuenta = userId
        cacheCanales.vaciar()
        cacheVideos.vaciar()
        cacheProximos.vaciar()
        val estado = if (userId == null) EstadoSeguidos.SinSesion else EstadoSeguidos.Cargando
        _canales.value = estado
        listaVideos.reiniciar(estado)
        listaProximos.reiniciar(estado)
    }

    private sealed interface ListaCanales {
        class Ok(val canales: List<CanalSeguido>) : ListaCanales
        class Fallo(val parada: Parada) : ListaCanales
    }

    /** Todas las páginas (máximo [MAXIMO_PAGINAS_CANALES]). Con una lista a medias no se guarda caché. */
    private suspend fun listaDeCanales(sesion: SesionSeguidos): ListaCanales {
        cacheCanales.obtener(sesion.userId)?.let { return ListaCanales.Ok(it) }

        val acumulados = LinkedHashMap<String, CanalSeguido>()
        val cursoresVistos = HashSet<String>()
        var cursor: String? = null
        var paginas = 0
        var completa = true
        do {
            val cursorActual = cursor
            val respuesta = sesion.pedir { token -> fuente.canalesSeguidos(token, sesion.userId, cursorActual) }
            if (respuesta !is ResultadoHelix.Ok) {
                // Un 429 o un fallo a medias conserva lo ya cargado; sin nada, es error.
                if (acumulados.isEmpty()) return ListaCanales.Fallo(paradaDe(respuesta))
                completa = false
                break
            }
            respuesta.datos.canales.forEach { acumulados.putIfAbsent(it.id, it) }
            cursor = respuesta.datos.cursorSiguiente?.takeIf { cursoresVistos.add(it) }
            paginas++
        } while (cursor != null && paginas < MAXIMO_PAGINAS_CANALES)

        val canales = acumulados.values.toList()
        if (completa) cacheCanales.guardar(sesion.userId, canales)
        return ListaCanales.Ok(canales)
    }

    private fun paradaDe(respuesta: ResultadoHelix<*>): Parada = when (respuesta) {
        ResultadoHelix.NoAutorizado -> Parada.SESION_CADUCADA
        is ResultadoHelix.LimiteExcedido -> Parada.LIMITE
        else -> Parada.ERROR
    }

    private fun estadoDeParada(parada: Parada): EstadoSeguidos<Nothing> = when (parada) {
        Parada.SESION_CADUCADA -> EstadoSeguidos.SinSesion
        Parada.LIMITE -> EstadoSeguidos.Error(mensajeLimiteExcedido)
        Parada.ERROR -> EstadoSeguidos.Error(mensajeError)
    }

    private suspend fun perfilesDe(token: String, ids: List<String>): Map<String, PerfilBreve> =
        perfiles?.obtener(token, ids).orEmpty()

    // --- Cómo se suman las tandas -----------------------------------------------------------

    /** Lo ya mostrado no se mueve: los videos nuevos van detrás, ordenados entre ellos. */
    private fun sumarVideos(
        acumulados: List<VideoSeguido>,
        lote: List<Pair<CanalSeguido, List<VideoDeCanal>>>,
        perfiles: Map<String, PerfilBreve>,
    ): List<VideoSeguido> {
        val vistos = acumulados.mapTo(HashSet()) { it.video.vod.id }
        val nuevos = lote
            .flatMap { (_, videos) -> videos }
            .filter { vistos.add(it.vod.id) }
            .sortedByDescending { it.creadoEn }
            .map { VideoSeguido(it, perfiles[it.idCanal]?.avatarUrl, perfiles[it.idCanal]?.esPartner ?: false) }
        return (acumulados + nuevos).take(MAXIMO_VIDEOS)
    }

    /** Los próximos de los siguientes 7 días: sin los que ya empezaron, del más cercano al más lejano. */
    private fun sumarProximos(
        acumulados: List<ProximoSeguido>,
        lote: List<Pair<CanalSeguido, List<DirectoProgramado>>>,
        perfiles: Map<String, PerfilBreve>,
    ): List<ProximoSeguido> {
        val ahora = Instant.ofEpochMilli(ahoraMs())
        val limite = ahora.plus(DIAS_PROXIMOS, ChronoUnit.DAYS)
        val nuevos = lote.flatMap { (canal, programados) ->
            programados
                .filter { it.inicio.isAfter(ahora) && !it.inicio.isAfter(limite) }
                .map {
                    val perfil = perfiles[canal.id]
                    ProximoSeguido(
                        it, canal.id, canal.login, canal.nombreVisible, perfil?.avatarUrl, perfil?.esPartner ?: false,
                    )
                }
        }
        return (acumulados + nuevos)
            .distinctBy { it.idCanal to it.programado.id }
            .sortedBy { it.programado.inicio }
            .take(MAXIMO_PROXIMOS)
    }

    companion object {
        const val MENSAJE_ERROR_GENERICO = "No se pudieron cargar tus canales. Inténtalo de nuevo."
        const val MENSAJE_ERROR_VIDEOS = "No se pudieron cargar los videos. Inténtalo de nuevo."
        const val MENSAJE_ERROR_PROXIMOS = "No se pudieron cargar los próximos directos. Inténtalo de nuevo."
        const val MENSAJE_LIMITE_EXCEDIDO = "Twitch está limitando las peticiones. Inténtalo en unos momentos."

        const val DURACION_CANALES_MS = 30 * 60_000L
        const val DURACION_VIDEOS_MS = 15 * 60_000L
        const val DURACION_PROXIMOS_MS = 60 * 60_000L
        const val MAXIMO_PAGINAS_CANALES = 10
        const val VIDEOS_POR_CANAL = 3
        const val MAXIMO_VIDEOS = 300
        const val MAXIMO_PROXIMOS = 20
        const val DIAS_PROXIMOS = 7L
        private const val MAXIMO_EN_CACHE = 300
    }
}
