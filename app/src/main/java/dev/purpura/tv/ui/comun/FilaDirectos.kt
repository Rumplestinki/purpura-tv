package dev.purpura.tv.ui.comun

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import dev.purpura.tv.datos.modelo.Directo

/** `FilaTarjetas` de directos. */
@Composable
fun FilaDirectos(
    titulo: String,
    directos: List<Directo>,
    modifier: Modifier = Modifier,
    focoPrimeraTarjeta: FocusRequester = remember { FocusRequester() },
    onClickDirecto: (Directo) -> Unit = {},
    onMantenerDirecto: ((Directo) -> Unit)? = null,
    textoAyuda: String? = null,
    listState: LazyListState = rememberLazyListState(),
    focosTarjetas: MutableMap<String, FocusRequester> = remember { mutableMapOf() },
    onTarjetaEnfocada: (Directo) -> Unit = {},
    ultimoLoginInicial: String? = null,
    idFilaFoco: String = "fila_directos",
    ordenFilaFoco: Int = 0,
) {
    FilaTarjetas(
        titulo = TituloFila(titulo),
        elementos = directos,
        clave = { it.login },
        idFilaFoco = idFilaFoco,
        modifier = modifier,
        ordenFilaFoco = ordenFilaFoco,
        focoPrimeraTarjeta = focoPrimeraTarjeta,
        textoAyuda = textoAyuda,
        listState = listState,
        focosTarjetas = focosTarjetas,
        onTarjetaEnfocada = onTarjetaEnfocada,
        ultimaClaveInicial = ultimoLoginInicial,
    ) { directo, modificador ->
        TarjetaDirecto(
            directo = directo,
            onClick = { onClickDirecto(directo) },
            onMantenerOk = onMantenerDirecto?.let { accion -> { accion(directo) } },
            modifier = modificador,
        )
    }
}
