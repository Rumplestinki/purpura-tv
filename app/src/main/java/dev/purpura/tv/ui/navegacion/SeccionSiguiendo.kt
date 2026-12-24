package dev.purpura.tv.ui.navegacion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.platform.LocalContext
import dev.purpura.tv.player.mosaico.MosaicoActivity
import dev.purpura.tv.ui.mosaico.PantallaSeleccionMosaico
import dev.purpura.tv.ui.mosaico.SeleccionMosaicoViewModel
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import dev.purpura.tv.ui.siguiendo.PantallaSiguiendo
import dev.purpura.tv.ui.siguiendo.SiguiendoViewModel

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
        PantallaSiguiendo(
            viewModel = siguiendoViewModel,
            focoInicial = accesos.focoInicial,
            focoEnMenu = accesos.focoEnMenu,
            onClickDirecto = { directo -> accesos.abrirDirecto(directo.login) },
            onMantenerDirecto = { directo -> accesos.abrirCanal(directo.idCanal) },
            onAbrirMosaico = {
                onEnfocarBotonMosaico(false)
                onSeleccionMosaicoAbierta(true)
            },
            enfocarBotonMosaico = enfocarBotonMosaico,
            onFocoMosaicoConsumido = { onEnfocarBotonMosaico(false) },
            onIrAAjustes = { accesos.irA(Destino.Ajustes) },
        )
    }
}
