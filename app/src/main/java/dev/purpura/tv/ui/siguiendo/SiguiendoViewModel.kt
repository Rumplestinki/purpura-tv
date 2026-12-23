package dev.purpura.tv.ui.siguiendo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.siguiendo.RepositorioDirectos
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SiguiendoViewModel internal constructor(
    private val estadoSesion: StateFlow<EstadoSesion>,
    private val cargarDirectos: suspend () -> EstadoSiguiendo,
    private val intervaloRefrescoMs: Long = INTERVALO_REFRESCO_MS,
    private val reintentarConexion: () -> Unit = {},
) : ViewModel() {

    constructor(
        gestorSesion: GestorSesion,
        repositorio: RepositorioDirectos,
    ) : this(
        estadoSesion = gestorSesion.estado,
        cargarDirectos = repositorio::cargar,
        reintentarConexion = gestorSesion::reintentarConexion,
    )

    private val _estado = MutableStateFlow<EstadoSiguiendo>(EstadoSiguiendo.Cargando)
    val estado: StateFlow<EstadoSiguiendo> = _estado.asStateFlow()

    private var trabajoCarga: Job? = null
    private var trabajoPeriodico: Job? = null
    private var visible: Boolean = false
    private var userIdCargado: String? = null

    init {
        viewModelScope.launch {
            estadoSesion.collect { sesion ->
                manejarCambioSesion(sesion)
            }
        }
    }

    fun alAbrirPantalla() {
        val sesion = estadoSesion.value
        if (sesion is EstadoSesion.Conectado) {
            val esMismaCuentaYListo =
                userIdCargado == sesion.userId && _estado.value is EstadoSiguiendo.Listo
            if (esMismaCuentaYListo) {
                if (trabajoCarga?.isActive != true) {
                    solicitarCarga(mostrarCargando = false, userId = sesion.userId)
                }
            } else if (trabajoCarga?.isActive != true) {
                solicitarCarga(mostrarCargando = true, userId = sesion.userId)
            }
        }
    }

    fun reintentar() {
        val sesion = estadoSesion.value
        if (sesion is EstadoSesion.Conectado) {
            solicitarCarga(mostrarCargando = true, userId = sesion.userId)
        } else if (sesion is EstadoSesion.SinConexion) {
            reintentarConexion()
        } else {
            _estado.value = EstadoSiguiendo.SinSesion
        }
    }

    fun establecerVisible(esVisible: Boolean) {
        if (visible == esVisible) return
        visible = esVisible
        if (esVisible) {
            iniciarRefrescoPeriodico()
        } else {
            trabajoPeriodico?.cancel()
            trabajoPeriodico = null
        }
    }

    private fun manejarCambioSesion(sesion: EstadoSesion) {
        when (sesion) {
            EstadoSesion.Restaurando -> {
                if (_estado.value !is EstadoSiguiendo.Listo) {
                    _estado.value = EstadoSiguiendo.Cargando
                }
            }

            is EstadoSesion.Conectado -> {
                val cambioCuenta = userIdCargado != sesion.userId
                val necesitaCargar = cambioCuenta || _estado.value !is EstadoSiguiendo.Listo
                if (necesitaCargar) {
                    solicitarCarga(mostrarCargando = true, userId = sesion.userId)
                }
            }

            EstadoSesion.SinConexion -> {
                trabajoCarga?.cancel()
                trabajoCarga = null
                if (_estado.value !is EstadoSiguiendo.Listo) {
                    userIdCargado = null
                    _estado.value = EstadoSiguiendo.Error(GestorSesion.MENSAJE_SIN_CONEXION)
                }
            }

            is EstadoSesion.SinSesion,
            is EstadoSesion.EsperandoAprobacion,
            EstadoSesion.PidiendoCodigo,
            is EstadoSesion.Error,
            -> {
                trabajoCarga?.cancel()
                trabajoCarga = null
                userIdCargado = null
                _estado.value = EstadoSiguiendo.SinSesion
            }
        }
    }

    private fun iniciarRefrescoPeriodico() {
        trabajoPeriodico?.cancel()
        trabajoPeriodico = viewModelScope.launch {
            while (isActive) {
                delay(intervaloRefrescoMs)
                val sesion = estadoSesion.value
                if (sesion is EstadoSesion.Conectado && trabajoCarga?.isActive != true) {
                    solicitarCarga(mostrarCargando = false, userId = sesion.userId)
                }
            }
        }
    }

    private fun solicitarCarga(
        mostrarCargando: Boolean,
        userId: String,
    ) {
        trabajoCarga?.cancel()
        if (mostrarCargando) {
            _estado.value = EstadoSiguiendo.Cargando
        }
        trabajoCarga = viewModelScope.launch {
            val resultado = cargarDirectos()
            if (estadoSesion.value !is EstadoSesion.Conectado) {
                return@launch
            }
            // En silencio solo una lista sustituye a otra. Si la sesión se cierra de verdad,
            // avisa `estadoSesion`; aquí «caducada» puede ser solo que no hay red.
            // Tampoco una lista a medias sustituye a una completa: quitaría canales que siguen en directo.
            val anterior = _estado.value
            if (!mostrarCargando && anterior is EstadoSiguiendo.Listo &&
                (resultado !is EstadoSiguiendo.Listo || (anterior.completo && !resultado.completo))
            ) {
                return@launch
            }
            if (resultado is EstadoSiguiendo.Listo) {
                userIdCargado = userId
            }
            _estado.value = resultado
        }
    }

    companion object {
        const val INTERVALO_REFRESCO_MS: Long = 2L * 60L * 1_000L

        fun factory(
            gestorSesion: GestorSesion,
            repositorio: RepositorioDirectos,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(SiguiendoViewModel::class.java)) {
                    return SiguiendoViewModel(
                        gestorSesion = gestorSesion,
                        repositorio = repositorio,
                    ) as T
                }
                throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
            }
        }
    }
}
