package dev.purpura.tv.ui.navegacion

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.datos.catalogo.PreferenciaIdiomaDirectos
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.portada.categoriasFrecuentes
import dev.purpura.tv.ui.explorar.ExplorarViewModel
import dev.purpura.tv.ui.explorar.PantallaCategoria
import dev.purpura.tv.ui.explorar.PantallaExplorar
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import dev.purpura.tv.ui.siguiendo.SiguiendoViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map

/**
 * [reiniciarExplorar] y [categoriaPendiente] viven en la app para sobrevivir a cambiar de sección.
 */
@Composable
internal fun SeccionExplorar(
    accesos: AccesosSeccion,
    siguiendoViewModel: SiguiendoViewModel,
    reiniciarExplorar: Int,
    categoriaPendiente: Categoria?,
    onCategoriaPendienteConsumida: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as PurpuraApp
    val preferenciaIdioma = remember(app) { PreferenciaIdiomaDirectos(app) }
    val viewModel: ExplorarViewModel = viewModel(
        factory = ExplorarViewModel.factory(
            gestorSesion = app.gestorSesion,
            repositorio = app.repositorioCatalogo,
            preferenciaIdioma = preferenciaIdioma,
        ),
    )
    val categoriaSeleccionada by viewModel.categoriaSeleccionada.collectAsState()
    val gridStateCategorias = rememberLazyGridState()

    LaunchedEffect(reiniciarExplorar) {
        if (reiniciarExplorar > 0 && categoriaSeleccionada != null) {
            viewModel.cerrarCategoria()
        }
    }

    // Para «Recomendado para ti»; en un efecto, para no recomponer la rejilla con cada refresco.
    LaunchedEffect(viewModel, siguiendoViewModel) {
        siguiendoViewModel.estado
            .filterIsInstance<EstadoSiguiendo.Listo>()
            .map { listo -> categoriasFrecuentes(listo.enVivo).map { it.id } }
            .distinctUntilChanged()
            .collect(viewModel::actualizarCategoriasSeguidas)
    }

    LaunchedEffect(viewModel, categoriaPendiente) {
        if (categoriaPendiente != null) {
            viewModel.abrirCategoria(categoriaPendiente)
            onCategoriaPendienteConsumida()
        }
    }

    DisposableEffect(viewModel) {
        onDispose {
            viewModel.limpiarSeleccionAlCambiarDestino()
        }
    }

    ManejadorAtrasCategoria(
        categoriaAbierta = categoriaSeleccionada != null,
        focoEnMenu = accesos.focoEnMenu,
        onCerrarCategoria = viewModel::cerrarCategoria,
    )

    val categoriaActiva = categoriaSeleccionada
    if (categoriaActiva != null) {
        PantallaCategoria(
            categoria = categoriaActiva,
            viewModel = viewModel,
            focoInicial = accesos.focoInicial,
            focoEnMenu = accesos.focoEnMenu,
            onClickDirecto = { directo -> accesos.abrirDirecto(directo.login) },
            onMantenerDirecto = { directo -> accesos.abrirCanal(directo.idCanal) },
            onIrAAjustes = {
                viewModel.limpiarSeleccionAlCambiarDestino()
                accesos.irA(Destino.Ajustes)
            },
        )
    } else {
        PantallaExplorar(
            viewModel = viewModel,
            focoInicial = accesos.focoInicial,
            focoEnMenu = accesos.focoEnMenu,
            gridState = gridStateCategorias,
            onClickDirecto = { directo -> accesos.abrirDirecto(directo.login) },
            onMantenerDirecto = { directo -> accesos.abrirCanal(directo.idCanal) },
            onIrAAjustes = { accesos.irA(Destino.Ajustes) },
        )
    }
}

@Composable
private fun ManejadorAtrasCategoria(
    categoriaAbierta: Boolean,
    focoEnMenu: () -> Boolean,
    onCerrarCategoria: () -> Unit,
) {
    BackHandler(enabled = !focoEnMenu() && categoriaAbierta) {
        onCerrarCategoria()
    }
}
