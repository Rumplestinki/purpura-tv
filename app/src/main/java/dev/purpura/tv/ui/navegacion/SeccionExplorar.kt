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
import dev.purpura.tv.R
import dev.purpura.tv.datos.explorar.RepositorioExplorar
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.ui.explorar.ExplorarViewModel
import dev.purpura.tv.ui.explorar.PantallaCategoria
import dev.purpura.tv.ui.explorar.PantallaExplorar

/**
 * [reiniciarExplorar] y [categoriaPendiente] viven en la app para sobrevivir a cambiar de sección.
 */
@Composable
internal fun SeccionExplorar(
    accesos: AccesosSeccion,
    reiniciarExplorar: Int,
    categoriaPendiente: Categoria?,
    onCategoriaPendienteConsumida: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as PurpuraApp
    val repositorioExplorar = remember(app) {
        RepositorioExplorar(
            gestorSesion = app.gestorSesion,
            clienteHelix = app.clienteHelix,
            mensajeErrorCategorias = app.getString(R.string.explorar_error_generico),
            mensajeErrorDirectos = app.getString(R.string.explorar_categoria_error_generico),
            mensajeLimiteExcedido = app.getString(R.string.explorar_error_limite),
        )
    }
    val viewModel: ExplorarViewModel = viewModel(
        factory = ExplorarViewModel.factory(
            gestorSesion = app.gestorSesion,
            repositorio = repositorioExplorar,
        ),
    )
    val categoriaSeleccionada by viewModel.categoriaSeleccionada.collectAsState()
    val gridStateCategorias = rememberLazyGridState()

    LaunchedEffect(reiniciarExplorar) {
        if (reiniciarExplorar > 0 && categoriaSeleccionada != null) {
            viewModel.cerrarCategoria()
        }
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
            onClickCategoria = viewModel::abrirCategoria,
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
