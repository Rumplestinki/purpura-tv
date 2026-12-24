package dev.purpura.tv.ui.siguiendo

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import dev.purpura.tv.R
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.TarjetaDirecto

internal const val ID_REJILLA_EN_VIVO = "siguiendo_rejilla_en_vivo"

/** En vivo: todos tus canales en vivo, por espectadores ([enVivo] llega ya ordenado). */
@Composable
internal fun TabEnVivo(
    enVivo: List<Directo>,
    memoria: MemoriaFoco,
    estadoRejilla: LazyGridState,
    focoInicial: FocusRequester,
    acciones: AccionesSiguiendo,
) {
    if (enVivo.isEmpty()) {
        MensajeVacio(texto = stringResource(R.string.siguiendo_vacio_en_vivo), foco = focoInicial)
        return
    }
    RejillaSiguiendo(
        elementos = enVivo,
        clave = { it.login },
        idFila = ID_REJILLA_EN_VIVO,
        memoria = memoria,
        focoInicial = focoInicial,
        estado = estadoRejilla,
        anchoTarjeta = LocalDimensionesPantalla.current.anchoTarjeta,
    ) { directo, modificador ->
        TarjetaDirecto(
            directo = directo,
            onClick = { acciones.onClickDirecto(directo) },
            onMantenerOk = acciones.onMantenerDirecto?.let { accion -> { accion(directo) } },
            modifier = modificador,
        )
    }
}
