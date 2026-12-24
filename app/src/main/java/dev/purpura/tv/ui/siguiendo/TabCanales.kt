package dev.purpura.tv.ui.siguiendo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpura.tv.R
import dev.purpura.tv.datos.seguidos.CanalSeguidoEnLista
import dev.purpura.tv.datos.seguidos.EstadoSeguidos
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.theme.SuperficieOscura

internal const val ID_REJILLA_CANALES = "siguiendo_rejilla_canales"

/**
 * Canales: todos los que sigues, con los que están en vivo primero. OK abre el directo si está en
 * vivo y, si no, su página; OK mantenido, siempre su página.
 */
@Composable
internal fun TabCanales(
    estado: EstadoSeguidos<CanalSeguidoEnLista>,
    memoria: MemoriaFoco,
    estadoRejilla: LazyGridState,
    focoInicial: FocusRequester,
    acciones: AccionesSiguiendo,
) {
    ContenidoDeLista(
        estado = estado,
        // Sin canales se enseña «no sigues a nadie» en lugar de esta frase.
        textoVacio = stringResource(R.string.siguiendo_no_sigues_titulo),
        focoInicial = focoInicial,
        onReintentar = { acciones.onReintentar(PestanaSiguiendo.CANALES) },
        onIrAAjustes = acciones.onIrAAjustes,
        esqueleto = { EsqueletoFilas { EsqueletoTarjetaCanal() } },
    ) { lista ->
        RejillaSiguiendo(
            elementos = lista.elementos,
            clave = { it.canal.id },
            idFila = ID_REJILLA_CANALES,
            memoria = memoria,
            focoInicial = focoInicial,
            estado = estadoRejilla,
            anchoTarjeta = LocalDimensionesPantalla.current.anchoTarjetaCanal,
            conRelleno = false,
        ) { canal, modificador ->
            TarjetaCanalSeguido(
                canal = canal,
                onClick = { acciones.onClickCanal(canal) },
                onMantenerOk = { acciones.onMantenerCanal(canal) },
                modifier = modificador,
            )
        }
    }
}

@Composable
private fun EsqueletoTarjetaCanal(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(LocalDimensionesPantalla.current.anchoTarjetaCanal)
            .height(130.dp)
            .background(SuperficieOscura, RoundedCornerShape(12.dp)),
    )
}
