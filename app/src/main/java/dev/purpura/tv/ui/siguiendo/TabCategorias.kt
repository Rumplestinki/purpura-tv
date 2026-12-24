package dev.purpura.tv.ui.siguiendo

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import dev.purpura.tv.R
import dev.purpura.tv.datos.seguidos.CategoriaSeguida
import dev.purpura.tv.datos.seguidos.EstadoSeguidos
import dev.purpura.tv.ui.comun.EsqueletoTarjetaCategoria
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.anchoTarjetaCategoria

internal const val ID_REJILLA_CATEGORIAS = "siguiendo_rejilla_categorias"

/** Categorías: lo que tus canales están jugando ahora. OK la abre en Explorar. */
@Composable
internal fun TabCategorias(
    estado: EstadoSeguidos<CategoriaSeguida>,
    memoria: MemoriaFoco,
    estadoRejilla: LazyGridState,
    focoInicial: FocusRequester,
    acciones: AccionesSiguiendo,
) {
    ContenidoDeLista(
        estado = estado,
        textoVacio = stringResource(R.string.siguiendo_vacio_categorias),
        focoInicial = focoInicial,
        onReintentar = { acciones.onReintentar(PestanaSiguiendo.CATEGORIAS) },
        onIrAAjustes = acciones.onIrAAjustes,
        esqueleto = { EsqueletoFilas { EsqueletoTarjetaCategoria() } },
    ) { lista ->
        RejillaSiguiendo(
            elementos = lista.elementos,
            clave = ::claveDeCategoria,
            idFila = ID_REJILLA_CATEGORIAS,
            memoria = memoria,
            focoInicial = focoInicial,
            estado = estadoRejilla,
            anchoTarjeta = LocalDimensionesPantalla.current.anchoTarjetaCategoria,
        ) { categoria, modificador ->
            TarjetaDeCategoriaSeguida(categoria, acciones, modificador)
        }
    }
}
