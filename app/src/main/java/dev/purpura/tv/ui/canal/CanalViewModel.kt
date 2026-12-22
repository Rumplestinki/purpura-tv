package dev.purpura.tv.ui.canal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.canal.RepositorioCanal
import dev.purpura.tv.datos.canal.ResultadoCanal
import dev.purpura.tv.datos.canal.ResultadoListaCanal
import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.helix.DirectoProgramado
import dev.purpura.tv.datos.helix.Vod
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CanalViewModel internal constructor(
    private val idCanal: String,
    private val estadoSesion: StateFlow<EstadoSesion>,
    private val cargarCanalEnRepositorio: suspend (idCanal: String) -> ResultadoCanal,
    private val listarVodsEnRepositorio: suspend (idCanal: String, cursor: String?) -> ResultadoListaCanal<Vod>,
    private val listarClipsEnRepositorio: suspend (idCanal: String, cursor: String?) -> ResultadoListaCanal<Clip>,
    private val listarProximosEnRepositorio: suspend (idCanal: String) -> ResultadoListaCanal<DirectoProgramado>,
) : ViewModel() {

    constructor(
        idCanal: String,
        gestorSesion: GestorSesion,
        repositorio: RepositorioCanal,
    ) : this(
        idCanal = idCanal,
        estadoSesion = gestorSesion.estado,
        cargarCanalEnRepositorio = repositorio::cargarCanal,
        listarVodsEnRepositorio = repositorio::listarVods,
        listarClipsEnRepositorio = repositorio::listarClips,
        listarProximosEnRepositorio = repositorio::listarProximos,
    )

    private val _estado = MutableStateFlow(
        EstadoCanal(
            idCanal = idCanal,
            perfil = when (estadoSesion.value) {
                is EstadoSesion.Conectado,
                EstadoSesion.Restaurando,
                -> EstadoPerfilCanal.Cargando
                is EstadoSesion.SinSesion,
                is EstadoSesion.EsperandoAprobacion,
                is EstadoSesion.Error,
                -> EstadoPerfilCanal.SinSesion
            },
        ),
    )
    val estado: StateFlow<EstadoCanal> = _estado.asStateFlow()

    private var cargaInicialIniciada = false
    private var trabajoCargaInicial: Job? = null
    private var trabajoPaginacionVods: Job? = null
    private var trabajoPaginacionClips: Job? = null
    private var trabajoProximos: Job? = null
    private val cursoresVodsPedidos = mutableSetOf<String>()
    private val cursoresClipsPedidos = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            estadoSesion.collect { sesion ->
                manejarCambioSesion(sesion)
            }
        }
    }

    fun seleccionarPestana(pestana: PestanaCanal) {
        if (_estado.value.pestanaActiva != pestana) {
            _estado.update { it.copy(pestanaActiva = pestana) }
        }
    }

    fun reintentar() {
        if (estadoSesion.value !is EstadoSesion.Conectado) {
            if (estadoSesion.value !is EstadoSesion.Restaurando) {
                _estado.update { it.copy(perfil = EstadoPerfilCanal.SinSesion) }
            }
            return
        }
        iniciarCargaCompleta()
    }

    fun reintentarVods() {
        if (estadoSesion.value !is EstadoSesion.Conectado) return
        trabajoPaginacionVods?.cancel()
        cursoresVodsPedidos.clear()
        _estado.update { it.copy(vods = EstadoListaCanal.Cargando) }
        trabajoPaginacionVods = viewModelScope.launch {
            val resultado = listarVodsEnRepositorio(idCanal, null)
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            when (resultado) {
                is ResultadoListaCanal.Ok -> _estado.update {
                    it.copy(vods = mapearListaInicial(resultado))
                }
                ResultadoListaCanal.SinSesion -> _estado.update {
                    it.copy(perfil = EstadoPerfilCanal.SinSesion)
                }
                ResultadoListaCanal.SesionCaducada -> _estado.update {
                    it.copy(perfil = EstadoPerfilCanal.SesionCaducada)
                }
                is ResultadoListaCanal.Error -> _estado.update {
                    it.copy(vods = EstadoListaCanal.Error(resultado.mensaje))
                }
            }
        }
    }

    fun reintentarClips() {
        if (estadoSesion.value !is EstadoSesion.Conectado) return
        trabajoPaginacionClips?.cancel()
        cursoresClipsPedidos.clear()
        _estado.update { it.copy(clips = EstadoListaCanal.Cargando) }
        trabajoPaginacionClips = viewModelScope.launch {
            val resultado = listarClipsEnRepositorio(idCanal, null)
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            when (resultado) {
                is ResultadoListaCanal.Ok -> _estado.update {
                    it.copy(clips = mapearListaInicial(resultado))
                }
                ResultadoListaCanal.SinSesion -> _estado.update {
                    it.copy(perfil = EstadoPerfilCanal.SinSesion)
                }
                ResultadoListaCanal.SesionCaducada -> _estado.update {
                    it.copy(perfil = EstadoPerfilCanal.SesionCaducada)
                }
                is ResultadoListaCanal.Error -> _estado.update {
                    it.copy(clips = EstadoListaCanal.Error(resultado.mensaje))
                }
            }
        }
    }

    fun alEnfocarVod(indice: Int) {
        val listaActual = _estado.value.vods as? EstadoListaCanal.Lista<Vod> ?: return
        if (listaActual.elementos.isEmpty() || listaActual.cargandoMas) return
        val umbral = (listaActual.elementos.size - UMBRAL_PAGINACION).coerceAtLeast(0)
        if (indice < umbral) return
        val cursor = listaActual.cursorSiguiente?.takeIf { it.isNotBlank() } ?: return
        if (cursor in cursoresVodsPedidos || trabajoPaginacionVods?.isActive == true) return
        if (estadoSesion.value !is EstadoSesion.Conectado) return

        cursoresVodsPedidos.add(cursor)
        _estado.update { actual ->
            val lista = actual.vods as? EstadoListaCanal.Lista<Vod> ?: return@update actual
            actual.copy(vods = lista.copy(cargandoMas = true, errorPaginacion = null))
        }

        trabajoPaginacionVods = viewModelScope.launch {
            val resultado = listarVodsEnRepositorio(idCanal, cursor)
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            when (resultado) {
                is ResultadoListaCanal.Ok -> _estado.update { actual ->
                    val lista = actual.vods as? EstadoListaCanal.Lista<Vod> ?: return@update actual
                    val combinados = (lista.elementos + resultado.elementos).distinctBy { it.id }
                    val siguiente = resultado.cursorSiguiente
                        ?.takeIf { it.isNotBlank() && it != cursor && it !in cursoresVodsPedidos }
                    actual.copy(
                        vods = lista.copy(
                            elementos = combinados,
                            cursorSiguiente = siguiente,
                            cargandoMas = false,
                            errorPaginacion = null,
                        ),
                    )
                }
                ResultadoListaCanal.SinSesion -> _estado.update {
                    it.copy(perfil = EstadoPerfilCanal.SinSesion)
                }
                ResultadoListaCanal.SesionCaducada -> _estado.update {
                    it.copy(perfil = EstadoPerfilCanal.SesionCaducada)
                }
                is ResultadoListaCanal.Error -> _estado.update { actual ->
                    cursoresVodsPedidos.remove(cursor)
                    val lista = actual.vods as? EstadoListaCanal.Lista<Vod> ?: return@update actual
                    actual.copy(
                        vods = lista.copy(
                            cargandoMas = false,
                            errorPaginacion = resultado.mensaje,
                        ),
                    )
                }
            }
        }
    }

    fun alEnfocarClip(indice: Int) {
        val listaActual = _estado.value.clips as? EstadoListaCanal.Lista<Clip> ?: return
        if (listaActual.elementos.isEmpty() || listaActual.cargandoMas) return
        val umbral = (listaActual.elementos.size - UMBRAL_PAGINACION).coerceAtLeast(0)
        if (indice < umbral) return
        val cursor = listaActual.cursorSiguiente?.takeIf { it.isNotBlank() } ?: return
        if (cursor in cursoresClipsPedidos || trabajoPaginacionClips?.isActive == true) return
        if (estadoSesion.value !is EstadoSesion.Conectado) return

        cursoresClipsPedidos.add(cursor)
        _estado.update { actual ->
            val lista = actual.clips as? EstadoListaCanal.Lista<Clip> ?: return@update actual
            actual.copy(clips = lista.copy(cargandoMas = true, errorPaginacion = null))
        }

        trabajoPaginacionClips = viewModelScope.launch {
            val resultado = listarClipsEnRepositorio(idCanal, cursor)
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            when (resultado) {
                is ResultadoListaCanal.Ok -> _estado.update { actual ->
                    val lista = actual.clips as? EstadoListaCanal.Lista<Clip> ?: return@update actual
                    val combinados = (lista.elementos + resultado.elementos).distinctBy { it.id }
                    val siguiente = resultado.cursorSiguiente
                        ?.takeIf { it.isNotBlank() && it != cursor && it !in cursoresClipsPedidos }
                    actual.copy(
                        clips = lista.copy(
                            elementos = combinados,
                            cursorSiguiente = siguiente,
                            cargandoMas = false,
                            errorPaginacion = null,
                        ),
                    )
                }
                ResultadoListaCanal.SinSesion -> _estado.update {
                    it.copy(perfil = EstadoPerfilCanal.SinSesion)
                }
                ResultadoListaCanal.SesionCaducada -> _estado.update {
                    it.copy(perfil = EstadoPerfilCanal.SesionCaducada)
                }
                is ResultadoListaCanal.Error -> _estado.update { actual ->
                    cursoresClipsPedidos.remove(cursor)
                    val lista = actual.clips as? EstadoListaCanal.Lista<Clip> ?: return@update actual
                    actual.copy(
                        clips = lista.copy(
                            cargandoMas = false,
                            errorPaginacion = resultado.mensaje,
                        ),
                    )
                }
            }
        }
    }

    private fun manejarCambioSesion(sesion: EstadoSesion) {
        when (sesion) {
            EstadoSesion.Restaurando -> {
                if (_estado.value.perfil is EstadoPerfilCanal.SinSesion) {
                    _estado.update { it.copy(perfil = EstadoPerfilCanal.Cargando) }
                }
            }
            is EstadoSesion.Conectado -> {
                val perfilActual = _estado.value.perfil
                if (
                    !cargaInicialIniciada ||
                    perfilActual is EstadoPerfilCanal.SinSesion ||
                    perfilActual is EstadoPerfilCanal.SesionCaducada
                ) {
                    iniciarCargaCompleta()
                }
            }
            is EstadoSesion.SinSesion,
            is EstadoSesion.EsperandoAprobacion,
            is EstadoSesion.Error,
            -> {
                trabajoCargaInicial?.cancel()
                trabajoPaginacionVods?.cancel()
                trabajoPaginacionClips?.cancel()
                trabajoProximos?.cancel()
                cargaInicialIniciada = false
                cursoresVodsPedidos.clear()
                cursoresClipsPedidos.clear()
                _estado.update {
                    it.copy(
                        perfil = EstadoPerfilCanal.SinSesion,
                        vods = EstadoListaCanal.Cargando,
                        clips = EstadoListaCanal.Cargando,
                        proximos = EstadoListaCanal.Cargando,
                    )
                }
            }
        }
    }

    private fun iniciarCargaCompleta() {
        cargaInicialIniciada = true
        trabajoCargaInicial?.cancel()
        trabajoPaginacionVods?.cancel()
        trabajoPaginacionClips?.cancel()
        cursoresVodsPedidos.clear()
        cursoresClipsPedidos.clear()

        _estado.update {
            it.copy(
                perfil = EstadoPerfilCanal.Cargando,
                vods = EstadoListaCanal.Cargando,
                clips = EstadoListaCanal.Cargando,
                proximos = EstadoListaCanal.Cargando,
            )
        }
        cargarProximos()

        trabajoCargaInicial = viewModelScope.launch {
            val resultado = cargarCanalEnRepositorio(idCanal)
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            when (resultado) {
                is ResultadoCanal.Ok -> _estado.update {
                    it.copy(
                        perfil = EstadoPerfilCanal.Cargado(resultado.perfil),
                        vods = mapearResultadoLista(resultado.vods, RepositorioCanal.MENSAJE_ERROR_VODS),
                        clips = mapearResultadoLista(resultado.clips, RepositorioCanal.MENSAJE_ERROR_CLIPS),
                    )
                }
                ResultadoCanal.SinSesion -> _estado.update {
                    it.copy(perfil = EstadoPerfilCanal.SinSesion)
                }
                ResultadoCanal.SesionCaducada -> _estado.update {
                    it.copy(perfil = EstadoPerfilCanal.SesionCaducada)
                }
                is ResultadoCanal.Error -> _estado.update {
                    it.copy(perfil = EstadoPerfilCanal.Error(resultado.mensaje))
                }
            }
        }
    }

    /** Va aparte de la carga del canal: ni la retrasa ni, si falla, cambia el perfil o las otras listas. */
    private fun cargarProximos() {
        trabajoProximos?.cancel()
        trabajoProximos = viewModelScope.launch {
            val resultado = listarProximosEnRepositorio(idCanal)
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            _estado.update {
                it.copy(proximos = mapearResultadoLista(resultado, RepositorioCanal.MENSAJE_ERROR_PROXIMOS))
            }
        }
    }

    private fun <T> mapearResultadoLista(
        resultado: ResultadoListaCanal<T>,
        mensajeError: String,
    ): EstadoListaCanal<T> =
        when (resultado) {
            is ResultadoListaCanal.Ok -> mapearListaInicial(resultado)
            ResultadoListaCanal.SinSesion -> EstadoListaCanal.Error(mensajeError)
            ResultadoListaCanal.SesionCaducada -> EstadoListaCanal.Error(mensajeError)
            is ResultadoListaCanal.Error -> EstadoListaCanal.Error(resultado.mensaje)
        }

    private fun <T> mapearListaInicial(resultado: ResultadoListaCanal.Ok<T>): EstadoListaCanal<T> =
        if (resultado.elementos.isEmpty()) {
            EstadoListaCanal.Vacio
        } else {
            EstadoListaCanal.Lista(
                elementos = resultado.elementos,
                cursorSiguiente = resultado.cursorSiguiente?.takeIf { it.isNotBlank() },
            )
        }

    companion object {
        internal const val UMBRAL_PAGINACION = 4

        fun factory(
            idCanal: String,
            gestorSesion: GestorSesion,
            repositorio: RepositorioCanal,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(CanalViewModel::class.java)) {
                    return CanalViewModel(
                        idCanal = idCanal,
                        gestorSesion = gestorSesion,
                        repositorio = repositorio,
                    ) as T
                }
                throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
            }
        }
    }
}
