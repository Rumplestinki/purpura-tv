package dev.purpura.tv.ui.navegacion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.datos.progreso.AlmacenProgreso
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.ui.inicio.PantallaInicio
import dev.purpura.tv.ui.siguiendo.SiguiendoViewModel

@Composable
internal fun SeccionInicio(
    accesos: AccesosSeccion,
    siguiendoViewModel: SiguiendoViewModel,
) {
    val context = LocalContext.current
    val app = context.applicationContext as PurpuraApp
    val almacenProgreso = remember(context) { AlmacenProgreso.obtener(context) }
    PantallaInicio(
        almacenProgreso = almacenProgreso,
        siguiendoViewModel = siguiendoViewModel,
        gestorSesion = app.gestorSesion,
        focoInicial = accesos.focoInicial,
        focoEnMenu = accesos.focoEnMenu,
        solicitarFocoAlIniciar = false,
        onAbrirVod = { progreso ->
            accesos.abrirVideo(
                OrigenStream.Vod(progreso.idVod),
                progreso.titulo,
                progreso.canal,
                progreso.miniaturaUrl,
            )
        },
        onAbrirDirecto = { directo -> accesos.abrirDirecto(directo.login) },
        onAbrirCanal = { directo -> accesos.abrirCanal(directo.idCanal) },
        onExplorarDirectos = { accesos.irA(Destino.Explorar) },
        onIrAAjustes = { accesos.irA(Destino.Ajustes) },
    )
}
