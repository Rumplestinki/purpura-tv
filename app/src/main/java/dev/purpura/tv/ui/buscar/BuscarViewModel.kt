package dev.purpura.tv.ui.buscar

import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.busqueda.RepositorioBusqueda
import dev.purpura.tv.datos.busqueda.ResultadoBusqueda
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

internal interface AlmacenRecientes {
    fun cargar(): List<String>
    fun guardar(recientes: List<String>)
}

internal class AlmacenRecientesPrefs(
    context: Context,
) : AlmacenRecientes {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_RECIENTES,
        Context.MODE_PRIVATE,
    )

    override fun cargar(): List<String> {
        val raw = prefs.getString(CLAVE_RECIENTES, null) ?: return emptyList()
        return runCatching {
            Json.decodeFromString<List<String>>(raw)
        }.getOrDefault(emptyList())
            .map { it.trim() }
            .filter { it.length >= BuscarViewModel.LONGITUD_MIN_CONSULTA }
            .take(BuscarViewModel.MAX_RECIENTES)
    }

    override fun guardar(recientes: List<String>) {
        val serializado = Json.encodeToString(recientes.take(BuscarViewModel.MAX_RECIENTES))
        prefs.edit { putString(CLAVE_RECIENTES, serializado) }
    }

    companion object {
        private const val PREFS_RECIENTES = "busquedas_recientes"
        private const val CLAVE_RECIENTES = "busquedas_recientes"
    }
}

class BuscarViewModel internal constructor(
    private val estadoSesion: StateFlow<EstadoSesion>,
    private val buscarEnRepositorio: suspend (consulta: String) -> ResultadoBusqueda,
    private val almacenRecientes: AlmacenRecientes,
    private val reintentarConexion: () -> Unit = {},
) : ViewModel() {

    constructor(
        gestorSesion: GestorSesion,
        repositorio: RepositorioBusqueda,
        context: Context,
    ) : this(
        estadoSesion = gestorSesion.estado,
        buscarEnRepositorio = repositorio::buscar,
        almacenRecientes = AlmacenRecientesPrefs(context),
        reintentarConexion = gestorSesion::reintentarConexion,
    )

    private val _consulta = MutableStateFlow("")
    val consulta: StateFlow<String> = _consulta.asStateFlow()

    private val _recientes = MutableStateFlow(almacenRecientes.cargar().take(MAX_RECIENTES))
    val recientes: StateFlow<List<String>> = _recientes.asStateFlow()

    private val _estado = MutableStateFlow<EstadoBusqueda>(
        when (estadoSesion.value) {
            is EstadoSesion.Conectado,
            EstadoSesion.Restaurando,
            EstadoSesion.SinConexion,
            -> EstadoBusqueda.Inicial
            is EstadoSesion.SinSesion,
            is EstadoSesion.EsperandoAprobacion,
            EstadoSesion.PidiendoCodigo,
            is EstadoSesion.Error,
            -> EstadoBusqueda.SinSesion
        },
    )
    val estado: StateFlow<EstadoBusqueda> = _estado.asStateFlow()

    private var trabajoBusqueda: Job? = null

    init {
        viewModelScope.launch {
            estadoSesion.collect { sesion ->
                manejarCambioSesion(sesion)
            }
        }
    }

    fun actualizarConsulta(nuevaConsulta: String) {
        val acotada = nuevaConsulta.take(LONGITUD_MAX_CONSULTA)
        _consulta.value = acotada
        trabajoBusqueda?.cancel()

        if (estadoSesion.value !is EstadoSesion.Conectado) {
            when (estadoSesion.value) {
                EstadoSesion.Restaurando -> Unit
                EstadoSesion.SinConexion -> _estado.value = if (limpiaCorta()) {
                    EstadoBusqueda.Inicial
                } else {
                    EstadoBusqueda.Error(GestorSesion.MENSAJE_SIN_CONEXION)
                }
                else -> _estado.value = EstadoBusqueda.SinSesion
            }
            return
        }

        val limpia = acotada.trim()
        if (limpia.length < LONGITUD_MIN_CONSULTA) {
            _estado.value = EstadoBusqueda.Inicial
            return
        }

        trabajoBusqueda = viewModelScope.launch {
            delay(DEBOUNCE_MS)
            ejecutarBusqueda(limpia)
        }
    }

    fun buscarAhora() {
        trabajoBusqueda?.cancel()
        if (estadoSesion.value !is EstadoSesion.Conectado) {
            when (estadoSesion.value) {
                EstadoSesion.Restaurando -> Unit
                EstadoSesion.SinConexion -> _estado.value = if (limpiaCorta()) {
                    EstadoBusqueda.Inicial
                } else {
                    EstadoBusqueda.Error(GestorSesion.MENSAJE_SIN_CONEXION)
                }
                else -> _estado.value = EstadoBusqueda.SinSesion
            }
            return
        }

        val limpia = _consulta.value.trim()
        if (limpia.length < LONGITUD_MIN_CONSULTA) {
            _estado.value = EstadoBusqueda.Inicial
            return
        }

        trabajoBusqueda = viewModelScope.launch {
            ejecutarBusqueda(limpia)
        }
    }

    fun seleccionarReciente(termino: String) {
        val limpia = termino.trim().take(LONGITUD_MAX_CONSULTA)
        _consulta.value = limpia
        buscarAhora()
    }

    fun limpiarConsulta() {
        actualizarConsulta("")
    }

    fun reintentar() {
        if (estadoSesion.value is EstadoSesion.SinConexion) {
            reintentarConexion()
        } else {
            buscarAhora()
        }
    }

    // Sin red: con una consulta válida se avisa; los resultados que ya había se respetan.
    private fun limpiaCorta() = _consulta.value.trim().length < LONGITUD_MIN_CONSULTA

    private fun estadoSinConexion(): EstadoBusqueda {
        val actual = _estado.value
        return when {
            actual is EstadoBusqueda.Resultados || actual is EstadoBusqueda.SinResultados -> actual
            _consulta.value.trim().length >= LONGITUD_MIN_CONSULTA ->
                EstadoBusqueda.Error(GestorSesion.MENSAJE_SIN_CONEXION)
            else -> EstadoBusqueda.Inicial
        }
    }

    private fun manejarCambioSesion(sesion: EstadoSesion) {
        when (sesion) {
            EstadoSesion.Restaurando -> {
                if (_estado.value is EstadoBusqueda.SinSesion) {
                    _estado.value = EstadoBusqueda.Inicial
                }
            }

            is EstadoSesion.Conectado -> {
                val estadoActual = _estado.value
                val tieneConsultaValida = _consulta.value.trim().length >= LONGITUD_MIN_CONSULTA
                val yaResuelta = estadoActual is EstadoBusqueda.Resultados ||
                    estadoActual is EstadoBusqueda.SinResultados ||
                    estadoActual is EstadoBusqueda.Cargando
                if (tieneConsultaValida) {
                    if (!yaResuelta) buscarAhora()
                } else if (estadoActual is EstadoBusqueda.SinSesion || estadoActual is EstadoBusqueda.SesionCaducada) {
                    _estado.value = EstadoBusqueda.Inicial
                }
            }

            EstadoSesion.SinConexion -> {
                trabajoBusqueda?.cancel()
                _estado.value = estadoSinConexion()
            }

            is EstadoSesion.SinSesion,
            is EstadoSesion.EsperandoAprobacion,
            EstadoSesion.PidiendoCodigo,
            is EstadoSesion.Error,
            -> {
                trabajoBusqueda?.cancel()
                _estado.value = EstadoBusqueda.SinSesion
            }
        }
    }

    private suspend fun ejecutarBusqueda(consultaLimpia: String) {
        _estado.value = EstadoBusqueda.Cargando
        val resultado = buscarEnRepositorio(consultaLimpia)
        if (estadoSesion.value !is EstadoSesion.Conectado) return
        if (_consulta.value.trim() != consultaLimpia) return

        when (resultado) {
            is ResultadoBusqueda.Ok -> {
                registrarReciente(consultaLimpia)
                _estado.value = if (resultado.canales.isEmpty() && resultado.categorias.isEmpty()) {
                    EstadoBusqueda.SinResultados
                } else {
                    EstadoBusqueda.Resultados(
                        canales = resultado.canales,
                        categorias = resultado.categorias,
                    )
                }
            }

            ResultadoBusqueda.SinSesion -> _estado.value = EstadoBusqueda.SinSesion
            ResultadoBusqueda.SesionCaducada -> _estado.value = EstadoBusqueda.SesionCaducada
            is ResultadoBusqueda.Error -> _estado.value = EstadoBusqueda.Error(resultado.mensaje)
        }
    }

    private fun registrarReciente(termino: String) {
        val limpia = termino.trim()
        if (limpia.length < LONGITUD_MIN_CONSULTA) return
        val actualizadas = (
            listOf(limpia) + _recientes.value.filterNot { it.equals(limpia, ignoreCase = true) }
            ).take(MAX_RECIENTES)
        _recientes.value = actualizadas
        almacenRecientes.guardar(actualizadas)
    }

    companion object {
        internal const val DEBOUNCE_MS = 400L
        internal const val LONGITUD_MIN_CONSULTA = 2
        internal const val LONGITUD_MAX_CONSULTA = 100
        internal const val MAX_RECIENTES = 5

        fun factory(
            gestorSesion: GestorSesion,
            repositorio: RepositorioBusqueda,
            context: Context,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(BuscarViewModel::class.java)) {
                    return BuscarViewModel(
                        gestorSesion = gestorSesion,
                        repositorio = repositorio,
                        context = context,
                    ) as T
                }
                throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
            }
        }
    }
}
