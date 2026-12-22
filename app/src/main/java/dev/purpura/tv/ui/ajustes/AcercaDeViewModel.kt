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
import dev.purpura.tv.datos.actualizacion.NovedadesTexto
import dev.purpura.tv.datos.actualizacion.ResultadoActualizacion
import dev.purpura.tv.datos.actualizacion.VersionDisponible
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

data class EstadoAcercaDe(
    val versionInstalada: String = "",
    val busqueda: BusquedaActualizacion = BusquedaActualizacion.Inactiva,
    val avisar: Boolean = true,
)

class AcercaDeViewModel(
    private val buscador: BuscadorActualizaciones,
    private val almacen: AlmacenActualizacion,
    versionInstalada: String,
) : ViewModel() {

    private val _estado = MutableStateFlow(
        EstadoAcercaDe(
            versionInstalada = versionInstalada,
            // La versión recordada se muestra sin red.
            busqueda = almacen.disponible.value?.aBusqueda() ?: BusquedaActualizacion.Inactiva,
            avisar = almacen.avisarActivado(),
        ),
    )
    val estado: StateFlow<EstadoAcercaDe> = _estado.asStateFlow()

    fun buscar() {
        if (_estado.value.busqueda == BusquedaActualizacion.Buscando) return
        _estado.update { it.copy(busqueda = BusquedaActualizacion.Buscando) }
        viewModelScope.launch {
            val resultado = buscador.buscar()
            _estado.update { it.copy(busqueda = resultado.aBusqueda()) }
        }
    }

    fun cambiarAvisar(activado: Boolean) {
        almacen.guardarAvisar(activado)
        _estado.update { it.copy(avisar = activado) }
    }

    companion object {
        fun factory(
            buscador: BuscadorActualizaciones,
            almacen: AlmacenActualizacion,
            versionInstalada: String,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(AcercaDeViewModel::class.java)) {
                    "ViewModel desconocido: ${modelClass.name}"
                }
                return AcercaDeViewModel(buscador, almacen, versionInstalada) as T
            }
        }
    }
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
            versionInstalada = BuildConfig.VERSION_NAME,
        ),
    )
    val estado by viewModel.estado.collectAsState()
    return estado to AccionesAcercaDe(viewModel::buscar, viewModel::cambiarAvisar)
}
