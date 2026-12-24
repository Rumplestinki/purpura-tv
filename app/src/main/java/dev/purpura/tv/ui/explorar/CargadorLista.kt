package dev.purpura.tv.ui.explorar

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.catalogo.CursorCatalogo
import dev.purpura.tv.datos.catalogo.FiltrosDisponibles
import dev.purpura.tv.datos.catalogo.PaginaCatalogo
import dev.purpura.tv.datos.explorar.ResultadoExplorar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Una lista paginada con filtro [F]: primera página, cargar más y actualización en silencio.
 * Un filtro nuevo cancela lo que hubiera a medias, así que nunca se pinta la respuesta anterior.
 *
 * [cumpleFiltro] dice si lo recibido respeta el filtro: con la web caída puede llegar sin aplicar.
 */
internal class CargadorLista<F : Any, T : Any>(
    private val alcance: CoroutineScope,
    private val estadoSesion: StateFlow<EstadoSesion>,
    filtroInicial: F,
    private val ahoraMs: () -> Long,
    private val clave: (T) -> String,
    private val cumpleFiltro: (F, FiltrosDisponibles) -> Boolean,
    private val alCargarPrimera: (FiltrosDisponibles, List<T>) -> Unit = { _, _ -> },
    private val pedir: suspend (F, CursorCatalogo?) -> ResultadoExplorar<PaginaCatalogo<T>>,
) {
    private val _estado = MutableStateFlow<EstadoLista<T>>(EstadoLista.Cargando)
    val estado: StateFlow<EstadoLista<T>> = _estado.asStateFlow()

    private val _filtrosDisponibles = MutableStateFlow(FiltrosDisponibles.TODOS)

    /** Los de la última lista recibida; se conservan mientras carga la siguiente. */
    val filtrosDisponibles: StateFlow<FiltrosDisponibles> = _filtrosDisponibles.asStateFlow()

    var claveEnfocada: String? = null

    private var filtro: F = filtroInicial
    private var usuario: String? = null
    private var cursor: CursorCatalogo? = null
    private var cargaMs = 0L
    private var trabajoPrimera: Job? = null

    // Lleva «cargar más» y la actualización en silencio: nunca van a la vez.
    private var trabajoPaginas: Job? = null

    /** Deja a la vista la lista de [nuevoFiltro]: si ya está, solo la actualiza cuando es vieja. */
    fun mostrar(nuevoFiltro: F) {
        val sesion = estadoSesion.value as? EstadoSesion.Conectado ?: return
        val esLaMisma = filtro == nuevoFiltro && usuario == sesion.userId
        when {
            esLaMisma && _estado.value is EstadoLista.Listo -> actualizar(soloSiEsVieja = true)
            esLaMisma && trabajoPrimera?.isActive == true -> Unit
            else -> recargar(nuevoFiltro)
        }
    }

    /** Pide la primera página de [nuevoFiltro] desde cero, pasando por «cargando». */
    fun recargar(nuevoFiltro: F) {
        cancelar()
        filtro = nuevoFiltro
        cursor = null
        _estado.value = EstadoLista.Cargando
        val sesion = estadoSesion.value
        if (sesion !is EstadoSesion.Conectado) {
            alPerderSesion(sesion)
            return
        }
        usuario = sesion.userId
        trabajoPrimera = alcance.launch {
            val resultado = pedir(nuevoFiltro, null)
            ensureActive()
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            when (resultado) {
                is ResultadoExplorar.Ok -> {
                    val pagina = resultado.datos
                    cargaMs = ahoraMs()
                    cursor = pagina.cursorSiguiente
                    publicarPrimera(pagina.filtrosDisponibles, pagina.elementos.distinctBy(clave))
                }

                ResultadoExplorar.SinSesion -> _estado.value = EstadoLista.SinSesion
                ResultadoExplorar.SesionCaducada -> _estado.value = EstadoLista.SesionCaducada
                is ResultadoExplorar.Error -> _estado.value = EstadoLista.Error(resultado.mensaje)
            }
        }
    }

    fun reintentar() = recargar(filtro)

    fun cargarMas() {
        val actual = _estado.value as? EstadoLista.Listo<T> ?: return
        val cursorActual = cursor ?: return
        if (actual.cargandoMas || trabajoPrimera?.isActive == true) return
        if (estadoSesion.value !is EstadoSesion.Conectado) return

        // Lo que pide la persona va antes que una actualización en silencio.
        trabajoPaginas?.cancel()
        _estado.value = actual.copy(cargandoMas = true)
        trabajoPaginas = alcance.launch {
            val resultado = pedir(filtro, cursorActual)
            ensureActive()
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            when (resultado) {
                is ResultadoExplorar.Ok -> {
                    val pagina = resultado.datos
                    val vistas = actual.elementos.mapTo(HashSet(), clave)
                    val nuevos = pagina.elementos.filter { vistas.add(clave(it)) }
                    cursor = pagina.cursorSiguiente
                        ?.takeIf { it.cursorHelix != cursorActual.cursorHelix }
                    _estado.value = EstadoLista.Listo(
                        elementos = actual.elementos + nuevos,
                        hayMasPaginas = cursor != null,
                    )
                }

                ResultadoExplorar.SinSesion -> {
                    cursor = null
                    _estado.value = EstadoLista.SinSesion
                }

                ResultadoExplorar.SesionCaducada -> {
                    cursor = null
                    _estado.value = EstadoLista.SesionCaducada
                }

                is ResultadoExplorar.Error -> _estado.value = actual.copy(cargandoMas = false)
            }
        }
    }

    /** Vuelve a pedir la lista sin quitar la que hay, con la tarjeta enfocada en su puesto. */
    fun actualizar(soloSiEsVieja: Boolean) {
        val actual = _estado.value as? EstadoLista.Listo<T> ?: return
        if (estadoSesion.value !is EstadoSesion.Conectado) return
        if (soloSiEsVieja && ahoraMs() - cargaMs < ANTIGUEDAD_MAXIMA_MS) return
        if (trabajoPrimera?.isActive == true || trabajoPaginas?.isActive == true) return
        trabajoPaginas = alcance.launch {
            var disponibles = FiltrosDisponibles.TODOS
            val recarga = recargarPaginas<T, CursorCatalogo>(actual.elementos.size, clave) { cursorPagina ->
                val pagina = (pedir(filtro, cursorPagina) as? ResultadoExplorar.Ok)?.datos
                if (cursorPagina == null && pagina != null) disponibles = pagina.filtrosDisponibles
                pagina
                    ?.takeIf { cumpleFiltro(filtro, disponibles) }
                    ?.let { PaginaRecargada(it.elementos, it.cursorSiguiente) }
            } ?: return@launch
            ensureActive()
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            cargaMs = ahoraMs()
            cursor = recarga.cursorSiguiente
            publicarPrimera(
                disponibles,
                conservarEnfocado(actual.elementos, recarga.elementos, claveEnfocada, clave),
            )
        }
    }

    /** La sesión ya no está conectada (o todavía no). Sin red se conserva lo que haya en pantalla. */
    fun alPerderSesion(sesion: EstadoSesion) {
        val actual = _estado.value
        when (sesion) {
            is EstadoSesion.Conectado -> Unit

            EstadoSesion.Restaurando -> {
                if (actual !is EstadoLista.Listo) _estado.value = EstadoLista.Cargando
            }

            EstadoSesion.SinConexion -> {
                trabajoPaginas?.cancel()
                if (actual is EstadoLista.Listo) {
                    if (actual.cargandoMas) _estado.value = actual.copy(cargandoMas = false)
                } else {
                    trabajoPrimera?.cancel()
                    cursor = null
                    _estado.value = EstadoLista.Error(GestorSesion.MENSAJE_SIN_CONEXION)
                }
            }

            else -> {
                cancelar()
                usuario = null
                cursor = null
                _estado.value = EstadoLista.SinSesion
            }
        }
    }

    fun cancelar() {
        trabajoPrimera?.cancel()
        trabajoPaginas?.cancel()
    }

    private fun publicarPrimera(disponibles: FiltrosDisponibles, elementos: List<T>) {
        _filtrosDisponibles.value = disponibles
        _estado.value = EstadoLista.Listo(elementos = elementos, hayMasPaginas = cursor != null)
        alCargarPrimera(disponibles, elementos)
    }

    companion object {
        /** Al volver a Explorar con una lista más vieja que esto, se actualiza en silencio. */
        const val ANTIGUEDAD_MAXIMA_MS: Long = 15L * 60L * 1_000L
    }
}
