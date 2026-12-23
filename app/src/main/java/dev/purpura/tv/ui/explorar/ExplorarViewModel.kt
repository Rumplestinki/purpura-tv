package dev.purpura.tv.ui.explorar

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.explorar.RepositorioExplorar
import dev.purpura.tv.datos.explorar.ResultadoExplorar
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.PaginaCategorias
import dev.purpura.tv.datos.helix.PaginaDirectos
import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ExplorarViewModel internal constructor(
    private val estadoSesion: StateFlow<EstadoSesion>,
    private val cargarCategorias: suspend (cursor: String?) -> ResultadoExplorar<PaginaCategorias>,
    private val cargarDirectosCategoria: suspend (idCategoria: String, cursor: String?) -> ResultadoExplorar<PaginaDirectos>,
    private val ahoraMs: () -> Long,
    private val reintentarConexion: () -> Unit = {},
) : ViewModel() {

    constructor(
        gestorSesion: GestorSesion,
        repositorio: RepositorioExplorar,
    ) : this(
        estadoSesion = gestorSesion.estado,
        cargarCategorias = repositorio::categoriasTop,
        cargarDirectosCategoria = repositorio::directosPorCategoria,
        // Cuenta también el tiempo con la tele en reposo.
        ahoraMs = SystemClock::elapsedRealtime,
        reintentarConexion = gestorSesion::reintentarConexion,
    )

    private val _estado = MutableStateFlow<EstadoExplorar>(EstadoExplorar.Cargando)
    val estado: StateFlow<EstadoExplorar> = _estado.asStateFlow()

    private val _categoriaSeleccionada = MutableStateFlow<Categoria?>(null)
    val categoriaSeleccionada: StateFlow<Categoria?> = _categoriaSeleccionada.asStateFlow()

    private val _estadoCategoria = MutableStateFlow<EstadoCategoriaDirectos>(EstadoCategoriaDirectos.Cargando)
    val estadoCategoria: StateFlow<EstadoCategoriaDirectos> = _estadoCategoria.asStateFlow()

    private val _idCategoriaParaRestaurarFoco = MutableStateFlow<String?>(null)
    val idCategoriaParaRestaurarFoco: StateFlow<String?> = _idCategoriaParaRestaurarFoco.asStateFlow()

    // Los de paginación llevan «cargar más» y la actualización en silencio: nunca van a la vez.
    private var trabajoCategorias: Job? = null
    private var trabajoPaginacionCategorias: Job? = null
    private var trabajoCategoriaDirectos: Job? = null
    private var trabajoPaginacionDirectos: Job? = null
    private var cargaCategoriasMs = 0L
    private var cargaDirectosMs = 0L
    private var idCategoriaEnfocada: String? = null
    private var loginEnfocado: String? = null
    private var userIdCargado: String? = null
    private var cursorCategorias: String? = null
    private var cursorDirectos: String? = null
    private var ultimaCategoriaAbiertaId: String? = null

    init {
        viewModelScope.launch {
            estadoSesion.collect { sesion ->
                manejarCambioSesion(sesion)
            }
        }
    }

    fun alEnfocarCategoria(categoria: Categoria) {
        idCategoriaEnfocada = categoria.id
    }

    fun alEnfocarDirecto(directo: Directo) {
        loginEnfocado = directo.login
    }

    /** Al volver con una categoría abierta. */
    fun alAbrirCategoria() {
        if (estadoSesion.value is EstadoSesion.Conectado) actualizarDirectosSiToca()
    }

    fun alAbrirPantalla() {
        val sesion = estadoSesion.value
        if (sesion is EstadoSesion.Conectado) {
            val yaCargado = userIdCargado == sesion.userId && _estado.value is EstadoExplorar.Listo
            if (yaCargado) {
                actualizarCategoriasSiToca()
            } else if (trabajoCategorias?.isActive != true) {
                solicitarPrimeraPaginaCategorias(userId = sesion.userId)
            }
        }
    }

    fun reintentarCategorias() {
        val sesion = estadoSesion.value
        if (sesion is EstadoSesion.Conectado) {
            solicitarPrimeraPaginaCategorias(userId = sesion.userId)
        } else if (sesion is EstadoSesion.SinConexion) {
            reintentarConexion()
        } else {
            _estado.value = EstadoExplorar.SinSesion
        }
    }

    fun cargarMasCategorias() {
        val actual = _estado.value as? EstadoExplorar.Listo ?: return
        val cursorActual = cursorCategorias ?: return
        if (actual.cargandoMas || trabajoCategorias?.isActive == true) return
        if (estadoSesion.value !is EstadoSesion.Conectado) return

        // Lo que pide la persona va antes que una actualización en silencio.
        trabajoPaginacionCategorias?.cancel()
        _estado.value = actual.copy(cargandoMas = true)
        trabajoPaginacionCategorias = viewModelScope.launch {
            val resultado = cargarCategorias(cursorActual)
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            val vigente = _estado.value as? EstadoExplorar.Listo ?: return@launch

            when (resultado) {
                is ResultadoExplorar.Ok -> {
                    val pagina = resultado.datos
                    val idsExistentes = vigente.categorias.mapTo(HashSet()) { it.id }
                    val nuevas = pagina.categorias.filter { idsExistentes.add(it.id) }
                    val siguienteCursor = pagina.cursorSiguiente
                        ?.takeIf { it != cursorActual }
                    cursorCategorias = siguienteCursor
                    _estado.value = EstadoExplorar.Listo(
                        categorias = vigente.categorias + nuevas,
                        hayMasPaginas = siguienteCursor != null,
                        cargandoMas = false,
                    )
                }

                ResultadoExplorar.SinSesion -> {
                    cursorCategorias = null
                    _estado.value = EstadoExplorar.SinSesion
                }

                ResultadoExplorar.SesionCaducada -> {
                    cursorCategorias = null
                    _estado.value = EstadoExplorar.SesionCaducada
                }

                is ResultadoExplorar.Error -> {
                    _estado.value = vigente.copy(cargandoMas = false)
                }
            }
        }
    }

    fun abrirCategoria(categoria: Categoria) {
        ultimaCategoriaAbiertaId = categoria.id
        _idCategoriaParaRestaurarFoco.value = null
        _categoriaSeleccionada.value = categoria
        val sesion = estadoSesion.value
        if (sesion is EstadoSesion.Conectado) {
            solicitarPrimeraPaginaDirectos(categoria.id)
        } else {
            trabajoCategoriaDirectos?.cancel()
            trabajoPaginacionDirectos?.cancel()
            cursorDirectos = null
            _estadoCategoria.value = EstadoCategoriaDirectos.SinSesion
        }
    }

    fun cerrarCategoria() {
        trabajoCategoriaDirectos?.cancel()
        trabajoPaginacionDirectos?.cancel()
        cursorDirectos = null
        _idCategoriaParaRestaurarFoco.value = ultimaCategoriaAbiertaId
        _categoriaSeleccionada.value = null
    }

    fun consumirRestauracionFoco() {
        _idCategoriaParaRestaurarFoco.value = null
    }

    fun limpiarSeleccionAlCambiarDestino() {
        trabajoCategoriaDirectos?.cancel()
        trabajoPaginacionDirectos?.cancel()
        cursorDirectos = null
        ultimaCategoriaAbiertaId = null
        _idCategoriaParaRestaurarFoco.value = null
        _categoriaSeleccionada.value = null
    }

    fun reintentarCategoria() {
        val categoria = _categoriaSeleccionada.value ?: return
        val sesion = estadoSesion.value
        if (sesion is EstadoSesion.Conectado) {
            solicitarPrimeraPaginaDirectos(categoria.id)
        } else if (sesion is EstadoSesion.SinConexion) {
            reintentarConexion()
        } else {
            _estadoCategoria.value = EstadoCategoriaDirectos.SinSesion
        }
    }

    fun cargarMasDirectosCategoria() {
        val categoria = _categoriaSeleccionada.value ?: return
        val actual = _estadoCategoria.value as? EstadoCategoriaDirectos.Listo ?: return
        val cursorActual = cursorDirectos ?: return
        if (actual.cargandoMas || trabajoCategoriaDirectos?.isActive == true) return
        if (estadoSesion.value !is EstadoSesion.Conectado) return

        trabajoPaginacionDirectos?.cancel()
        _estadoCategoria.value = actual.copy(cargandoMas = true)
        trabajoPaginacionDirectos = viewModelScope.launch {
            val resultado = cargarDirectosCategoria(categoria.id, cursorActual)
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            if (_categoriaSeleccionada.value?.id != categoria.id) return@launch
            val vigente = _estadoCategoria.value as? EstadoCategoriaDirectos.Listo ?: return@launch

            when (resultado) {
                is ResultadoExplorar.Ok -> {
                    val pagina = resultado.datos
                    val loginsExistentes = vigente.directos.mapTo(HashSet()) { it.login.lowercase() }
                    val nuevos = pagina.directos.filter { loginsExistentes.add(it.login.lowercase()) }
                    val siguienteCursor = pagina.cursorSiguiente
                        ?.takeIf { it != cursorActual }
                    cursorDirectos = siguienteCursor
                    _estadoCategoria.value = EstadoCategoriaDirectos.Listo(
                        directos = vigente.directos + nuevos,
                        hayMasPaginas = siguienteCursor != null,
                        cargandoMas = false,
                    )
                }

                ResultadoExplorar.SinSesion -> {
                    cursorDirectos = null
                    _estadoCategoria.value = EstadoCategoriaDirectos.SinSesion
                }

                ResultadoExplorar.SesionCaducada -> {
                    cursorDirectos = null
                    _estadoCategoria.value = EstadoCategoriaDirectos.SesionCaducada
                }

                is ResultadoExplorar.Error -> {
                    _estadoCategoria.value = vigente.copy(cargandoMas = false)
                }
            }
        }
    }

    private fun manejarCambioSesion(sesion: EstadoSesion) {
        when (sesion) {
            EstadoSesion.Restaurando -> {
                if (_estado.value !is EstadoExplorar.Listo) {
                    _estado.value = EstadoExplorar.Cargando
                }
                if (_categoriaSeleccionada.value != null &&
                    _estadoCategoria.value !is EstadoCategoriaDirectos.Listo
                ) {
                    _estadoCategoria.value = EstadoCategoriaDirectos.Cargando
                }
            }

            is EstadoSesion.Conectado -> {
                val cambioCuenta = userIdCargado != sesion.userId
                val necesitaCargar = cambioCuenta || _estado.value !is EstadoExplorar.Listo
                // Si ya hay lista, puede que al volver no hubiera red todavía: se mira ahora.
                if (necesitaCargar) {
                    solicitarPrimeraPaginaCategorias(userId = sesion.userId)
                } else {
                    actualizarCategoriasSiToca()
                }
                val categoriaActiva = _categoriaSeleccionada.value ?: return
                if (cambioCuenta || _estadoCategoria.value !is EstadoCategoriaDirectos.Listo) {
                    solicitarPrimeraPaginaDirectos(categoriaActiva.id)
                } else {
                    actualizarDirectosSiToca()
                }
            }

            EstadoSesion.SinConexion -> manejarSinConexion()

            is EstadoSesion.SinSesion,
            is EstadoSesion.EsperandoAprobacion,
            EstadoSesion.PidiendoCodigo,
            is EstadoSesion.Error,
            -> {
                trabajoCategorias?.cancel()
                trabajoPaginacionCategorias?.cancel()
                trabajoCategoriaDirectos?.cancel()
                trabajoPaginacionDirectos?.cancel()
                userIdCargado = null
                cursorCategorias = null
                cursorDirectos = null
                _estado.value = EstadoExplorar.SinSesion
                if (_categoriaSeleccionada.value != null) {
                    _estadoCategoria.value = EstadoCategoriaDirectos.SinSesion
                }
            }
        }
    }

    // Sin red no se borra lo que ya hay en pantalla; solo se cierran las cargas a medias.
    private fun manejarSinConexion() {
        trabajoPaginacionCategorias?.cancel()
        trabajoPaginacionDirectos?.cancel()
        val categorias = _estado.value
        if (categorias is EstadoExplorar.Listo) {
            if (categorias.cargandoMas) _estado.value = categorias.copy(cargandoMas = false)
        } else {
            trabajoCategorias?.cancel()
            userIdCargado = null
            cursorCategorias = null
            _estado.value = EstadoExplorar.Error(GestorSesion.MENSAJE_SIN_CONEXION)
        }
        if (_categoriaSeleccionada.value == null) return
        val directos = _estadoCategoria.value
        if (directos is EstadoCategoriaDirectos.Listo) {
            if (directos.cargandoMas) _estadoCategoria.value = directos.copy(cargandoMas = false)
        } else {
            trabajoCategoriaDirectos?.cancel()
            cursorDirectos = null
            _estadoCategoria.value = EstadoCategoriaDirectos.Error(GestorSesion.MENSAJE_SIN_CONEXION)
        }
    }

    private fun solicitarPrimeraPaginaCategorias(userId: String) {
        trabajoCategorias?.cancel()
        trabajoPaginacionCategorias?.cancel()
        cursorCategorias = null
        _estado.value = EstadoExplorar.Cargando
        trabajoCategorias = viewModelScope.launch {
            val resultado = cargarCategorias(null)
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch

            when (resultado) {
                is ResultadoExplorar.Ok -> {
                    userIdCargado = userId
                    cargaCategoriasMs = ahoraMs()
                    val pagina = resultado.datos
                    val categoriasUnicas = pagina.categorias.distinctBy { it.id }
                    cursorCategorias = pagina.cursorSiguiente
                    _estado.value = EstadoExplorar.Listo(
                        categorias = categoriasUnicas,
                        hayMasPaginas = pagina.cursorSiguiente != null,
                        cargandoMas = false,
                    )
                }

                ResultadoExplorar.SinSesion -> _estado.value = EstadoExplorar.SinSesion
                ResultadoExplorar.SesionCaducada -> _estado.value = EstadoExplorar.SesionCaducada
                is ResultadoExplorar.Error -> _estado.value = EstadoExplorar.Error(resultado.mensaje)
            }
        }
    }

    private fun actualizarCategoriasSiToca() {
        val actual = _estado.value as? EstadoExplorar.Listo ?: return
        if (ahoraMs() - cargaCategoriasMs < ANTIGUEDAD_MAXIMA_MS) return
        if (trabajoCategorias?.isActive == true || trabajoPaginacionCategorias?.isActive == true) return
        trabajoPaginacionCategorias = viewModelScope.launch {
            val recarga = recargarPaginas(actual.categorias.size, Categoria::id) { cursor ->
                val resultado = cargarCategorias(cursor)
                if (resultado is ResultadoExplorar.Ok) {
                    PaginaRecargada(resultado.datos.categorias, resultado.datos.cursorSiguiente)
                } else {
                    null
                }
            } ?: return@launch
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            cargaCategoriasMs = ahoraMs()
            cursorCategorias = recarga.cursorSiguiente
            _estado.value = EstadoExplorar.Listo(
                categorias = conservarEnfocado(
                    anteriores = actual.categorias,
                    nuevos = recarga.elementos,
                    claveEnfocada = idCategoriaEnfocada,
                    clave = Categoria::id,
                ),
                hayMasPaginas = recarga.cursorSiguiente != null,
            )
        }
    }

    private fun actualizarDirectosSiToca() {
        val categoria = _categoriaSeleccionada.value ?: return
        val actual = _estadoCategoria.value as? EstadoCategoriaDirectos.Listo ?: return
        if (ahoraMs() - cargaDirectosMs < ANTIGUEDAD_MAXIMA_MS) return
        if (trabajoCategoriaDirectos?.isActive == true || trabajoPaginacionDirectos?.isActive == true) return
        trabajoPaginacionDirectos = viewModelScope.launch {
            val recarga = recargarPaginas(actual.directos.size, ::claveDirecto) { cursor ->
                val resultado = cargarDirectosCategoria(categoria.id, cursor)
                if (resultado is ResultadoExplorar.Ok) {
                    PaginaRecargada(resultado.datos.directos, resultado.datos.cursorSiguiente)
                } else {
                    null
                }
            } ?: return@launch
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            cargaDirectosMs = ahoraMs()
            cursorDirectos = recarga.cursorSiguiente
            _estadoCategoria.value = EstadoCategoriaDirectos.Listo(
                directos = conservarEnfocado(
                    anteriores = actual.directos,
                    nuevos = recarga.elementos,
                    claveEnfocada = loginEnfocado?.lowercase(),
                    clave = ::claveDirecto,
                ),
                hayMasPaginas = recarga.cursorSiguiente != null,
            )
        }
    }

    private fun claveDirecto(directo: Directo): String = directo.login.lowercase()

    private fun solicitarPrimeraPaginaDirectos(idCategoria: String) {
        trabajoCategoriaDirectos?.cancel()
        trabajoPaginacionDirectos?.cancel()
        cursorDirectos = null
        _estadoCategoria.value = EstadoCategoriaDirectos.Cargando
        trabajoCategoriaDirectos = viewModelScope.launch {
            val resultado = cargarDirectosCategoria(idCategoria, null)
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            if (_categoriaSeleccionada.value?.id != idCategoria) return@launch

            when (resultado) {
                is ResultadoExplorar.Ok -> {
                    val pagina = resultado.datos
                    cargaDirectosMs = ahoraMs()
                    val directosUnicos = pagina.directos.distinctBy { it.login.lowercase() }
                    cursorDirectos = pagina.cursorSiguiente
                    _estadoCategoria.value = EstadoCategoriaDirectos.Listo(
                        directos = directosUnicos,
                        hayMasPaginas = pagina.cursorSiguiente != null,
                        cargandoMas = false,
                    )
                }

                ResultadoExplorar.SinSesion -> {
                    _estadoCategoria.value = EstadoCategoriaDirectos.SinSesion
                }

                ResultadoExplorar.SesionCaducada -> {
                    _estadoCategoria.value = EstadoCategoriaDirectos.SesionCaducada
                }

                is ResultadoExplorar.Error -> {
                    _estadoCategoria.value = EstadoCategoriaDirectos.Error(resultado.mensaje)
                }
            }
        }
    }

    companion object {
        /** Al volver a Explorar con una lista más vieja que esto, se actualiza en silencio. */
        const val ANTIGUEDAD_MAXIMA_MS: Long = 15L * 60L * 1_000L

        fun factory(
            gestorSesion: GestorSesion,
            repositorio: RepositorioExplorar,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(ExplorarViewModel::class.java)) {
                    return ExplorarViewModel(
                        gestorSesion = gestorSesion,
                        repositorio = repositorio,
                    ) as T
                }
                throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
            }
        }
    }
}
