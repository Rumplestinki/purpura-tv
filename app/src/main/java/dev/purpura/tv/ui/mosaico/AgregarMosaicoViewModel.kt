package dev.purpura.tv.ui.mosaico

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.busqueda.RepositorioBusqueda
import dev.purpura.tv.datos.busqueda.ResultadoBusqueda
import dev.purpura.tv.datos.helix.CanalBusqueda
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.player.mosaico.CanalMosaico
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Immutable
internal data class CanalCandidatoMosaico(
    val login: String,
    val nombreVisible: String,
    val categoria: String,
    val espectadores: Int?,
    val imagenUrl: String?,
    val esAvatar: Boolean,
) {
    fun aCanalMosaico(): CanalMosaico = CanalMosaico(
        login = login,
        nombreVisible = nombreVisible.ifBlank { login },
    )
}

@Immutable
internal sealed interface EstadoAgregarMosaico {
    data object Cargando : EstadoAgregarMosaico
    data class Lista(
        val canales: List<CanalCandidatoMosaico>,
        val esBusqueda: Boolean,
    ) : EstadoAgregarMosaico

    data object NadieEnVivo : EstadoAgregarMosaico
    data object SinResultados : EstadoAgregarMosaico
    data object YaEnMosaico : EstadoAgregarMosaico
    data object SinSesion : EstadoAgregarMosaico
    data object SesionCaducada : EstadoAgregarMosaico
    data class Error(val mensaje: String) : EstadoAgregarMosaico
}

internal class AgregarMosaicoViewModel(
    private val estadoSesion: StateFlow<EstadoSesion>,
    private val cargarSeguidos: suspend () -> EstadoSiguiendo,
    private val buscar: suspend (String) -> ResultadoBusqueda,
    private val reintentarConexion: () -> Unit = {},
    private val debounceMs: Long = DEBOUNCE_MS,
    loginsIniciales: Set<String> = emptySet(),
) : ViewModel() {

    private val _consulta = MutableStateFlow("")
    val consulta: StateFlow<String> = _consulta.asStateFlow()

    private val _estado = MutableStateFlow<EstadoAgregarMosaico>(EstadoAgregarMosaico.Cargando)
    val estado: StateFlow<EstadoAgregarMosaico> = _estado.asStateFlow()

    private var loginsExcluidos: Set<String> = normalizarLogins(loginsIniciales)
    private var seguidosCrudos: List<CanalCandidatoMosaico>? = null
    private var busquedaCruda: List<CanalCandidatoMosaico>? = null
    private var trabajoSeguidos: Job? = null
    private var trabajoBusqueda: Job? = null
    private var secuenciaOperacion: Long = 0L
    private var userIdCargado: String? = null
    private var agregadoEnEstaApertura: Boolean = false
    private var cerradoPreviamente: Boolean = false

    init {
        viewModelScope.launch {
            estadoSesion.collect { sesion ->
                manejarCambioSesion(sesion)
            }
        }
    }

    fun alAbrir(loginsEnMosaico: Set<String>) {
        loginsExcluidos = normalizarLogins(loginsEnMosaico)
        val recienIniciadoEnCarga = !cerradoPreviamente &&
            trabajoSeguidos?.isActive == true &&
            _estado.value is EstadoAgregarMosaico.Cargando &&
            _consulta.value.isEmpty() &&
            !agregadoEnEstaApertura
        if (recienIniciadoEnCarga) {
            return
        }

        cerradoPreviamente = false
        agregadoEnEstaApertura = false
        _consulta.value = ""
        busquedaCruda = null
        seguidosCrudos = null
        userIdCargado = null
        cancelarTrabajosYAvanzarSecuencia()

        when (val sesion = estadoSesion.value) {
            is EstadoSesion.Conectado -> solicitarSeguidos(sesion.userId)
            EstadoSesion.Restaurando -> _estado.value = EstadoAgregarMosaico.Cargando
            EstadoSesion.SinConexion -> _estado.value =
                EstadoAgregarMosaico.Error(GestorSesion.MENSAJE_SIN_CONEXION)
            is EstadoSesion.SinSesion,
            is EstadoSesion.EsperandoAprobacion,
            EstadoSesion.PidiendoCodigo,
            is EstadoSesion.Error,
            -> _estado.value = EstadoAgregarMosaico.SinSesion
        }
    }

    fun alCerrar() {
        cerradoPreviamente = true
        agregadoEnEstaApertura = false
        _consulta.value = ""
        busquedaCruda = null
        seguidosCrudos = null
        userIdCargado = null
        cancelarTrabajosYAvanzarSecuencia()
        _estado.value = EstadoAgregarMosaico.Cargando
    }

    fun actualizarLoginsEnMosaico(loginsEnMosaico: Set<String>) {
        val normalizados = normalizarLogins(loginsEnMosaico)
        if (normalizados == loginsExcluidos) return
        loginsExcluidos = normalizados
        reflejarListaEnMemoria()
    }

    fun actualizarConsulta(nuevaConsulta: String) {
        val acotada = nuevaConsulta.take(LONGITUD_MAX_CONSULTA)
        _consulta.value = acotada
        cancelarTrabajosYAvanzarSecuencia()

        val limpia = acotada.trim()
        if (limpia.length < LONGITUD_MIN_CONSULTA) {
            busquedaCruda = null
            mostrarSeguidosOCargar()
            return
        }

        when (estadoSesion.value) {
            is EstadoSesion.Conectado -> {
                val token = secuenciaOperacion
                trabajoBusqueda = viewModelScope.launch {
                    delay(debounceMs)
                    ejecutarBusqueda(consultaLimpia = limpia, token = token)
                }
            }
            EstadoSesion.Restaurando -> _estado.value = EstadoAgregarMosaico.Cargando
            EstadoSesion.SinConexion -> _estado.value =
                EstadoAgregarMosaico.Error(GestorSesion.MENSAJE_SIN_CONEXION)
            is EstadoSesion.SinSesion,
            is EstadoSesion.EsperandoAprobacion,
            EstadoSesion.PidiendoCodigo,
            is EstadoSesion.Error,
            -> _estado.value = EstadoAgregarMosaico.SinSesion
        }
    }

    fun buscarAhora() {
        cancelarTrabajosYAvanzarSecuencia()
        val limpia = _consulta.value.trim()
        if (limpia.length < LONGITUD_MIN_CONSULTA) {
            busquedaCruda = null
            mostrarSeguidosOCargar()
            return
        }

        when (estadoSesion.value) {
            is EstadoSesion.Conectado -> {
                val token = secuenciaOperacion
                trabajoBusqueda = viewModelScope.launch {
                    ejecutarBusqueda(consultaLimpia = limpia, token = token)
                }
            }
            EstadoSesion.Restaurando -> _estado.value = EstadoAgregarMosaico.Cargando
            EstadoSesion.SinConexion -> _estado.value =
                EstadoAgregarMosaico.Error(GestorSesion.MENSAJE_SIN_CONEXION)
            is EstadoSesion.SinSesion,
            is EstadoSesion.EsperandoAprobacion,
            EstadoSesion.PidiendoCodigo,
            is EstadoSesion.Error,
            -> _estado.value = EstadoAgregarMosaico.SinSesion
        }
    }

    fun limpiarConsulta() {
        actualizarConsulta("")
    }

    fun reintentar() {
        when (val sesion = estadoSesion.value) {
            EstadoSesion.SinConexion -> reintentarConexion()
            is EstadoSesion.Conectado -> {
                if (_consulta.value.trim().length >= LONGITUD_MIN_CONSULTA) {
                    buscarAhora()
                } else {
                    solicitarSeguidos(sesion.userId)
                }
            }
            EstadoSesion.Restaurando -> _estado.value = EstadoAgregarMosaico.Cargando
            is EstadoSesion.SinSesion,
            is EstadoSesion.EsperandoAprobacion,
            EstadoSesion.PidiendoCodigo,
            is EstadoSesion.Error,
            -> _estado.value = EstadoAgregarMosaico.SinSesion
        }
    }

    fun seleccionarCanal(
        canal: CanalCandidatoMosaico,
        onAgregar: (CanalMosaico) -> Unit,
    ): Boolean {
        if (agregadoEnEstaApertura) return false
        val loginNormalizado = canal.login.trim().lowercase()
        if (loginNormalizado.isEmpty() || loginNormalizado in loginsExcluidos) return false
        agregadoEnEstaApertura = true
        onAgregar(canal.aCanalMosaico())
        return true
    }

    private fun manejarCambioSesion(sesion: EstadoSesion) {
        if (cerradoPreviamente) return
        when (sesion) {
            EstadoSesion.Restaurando -> {
                if (_estado.value !is EstadoAgregarMosaico.Lista) {
                    _estado.value = EstadoAgregarMosaico.Cargando
                }
            }

            is EstadoSesion.Conectado -> {
                val tieneConsulta = _consulta.value.trim().length >= LONGITUD_MIN_CONSULTA
                if (tieneConsulta) {
                    val yaResuelta = _estado.value is EstadoAgregarMosaico.Lista ||
                        _estado.value is EstadoAgregarMosaico.SinResultados ||
                        _estado.value is EstadoAgregarMosaico.YaEnMosaico ||
                        trabajoBusqueda?.isActive == true
                    if (!yaResuelta) {
                        buscarAhora()
                    }
                } else {
                    val cambioCuenta = userIdCargado != sesion.userId
                    val necesitaCargar = cambioCuenta || seguidosCrudos == null
                    if (necesitaCargar && trabajoSeguidos?.isActive != true) {
                        solicitarSeguidos(sesion.userId)
                    }
                }
            }

            EstadoSesion.SinConexion -> {
                cancelarTrabajosYAvanzarSecuencia()
                if (_estado.value !is EstadoAgregarMosaico.Lista) {
                    _estado.value = EstadoAgregarMosaico.Error(GestorSesion.MENSAJE_SIN_CONEXION)
                }
            }

            is EstadoSesion.SinSesion,
            is EstadoSesion.EsperandoAprobacion,
            EstadoSesion.PidiendoCodigo,
            is EstadoSesion.Error,
            -> {
                cancelarTrabajosYAvanzarSecuencia()
                seguidosCrudos = null
                busquedaCruda = null
                userIdCargado = null
                _estado.value = EstadoAgregarMosaico.SinSesion
            }
        }
    }

    private fun mostrarSeguidosOCargar() {
        when (val sesion = estadoSesion.value) {
            is EstadoSesion.Conectado -> {
                val enMemoria = seguidosCrudos
                if (enMemoria != null && userIdCargado == sesion.userId) {
                    publicarSeguidos(enMemoria)
                } else {
                    solicitarSeguidos(sesion.userId)
                }
            }
            EstadoSesion.Restaurando -> _estado.value = EstadoAgregarMosaico.Cargando
            EstadoSesion.SinConexion -> _estado.value =
                EstadoAgregarMosaico.Error(GestorSesion.MENSAJE_SIN_CONEXION)
            is EstadoSesion.SinSesion,
            is EstadoSesion.EsperandoAprobacion,
            EstadoSesion.PidiendoCodigo,
            is EstadoSesion.Error,
            -> _estado.value = EstadoAgregarMosaico.SinSesion
        }
    }

    private fun solicitarSeguidos(userId: String) {
        cancelarTrabajosYAvanzarSecuencia()
        val token = secuenciaOperacion
        _estado.value = EstadoAgregarMosaico.Cargando
        trabajoSeguidos = viewModelScope.launch {
            val resultado = cargarSeguidos()
            if (token != secuenciaOperacion) return@launch
            if (estadoSesion.value !is EstadoSesion.Conectado) return@launch
            if (_consulta.value.trim().length >= LONGITUD_MIN_CONSULTA) return@launch

            when (resultado) {
                is EstadoSiguiendo.Listo -> {
                    val ordenados = resultado.enVivo
                        .sortedByDescending { it.espectadores }
                        .distinctBy { it.login.trim().lowercase() }
                        .map { it.aCandidato() }
                    seguidosCrudos = ordenados
                    userIdCargado = userId
                    publicarSeguidos(ordenados)
                }

                EstadoSiguiendo.SinSesion -> _estado.value = EstadoAgregarMosaico.SinSesion
                EstadoSiguiendo.SesionCaducada -> _estado.value = EstadoAgregarMosaico.SesionCaducada
                is EstadoSiguiendo.Error -> _estado.value = EstadoAgregarMosaico.Error(resultado.mensaje)
                EstadoSiguiendo.Cargando -> _estado.value = EstadoAgregarMosaico.Cargando
            }
        }
    }

    private suspend fun ejecutarBusqueda(
        consultaLimpia: String,
        token: Long,
    ) {
        if (token != secuenciaOperacion) return
        _estado.value = EstadoAgregarMosaico.Cargando
        val resultado = buscar(consultaLimpia)
        if (token != secuenciaOperacion) return
        if (estadoSesion.value !is EstadoSesion.Conectado) return
        if (_consulta.value.trim() != consultaLimpia) return

        when (resultado) {
            is ResultadoBusqueda.Ok -> {
                val soloEnVivo = resultado.canales
                    .asSequence()
                    .filter { it.enVivo }
                    .distinctBy { it.login.trim().lowercase() }
                    .map { it.aCandidato() }
                    .toList()
                busquedaCruda = soloEnVivo
                publicarBusqueda(soloEnVivo)
            }

            ResultadoBusqueda.SinSesion -> _estado.value = EstadoAgregarMosaico.SinSesion
            ResultadoBusqueda.SesionCaducada -> _estado.value = EstadoAgregarMosaico.SesionCaducada
            is ResultadoBusqueda.Error -> _estado.value = EstadoAgregarMosaico.Error(resultado.mensaje)
        }
    }

    private fun reflejarListaEnMemoria() {
        val esBusqueda = _consulta.value.trim().length >= LONGITUD_MIN_CONSULTA
        if (esBusqueda) {
            busquedaCruda?.let(::publicarBusqueda)
        } else {
            seguidosCrudos?.let(::publicarSeguidos)
        }
    }

    private fun publicarSeguidos(crudos: List<CanalCandidatoMosaico>) {
        val filtrados = crudos.filterNot { it.login.trim().lowercase() in loginsExcluidos }
        _estado.value = if (filtrados.isEmpty()) {
            EstadoAgregarMosaico.NadieEnVivo
        } else {
            EstadoAgregarMosaico.Lista(canales = filtrados, esBusqueda = false)
        }
    }

    private fun publicarBusqueda(crudos: List<CanalCandidatoMosaico>) {
        val filtrados = crudos.filterNot { it.login.trim().lowercase() in loginsExcluidos }
        _estado.value = when {
            filtrados.isNotEmpty() -> EstadoAgregarMosaico.Lista(canales = filtrados, esBusqueda = true)
            crudos.isNotEmpty() -> EstadoAgregarMosaico.YaEnMosaico
            else -> EstadoAgregarMosaico.SinResultados
        }
    }

    private fun cancelarTrabajosYAvanzarSecuencia() {
        secuenciaOperacion++
        trabajoBusqueda?.cancel()
        trabajoBusqueda = null
        trabajoSeguidos?.cancel()
        trabajoSeguidos = null
    }

    private fun Directo.aCandidato(): CanalCandidatoMosaico = CanalCandidatoMosaico(
        login = login,
        nombreVisible = nombreVisible.ifBlank { login },
        categoria = categoria,
        espectadores = espectadores,
        imagenUrl = miniaturaUrl,
        esAvatar = false,
    )

    private fun CanalBusqueda.aCandidato(): CanalCandidatoMosaico = CanalCandidatoMosaico(
        login = login,
        nombreVisible = nombreVisible.ifBlank { login },
        categoria = categoria,
        espectadores = null,
        imagenUrl = avatarUrl,
        esAvatar = true,
    )

    private fun normalizarLogins(logins: Set<String>): Set<String> =
        logins.mapTo(HashSet(logins.size)) { it.trim().lowercase() }

    companion object {
        internal const val DEBOUNCE_MS = 400L
        internal const val LONGITUD_MIN_CONSULTA = 2
        internal const val LONGITUD_MAX_CONSULTA = 100

        fun factory(app: PurpuraApp): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(AgregarMosaicoViewModel::class.java)) {
                        val repositorioBusqueda = RepositorioBusqueda(
                            gestorSesion = app.gestorSesion,
                            clienteHelix = app.clienteHelix,
                            mensajeError = app.getString(R.string.buscar_error_generico),
                            mensajeLimiteExcedido = app.getString(R.string.buscar_error_limite),
                        )
                        return AgregarMosaicoViewModel(
                            estadoSesion = app.gestorSesion.estado,
                            cargarSeguidos = app.repositorioDirectos::cargar,
                            buscar = repositorioBusqueda::buscarCanalesEnVivo,
                            reintentarConexion = app.gestorSesion::reintentarConexion,
                        ) as T
                    }
                    throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
                }
            }
    }
}
