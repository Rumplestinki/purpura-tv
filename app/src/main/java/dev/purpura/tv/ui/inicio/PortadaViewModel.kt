package dev.purpura.tv.ui.inicio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.portada.EstadoPortada
import dev.purpura.tv.datos.portada.RepositorioPortada
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Los canales seguidos con los que pedir la portada, o `null` si aún no toca: falta saber quién está
 * en vivo o no hay con quién conectarse. Si esa lista falló, se pide sin ella.
 */
internal fun seguidosParaPortada(siguiendo: EstadoSiguiendo, sesion: EstadoSesion): List<Directo>? {
    if (sesion !is EstadoSesion.Conectado) return null
    return when (siguiendo) {
        // «Sin sesión» con la sesión abierta: Siguiendo aún no se ha enterado de que entraste.
        EstadoSiguiendo.Cargando, EstadoSiguiendo.SinSesion -> null
        is EstadoSiguiendo.Listo -> siguiendo.enVivo
        is EstadoSiguiendo.Error, EstadoSiguiendo.SesionCaducada -> emptyList()
    }
}

private fun EstadoSesion.estaCerrada(): Boolean = when (this) {
    EstadoSesion.Restaurando, EstadoSesion.SinConexion, is EstadoSesion.Conectado -> false
    is EstadoSesion.SinSesion,
    is EstadoSesion.EsperandoAprobacion,
    EstadoSesion.PidiendoCodigo,
    is EstadoSesion.Error,
    -> true
}

/** Pide la portada solo mientras Inicio está a la vista. Cada cuánto toca lo decide el repositorio. */
class PortadaViewModel internal constructor(
    portada: StateFlow<EstadoPortada>,
    private val cargar: suspend (List<Directo>) -> Unit,
    private val siguiendo: StateFlow<EstadoSiguiendo>,
    private val sesion: StateFlow<EstadoSesion>,
) : ViewModel() {

    constructor(
        repositorio: RepositorioPortada,
        siguiendo: StateFlow<EstadoSiguiendo>,
        gestorSesion: GestorSesion,
    ) : this(
        portada = repositorio.estado,
        cargar = { seguidos -> repositorio.cargar(seguidos) },
        siguiendo = siguiendo,
        sesion = gestorSesion.estado,
    )

    private val reintentando = MutableStateFlow(false)
    private var trabajo: Job? = null

    /** El de la portada, salvo que tras «Reintentar» el error anterior se ve como carga. */
    val estado: StateFlow<EstadoPortada> = combine(portada, reintentando) { actual, reintenta ->
        if (reintenta && actual is EstadoPortada.Error) EstadoPortada.Cargando else actual
    }.stateIn(viewModelScope, SharingStarted.Eagerly, portada.value)

    init {
        viewModelScope.launch {
            // Sin sesión no se pide nada: solo se olvida la portada de la cuenta anterior.
            sesion.collect { if (it.estaCerrada()) cargar(emptyList()) }
        }
    }

    fun establecerVisible(esVisible: Boolean) {
        if (!esVisible) {
            trabajo?.cancel()
            trabajo = null
        } else if (trabajo == null) {
            iniciar()
        }
    }

    fun reintentar() {
        if (trabajo == null) return
        reintentando.value = true
        trabajo?.cancel()
        iniciar()
    }

    private fun iniciar() {
        trabajo = viewModelScope.launch {
            // Se leen los valores de ahora: al volver la conexión, Siguiendo pasa a «cargando» justo antes.
            combine(siguiendo, sesion) { _, _ -> seguidosParaPortada(siguiendo.value, sesion.value) }
                .collect { seguidos ->
                    if (seguidos != null) {
                        cargar(seguidos)
                        reintentando.value = false
                    }
                }
        }
    }

    companion object {
        fun factory(
            gestorSesion: GestorSesion,
            clienteHelix: ClienteHelix,
            siguiendo: StateFlow<EstadoSiguiendo>,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(PortadaViewModel::class.java)) {
                    return PortadaViewModel(
                        repositorio = RepositorioPortada(gestorSesion, clienteHelix),
                        siguiendo = siguiendo,
                        gestorSesion = gestorSesion,
                    ) as T
                }
                throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
            }
        }
    }
}
