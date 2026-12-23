package dev.purpura.tv.ui.ajustes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.purpura.tv.BuildConfig
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.datos.actualizacion.AlmacenActualizacion
import dev.purpura.tv.datos.actualizacion.BuscadorActualizaciones
import dev.purpura.tv.datos.actualizacion.ControladorActualizacion
import dev.purpura.tv.datos.actualizacion.EstadoActualizacion
import dev.purpura.tv.datos.actualizacion.NovedadesTexto
import dev.purpura.tv.datos.actualizacion.ResultadoActualizacion
import dev.purpura.tv.datos.actualizacion.VersionDisponible
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface BusquedaActualizacion {
    data object Inactiva : BusquedaActualizacion
    data object Buscando : BusquedaActualizacion
    data object AlDia : BusquedaActualizacion
    data class Disponible(val version: String, val novedades: String) : BusquedaActualizacion
    data object SinPublicar : BusquedaActualizacion
    data object Error : BusquedaActualizacion
}

private val SIN_INSTALACION: StateFlow<EstadoActualizacion> =
    MutableStateFlow<EstadoActualizacion>(EstadoActualizacion.Inactivo).asStateFlow()

data class EstadoAcercaDe(
    val versionInstalada: String = "",
    val busqueda: BusquedaActualizacion = BusquedaActualizacion.Inactiva,
    val avisar: Boolean = true,
    /** Aparte para que el progreso solo recomponga el botón, no toda la pantalla de Ajustes. */
    val instalacion: StateFlow<EstadoActualizacion> = SIN_INSTALACION,
)

class AcercaDeViewModel(
    private val buscador: BuscadorActualizaciones,
    private val almacen: AlmacenActualizacion,
    private val controlador: ControladorActualizacion,
    versionInstalada: String,
) : ViewModel() {

    private val _estado = MutableStateFlow(
        EstadoAcercaDe(
            versionInstalada = versionInstalada,
            // La versión recordada se muestra sin red.
            busqueda = almacen.disponible.value?.aBusqueda() ?: BusquedaActualizacion.Inactiva,
            avisar = almacen.avisarActivado(),
            instalacion = controlador.estado,
        ),
    )
    val estado: StateFlow<EstadoAcercaDe> = _estado.asStateFlow()

    init {
        // La misma versión que marca el menú: la comprobación automática puede encontrarla más tarde.
        viewModelScope.launch {
            val instalando = controlador.estado.map { it.enMarcha }.distinctUntilChanged()
            combine(almacen.disponible, instalando, ::Pair).collect { (version, enMarcha) ->
                _estado.update { it.copy(busqueda = it.busqueda.conRecordada(version, enMarcha)) }
            }
        }
    }

    fun buscar() {
        if (_estado.value.busqueda == BusquedaActualizacion.Buscando) return
        _estado.update { it.copy(busqueda = BusquedaActualizacion.Buscando) }
        viewModelScope.launch {
            val resultado = buscador.buscar()
            // Si falla pero ya se conocía una versión nueva, se sigue ofreciendo.
            val recordada = almacen.disponible.value?.takeIf { resultado is ResultadoActualizacion.Error }
            _estado.update { it.copy(busqueda = recordada?.aBusqueda() ?: resultado.aBusqueda()) }
        }
    }

    /** «Actualizar a x»: lo trabaja el controlador de la app, no esta pantalla. */
    fun actualizar() {
        val disponible = almacen.disponible.value ?: return
        controlador.iniciar(disponible.apk)
    }

    /** De vuelta de la pantalla del permiso: el controlador sigue solo si ya se dio. */
    fun alVolver() = controlador.alVolver()

    fun cambiarAvisar(activado: Boolean) {
        almacen.guardarAvisar(activado)
        _estado.update { it.copy(avisar = activado) }
    }

    companion object {
        fun factory(
            buscador: BuscadorActualizaciones,
            almacen: AlmacenActualizacion,
            controlador: ControladorActualizacion,
            versionInstalada: String,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(AcercaDeViewModel::class.java)) {
                    "ViewModel desconocido: ${modelClass.name}"
                }
                return AcercaDeViewModel(buscador, almacen, controlador, versionInstalada) as T
            }
        }
    }
}

private val EstadoActualizacion.enMarcha: Boolean
    get() = this != EstadoActualizacion.Inactivo && this !is EstadoActualizacion.Fallo

/** No pisa una búsqueda en curso ni cambia la versión que se está instalando. */
private fun BusquedaActualizacion.conRecordada(
    version: VersionDisponible?,
    instalacionEnMarcha: Boolean,
): BusquedaActualizacion = when {
    this == BusquedaActualizacion.Buscando -> this
    this is BusquedaActualizacion.Disponible && instalacionEnMarcha -> this
    version != null -> version.aBusqueda()
    this is BusquedaActualizacion.Disponible -> BusquedaActualizacion.Inactiva
    else -> this
}

internal fun VersionDisponible.aBusqueda(): BusquedaActualizacion =
    BusquedaActualizacion.Disponible(
        version = version.toString(),
        novedades = NovedadesTexto.limpiar(novedades),
    )

internal fun ResultadoActualizacion.aBusqueda(): BusquedaActualizacion = when (this) {
    ResultadoActualizacion.AlDia -> BusquedaActualizacion.AlDia
    is ResultadoActualizacion.Disponible ->
        BusquedaActualizacion.Disponible(
        version = version.toString(),
        novedades = NovedadesTexto.limpiar(novedades),
    )
    ResultadoActualizacion.SinPublicar -> BusquedaActualizacion.SinPublicar
    is ResultadoActualizacion.Error -> BusquedaActualizacion.Error
}

/** Estado y acciones de «Acerca de» ligados al ciclo de vida de la pantalla de Ajustes. */
@Composable
internal fun rememberAcercaDe(): Pair<EstadoAcercaDe, AccionesAcercaDe> {
    val app = LocalContext.current.applicationContext as? PurpuraApp
        ?: return EstadoAcercaDe(versionInstalada = BuildConfig.VERSION_NAME) to AccionesAcercaDe()
    val viewModel: AcercaDeViewModel = viewModel(
        factory = AcercaDeViewModel.factory(
            buscador = app.buscadorActualizaciones,
            almacen = app.almacenActualizacion,
            controlador = app.controladorActualizacion,
            versionInstalada = BuildConfig.VERSION_NAME,
        ),
    )
    val estado by viewModel.estado.collectAsState()
    return estado to AccionesAcercaDe(viewModel::buscar, viewModel::cambiarAvisar, viewModel::actualizar, viewModel::alVolver)
}
