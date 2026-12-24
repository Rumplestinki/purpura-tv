package dev.purpura.tv.ui.navegacion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.datos.progreso.AlmacenProgreso
import dev.purpura.tv.player.mosaico.MosaicoActivity
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.ui.mosaico.PantallaSeleccionMosaico
import dev.purpura.tv.ui.mosaico.SeleccionMosaicoViewModel
import dev.purpura.tv.ui.siguiendo.AccionesSiguiendo
import dev.purpura.tv.ui.siguiendo.DestinoCanal
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import dev.purpura.tv.ui.siguiendo.PantallaSiguiendo
import dev.purpura.tv.ui.siguiendo.SeguidosViewModel
import dev.purpura.tv.ui.siguiendo.SiguiendoViewModel
import dev.purpura.tv.ui.siguiendo.categoriaParaAbrir
import dev.purpura.tv.ui.siguiendo.destinoDeCanal

/** El estado del mosaico vive en la app para sobrevivir a cambiar de sección. */
@Composable
internal fun SeccionSiguiendo(
    accesos: AccesosSeccion,
    siguiendoViewModel: SiguiendoViewModel,
    seleccionMosaicoAbierta: Boolean,
    onSeleccionMosaicoAbierta: (Boolean) -> Unit,
    enfocarBotonMosaico: Boolean,
    onEnfocarBotonMosaico: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as PurpuraApp
    if (seleccionMosaicoAbierta) {
        val estadoSiguiendo by siguiendoViewModel.estado.collectAsState()
        val directosEnVivo = (estadoSiguiendo as? EstadoSiguiendo.Listo)?.enVivo.orEmpty()
        val viewModelSeleccion: SeleccionMosaicoViewModel = viewModel()
        PantallaSeleccionMosaico(
            viewModel = viewModelSeleccion,
            directosEnVivo = directosEnVivo,
            focoInicial = accesos.focoInicial,
            onConfirmarMosaico = { canales ->
                viewModelSeleccion.reiniciar()
                onSeleccionMosaicoAbierta(false)
                onEnfocarBotonMosaico(true)
                context.startActivity(MosaicoActivity.intent(context, canales))
            },
        )
    } else {
        // Vive en la app: al volver del mosaico las pestañas siguen como estaban.
        val seguidosViewModel: SeguidosViewModel = viewModel(
            factory = SeguidosViewModel.factory(
                gestorSesion = app.gestorSesion,
                clienteHelix = app.clienteHelix,
            ),
        )
        val almacenProgreso = remember(context) { AlmacenProgreso.obtener(context) }
        val acciones = remember(accesos) { accionesDeSiguiendo(accesos) }
        PantallaSiguiendo(
            viewModel = siguiendoViewModel,
            seguidos = seguidosViewModel,
            almacenProgreso = almacenProgreso,
            focoInicial = accesos.focoInicial,
            focoEnMenu = accesos.focoEnMenu,
            acciones = acciones,
            onAbrirMosaico = {
                onEnfocarBotonMosaico(false)
                onSeleccionMosaicoAbierta(true)
            },
            enfocarBotonMosaico = enfocarBotonMosaico,
            onFocoMosaicoConsumido = { onEnfocarBotonMosaico(false) },
        )
    }
}

/** A dónde lleva OK en cada cosa de Siguiendo; lo de dentro de la pantalla lo añade ella misma. */
private fun accionesDeSiguiendo(accesos: AccesosSeccion) = AccionesSiguiendo(
    onClickDirecto = { directo -> accesos.abrirDirecto(directo.login) },
    onMantenerDirecto = { directo -> accesos.abrirCanal(directo.idCanal) },
    onAbrirProgreso = { progreso ->
        accesos.abrirVideo(
            OrigenStream.Vod(progreso.idVod),
            progreso.titulo,
            progreso.canal,
            progreso.miniaturaUrl,
        )
    },
    onAbrirVideo = { seguido ->
        val video = seguido.video
        accesos.abrirVideo(OrigenStream.Vod(video.vod.id), video.vod.titulo, video.nombreCanal, video.vod.miniaturaUrl)
    },
    onMantenerVideo = { seguido -> accesos.abrirCanal(seguido.video.idCanal) },
    onAbrirProximo = { proximo -> accesos.abrirCanal(proximo.idCanal) },
    onAbrirCategoria = { categoria -> categoriaParaAbrir(categoria)?.let(accesos.abrirCategoria) },
    onClickCanal = { canal ->
        when (destinoDeCanal(enVivo = canal.enVivo, pulsacionLarga = false)) {
            DestinoCanal.DIRECTO -> accesos.abrirDirecto(canal.canal.login)
            DestinoCanal.PAGINA_DEL_CANAL -> accesos.abrirCanal(canal.canal.id)
        }
    },
    onMantenerCanal = { canal ->
        when (destinoDeCanal(enVivo = canal.enVivo, pulsacionLarga = true)) {
            DestinoCanal.DIRECTO -> accesos.abrirDirecto(canal.canal.login)
            DestinoCanal.PAGINA_DEL_CANAL -> accesos.abrirCanal(canal.canal.id)
        }
    },
    onIrAExplorar = { accesos.irA(Destino.Explorar) },
    onIrAAjustes = { accesos.irA(Destino.Ajustes) },
)
