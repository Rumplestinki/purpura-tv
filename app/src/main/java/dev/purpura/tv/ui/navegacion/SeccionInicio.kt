package dev.purpura.tv.ui.navegacion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.datos.progreso.AlmacenProgreso
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.ui.inicio.AccionesInicio
import dev.purpura.tv.ui.inicio.PantallaInicio
import dev.purpura.tv.ui.inicio.PortadaViewModel
import dev.purpura.tv.ui.siguiendo.SiguiendoViewModel

@Composable
internal fun SeccionInicio(
    accesos: AccesosSeccion,
    siguiendoViewModel: SiguiendoViewModel,
) {
    val context = LocalContext.current
    val app = context.applicationContext as PurpuraApp
    val almacenProgreso = remember(context) { AlmacenProgreso.obtener(context) }
    val portadaViewModel: PortadaViewModel = viewModel(
        factory = PortadaViewModel.factory(
            gestorSesion = app.gestorSesion,
            clienteHelix = app.clienteHelix,
            siguiendo = siguiendoViewModel.estado,
        ),
    )
    val acciones = remember(accesos) { accionesDeInicio(accesos) }
    PantallaInicio(
        almacenProgreso = almacenProgreso,
        siguiendoViewModel = siguiendoViewModel,
        portadaViewModel = portadaViewModel,
        gestorSesion = app.gestorSesion,
        acciones = acciones,
        focoInicial = accesos.focoInicial,
        focoEnMenu = accesos.focoEnMenu,
        solicitarFocoAlIniciar = false,
    )
}

private fun accionesDeInicio(accesos: AccesosSeccion) = AccionesInicio(
    abrirVod = { progreso ->
        accesos.abrirVideo(
            OrigenStream.Vod(progreso.idVod),
            progreso.titulo,
            progreso.canal,
            progreso.miniaturaUrl,
        )
    },
    abrirDirecto = { directo -> accesos.abrirDirecto(directo.login) },
    abrirCanal = { directo -> accesos.abrirCanal(directo.idCanal) },
    abrirClip = { clip ->
        accesos.abrirVideo(
            OrigenStream.Clip(clip.clip.id),
            clip.clip.titulo,
            clip.nombreCanal,
            clip.clip.miniaturaUrl,
        )
    },
    abrirCategoria = accesos.abrirCategoria,
    irAExplorar = { accesos.irA(Destino.Explorar) },
    irAAjustes = { accesos.irA(Destino.Ajustes) },
)
