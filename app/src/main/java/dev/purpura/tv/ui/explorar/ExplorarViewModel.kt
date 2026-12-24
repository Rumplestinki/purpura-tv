package dev.purpura.tv.ui.explorar

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.catalogo.CategoriaCatalogo
import dev.purpura.tv.datos.catalogo.CursorCatalogo
import dev.purpura.tv.datos.catalogo.EtiquetaCatalogo
import dev.purpura.tv.datos.catalogo.FiltroCategorias
import dev.purpura.tv.datos.catalogo.FiltroDirectos
import dev.purpura.tv.datos.catalogo.FiltrosDisponibles
import dev.purpura.tv.datos.catalogo.GrupoCategorias
import dev.purpura.tv.datos.catalogo.IdiomaDirecto
import dev.purpura.tv.datos.catalogo.OrdenDirectos
import dev.purpura.tv.datos.catalogo.PaginaCatalogo
import dev.purpura.tv.datos.catalogo.PreferenciaIdiomaDirectos
import dev.purpura.tv.datos.catalogo.RepositorioCatalogo
import dev.purpura.tv.datos.explorar.ResultadoExplorar
import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Qué pestaña, categoría y filtros hay elegidos. Las listas las lleva [CargadorLista].
 *
 * Con [categoriaPropia] sirve a la página de esa categoría: ya nace abierta y las pestañas no cargan.
 */
class ExplorarViewModel internal constructor(
    private val estadoSesion: StateFlow<EstadoSesion>,
    private val cargarCategorias: suspend (FiltroCategorias, CursorCatalogo?) -> ResultadoExplorar<PaginaCatalogo<CategoriaCatalogo>>,
    private val cargarDirectos: suspend (FiltroDirectos, CursorCatalogo?) -> ResultadoExplorar<PaginaCatalogo<Directo>>,
    private val cargarEtiquetas: suspend () -> List<EtiquetaCatalogo> = { emptyList() },
    private val ahoraMs: () -> Long,
    private val reintentarConexion: () -> Unit = {},
    private val leerIdioma: () -> IdiomaDirecto? = { null },
    private val guardarIdioma: (IdiomaDirecto?) -> Unit = {},
    private val categoriaPropia: CategoriaCatalogo? = null,
) : ViewModel() {

    constructor(
        gestorSesion: GestorSesion,
        repositorio: RepositorioCatalogo,
        preferenciaIdioma: PreferenciaIdiomaDirectos,
        categoriaPropia: CategoriaCatalogo? = null,
    ) : this(
        estadoSesion = gestorSesion.estado,
        cargarCategorias = repositorio::categorias,
        cargarDirectos = repositorio::directos,
        cargarEtiquetas = repositorio::etiquetas,
        // Cuenta también el tiempo con la tele en reposo.
        ahoraMs = SystemClock::elapsedRealtime,
        reintentarConexion = gestorSesion::reintentarConexion,
        leerIdioma = preferenciaIdioma::leer,
        guardarIdioma = preferenciaIdioma::guardar,
        categoriaPropia = categoriaPropia,
    )

    private val _pestana = MutableStateFlow(PestanaExplorar.CATEGORIAS)
    val pestana: StateFlow<PestanaExplorar> = _pestana.asStateFlow()

    private val _eleccionCategorias = MutableStateFlow(EleccionCategorias())
    val eleccionCategorias: StateFlow<EleccionCategorias> = _eleccionCategorias.asStateFlow()

    private val _eleccionCanales = MutableStateFlow(EleccionCanales(idioma = leerIdioma()))

    /** La de la pestaña «Canales en vivo». */
    val eleccionCanales: StateFlow<EleccionCanales> = _eleccionCanales.asStateFlow()

    private val _eleccionCategoriaAbierta = MutableStateFlow(_eleccionCanales.value)

    /** La de la categoría abierta: solo comparte el idioma con la pestaña y empieza limpia cada vez. */
    val eleccionCategoriaAbierta: StateFlow<EleccionCanales> = _eleccionCategoriaAbierta.asStateFlow()

    private val _webDisponible = MutableStateFlow(true)

    /** Según la última lista recibida, sea cual sea; decide qué accesos se ven. */
    val webDisponible: StateFlow<Boolean> = _webDisponible.asStateFlow()

    private val _etiquetas = MutableStateFlow<List<EtiquetaCatalogo>?>(null)

    /** `null` mientras se piden; vacía si no están disponibles. */
    val etiquetas: StateFlow<List<EtiquetaCatalogo>?> = _etiquetas.asStateFlow()

    private val _categoriaSeleccionada = MutableStateFlow(categoriaPropia)
    val categoriaSeleccionada: StateFlow<CategoriaCatalogo?> = _categoriaSeleccionada.asStateFlow()

    private val _retornoFoco = MutableStateFlow<RetornoFoco?>(null)
    val retornoFoco: StateFlow<RetornoFoco?> = _retornoFoco.asStateFlow()

    private var retornoAlCerrar: RetornoFoco? = null
    private var idsSeguidas: List<String> = emptyList()
    private var trabajoEtiquetas: Job? = null

    internal val categorias = CargadorLista(
        alcance = viewModelScope,
        estadoSesion = estadoSesion,
        filtroInicial = _eleccionCategorias.value,
        ahoraMs = ahoraMs,
        clave = CategoriaCatalogo::id,
        cumpleFiltro = ::cumpleFiltroCategorias,
        alCargarPrimera = { disponibles, cargadas ->
            anotarDisponibles(disponibles)
            _categoriaSeleccionada.value = _categoriaSeleccionada.value?.let { completarCategoria(it, cargadas) }
        },
        pedir = ::pedirCategorias,
    )

    internal val canales = crearCargadorDirectos()
    internal val canalesCategoria = crearCargadorDirectos(alCargarPrimera = ::completarCabecera)

    init {
        viewModelScope.launch {
            estadoSesion.collect(::manejarCambioSesion)
        }
    }

    fun alAbrirPantalla() {
        // La página de una categoría pudo cambiarlo mientras tanto.
        _eleccionCanales.value = _eleccionCanales.value.copy(idioma = leerIdioma())
        mostrarPestana()
    }

    /** Al volver con una categoría abierta. */
    fun alAbrirCategoria() {
        val categoria = _categoriaSeleccionada.value ?: return
        canalesCategoria.mostrar(_eleccionCategoriaAbierta.value.aFiltro(categoria.id))
    }

    fun seleccionarPestana(pestana: PestanaExplorar) {
        if (_pestana.value == pestana) return
        _pestana.value = pestana
        mostrarPestana()
    }

    internal fun abrirAcceso(acceso: AccesoExplorar, nombre: String) {
        val grupo: GrupoCategorias? = acceso.grupo
        when {
            grupo != null -> {
                _pestana.value = PestanaExplorar.CATEGORIAS
                val etiqueta = EtiquetaCatalogo(id = grupo.idEtiqueta, nombre = nombre)
                elegirCategorias(_eleccionCategorias.value.copy(etiquetas = listOf(etiqueta)))
                mostrarPestana()
            }

            acceso == AccesoExplorar.ESPORTS -> {
                _pestana.value = PestanaExplorar.CANALES
                _eleccionCanales.value = _eleccionCanales.value.copy(etiqueta = ETIQUETA_ESPORTS)
                mostrarPestana()
            }

            else -> {
                val musica = CategoriaCatalogo(id = ID_CATEGORIA_MUSICA, nombre = nombre, caratulaUrl = null)
                abrir(musica, RetornoFoco.AccesoMusica)
            }
        }
    }

    // region Filtros

    fun elegirCategorias(eleccion: EleccionCategorias) {
        if (mismaEleccion(eleccion, _eleccionCategorias.value)) return
        _eleccionCategorias.value = eleccion
        categorias.recargar(eleccion)
    }

    /** Cambia la lista que se esté viendo: la de la pestaña o la de la categoría abierta. */
    fun elegirCanales(eleccion: EleccionCanales) {
        val anterior = eleccionALaVista()
        if (eleccion == anterior) return
        if (eleccion.idioma != anterior.idioma) guardarIdioma(eleccion.idioma)
        val categoria = _categoriaSeleccionada.value
        if (categoria != null) {
            _eleccionCategoriaAbierta.value = eleccion
            // El idioma vale para todo Explorar; la pestaña recarga al volver a ella.
            _eleccionCanales.value = _eleccionCanales.value.copy(idioma = eleccion.idioma)
            canalesCategoria.recargar(eleccion.aFiltro(categoria.id))
        } else {
            _eleccionCanales.value = eleccion
            canales.recargar(eleccion.aFiltro())
        }
    }

    private fun eleccionALaVista(): EleccionCanales =
        if (_categoriaSeleccionada.value != null) _eleccionCategoriaAbierta.value else _eleccionCanales.value

    fun elegirOrdenCategorias(orden: OrdenCategorias) =
        elegirCategorias(_eleccionCategorias.value.copy(orden = orden))

    fun elegirOrdenCanales(orden: OrdenDirectos) = elegirCanales(eleccionALaVista().copy(orden = orden))

    fun quitarFiltrosCategorias() = elegirCategorias(_eleccionCategorias.value.copy(etiquetas = emptyList()))

    fun quitarFiltrosCanales() = elegirCanales(eleccionALaVista().copy(idioma = null, etiqueta = null))

    /** Las etiquetas solo hacen falta al abrir su panel: así no retrasan las carátulas. */
    fun pedirEtiquetas() {
        if (!_etiquetas.value.isNullOrEmpty() || trabajoEtiquetas?.isActive == true) return
        _etiquetas.value = null
        trabajoEtiquetas = viewModelScope.launch { _etiquetas.value = cargarEtiquetas() }
    }

    /** Categorías de los canales que sigues, de más a menos canales. */
    fun actualizarCategoriasSeguidas(ids: List<String>) {
        val faltaban = idsSeguidas.isEmpty() && ids.isNotEmpty()
        idsSeguidas = ids
        // Si llegan tarde, la lista ya ordenada sin ellas se corrige sin quitar el foco de su sitio.
        if (faltaban && _eleccionCategorias.value.orden == OrdenCategorias.RECOMENDADO) {
            categorias.actualizar(soloSiEsVieja = false)
        }
    }

    // endregion

    // region Categoría abierta

    fun abrirCategoria(categoria: CategoriaCatalogo) = abrir(categoria, RetornoFoco.Tarjeta(categoria.id))

    private fun abrir(categoria: CategoriaCatalogo, retorno: RetornoFoco) {
        retornoAlCerrar = retorno
        _retornoFoco.value = null
        val cargadas = (categorias.estado.value as? EstadoLista.Listo)?.elementos.orEmpty()
        _categoriaSeleccionada.value = completarCategoria(categoria, cargadas)
        canalesCategoria.claveEnfocada = null
        val eleccion = EleccionCanales(idioma = _eleccionCanales.value.idioma)
        _eleccionCategoriaAbierta.value = eleccion
        canalesCategoria.recargar(eleccion.aFiltro(categoria.id))
    }

    fun cerrarCategoria() {
        canalesCategoria.cancelar()
        _retornoFoco.value = retornoAlCerrar
        _categoriaSeleccionada.value = null
        // Si dentro cambió el idioma, la pestaña se pone al día; si no, sigue como estaba.
        mostrarPestana()
    }

    fun consumirRetornoFoco() {
        _retornoFoco.value = null
    }

    fun limpiarSeleccionAlCambiarDestino() {
        canalesCategoria.cancelar()
        retornoAlCerrar = null
        _retornoFoco.value = null
        _categoriaSeleccionada.value = null
    }

    // endregion

    fun reintentar() {
        if (estadoSesion.value is EstadoSesion.SinConexion) {
            reintentarConexion()
            return
        }
        when {
            _categoriaSeleccionada.value != null -> canalesCategoria.reintentar()
            _pestana.value == PestanaExplorar.CANALES -> canales.reintentar()
            else -> categorias.reintentar()
        }
    }

    private fun mostrarPestana() {
        when (_pestana.value) {
            PestanaExplorar.CATEGORIAS -> categorias.mostrar(_eleccionCategorias.value)
            PestanaExplorar.CANALES -> canales.mostrar(_eleccionCanales.value.aFiltro())
        }
    }

    private fun manejarCambioSesion(sesion: EstadoSesion) {
        if (sesion !is EstadoSesion.Conectado) {
            categorias.alPerderSesion(sesion)
            canales.alPerderSesion(sesion)
            canalesCategoria.alPerderSesion(sesion)
            return
        }
        if (categoriaPropia != null) {
            alAbrirCategoria()
            return
        }
        // Si ya hay lista, puede que al volver no hubiera red todavía: se mira ahora si es vieja.
        categorias.mostrar(_eleccionCategorias.value)
        if (_pestana.value == PestanaExplorar.CANALES) mostrarPestana()
        alAbrirCategoria()
    }

    private suspend fun pedirCategorias(
        eleccion: EleccionCategorias,
        cursor: CursorCatalogo?,
    ): ResultadoExplorar<PaginaCatalogo<CategoriaCatalogo>> {
        val resultado = cargarCategorias(FiltroCategorias(eleccion.etiquetas.map { it.id }), cursor)
        // Solo la primera página: subir lo que llega después movería las tarjetas bajo el foco.
        val ordenar = cursor == null && eleccion.orden == OrdenCategorias.RECOMENDADO
        if (!ordenar || resultado !is ResultadoExplorar.Ok) return resultado
        val pagina = resultado.datos
        return ResultadoExplorar.Ok(pagina.copy(elementos = ordenarRecomendadas(pagina.elementos, idsSeguidas)))
    }

    /**
     * La página de una categoría pinta primero sus canales; los espectadores y etiquetas de la
     * cabecera salen de la lista de categorías, que solo los trae con la web disponible.
     */
    private fun completarCabecera(disponibles: FiltrosDisponibles) {
        if (categoriaPropia == null || disponibles != FiltrosDisponibles.TODOS) return
        categorias.mostrar(_eleccionCategorias.value)
    }

    private fun crearCargadorDirectos(alCargarPrimera: (FiltrosDisponibles) -> Unit = {}) = CargadorLista(
        alcance = viewModelScope,
        estadoSesion = estadoSesion,
        filtroInicial = _eleccionCanales.value.aFiltro(),
        ahoraMs = ahoraMs,
        clave = { directo: Directo -> directo.login.lowercase() },
        cumpleFiltro = ::cumpleFiltroCanales,
        alCargarPrimera = { disponibles, _ ->
            anotarDisponibles(disponibles)
            alCargarPrimera(disponibles)
        },
        pedir = { filtro, cursor -> cargarDirectos(filtro, cursor) },
    )

    private fun anotarDisponibles(disponibles: FiltrosDisponibles) {
        _webDisponible.value = disponibles == FiltrosDisponibles.TODOS
    }

    companion object {
        fun factory(
            gestorSesion: GestorSesion,
            repositorio: RepositorioCatalogo,
            preferenciaIdioma: PreferenciaIdiomaDirectos,
            categoriaPropia: CategoriaCatalogo? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(ExplorarViewModel::class.java)) {
                    return ExplorarViewModel(gestorSesion, repositorio, preferenciaIdioma, categoriaPropia) as T
                }
                throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
            }
        }
    }
}
