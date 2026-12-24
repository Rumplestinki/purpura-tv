package dev.purpura.tv.ui.navegacion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.datos.busqueda.RepositorioBusqueda
import dev.purpura.tv.ui.buscar.BuscarViewModel
import dev.purpura.tv.ui.buscar.PantallaBuscar

@Composable
internal fun SeccionBuscar(accesos: AccesosSeccion) {
    val app = LocalContext.current.applicationContext as PurpuraApp
    val repositorioBusqueda = remember(app) {
        RepositorioBusqueda(
            gestorSesion = app.gestorSesion,
            clienteHelix = app.clienteHelix,
            mensajeError = app.getString(R.string.buscar_error_generico),
            mensajeLimiteExcedido = app.getString(R.string.buscar_error_limite),
        )
    }
    val viewModel: BuscarViewModel = viewModel(
        factory = BuscarViewModel.factory(
            gestorSesion = app.gestorSesion,
            repositorio = repositorioBusqueda,
            context = app,
        ),
    )
    PantallaBuscar(
        viewModel = viewModel,
        focoInicial = accesos.focoInicial,
        focoEnMenu = accesos.focoEnMenu,
        onClickCanalEnVivo = { canal -> accesos.abrirDirecto(canal.login) },
        onAbrirPaginaCanal = { canal -> accesos.abrirCanal(canal.id) },
        onClickCategoria = accesos.abrirCategoria,
        onIrAAjustes = { accesos.irA(Destino.Ajustes) },
    )
}
