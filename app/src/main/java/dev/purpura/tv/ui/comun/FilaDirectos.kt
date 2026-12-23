package dev.purpura.tv.ui.comun

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

/** Desde dónde se dibuja la fila: primera tarjeta visible y píxeles que lleva desplazada. */
internal data class PosicionFila(val indice: Int, val desplazamiento: Int)

/** Tarjeta con el foco y a cuántos píxeles del inicio de la fila está; `margenMaximo` la deja entera a la vista. */
internal data class TarjetaEnFila(val login: String, val margen: Int, val margenMaximo: Int)

/**
 * Posición de la fila cuando cambian los directos o su orden. `LazyRow` seguiría a la tarjeta que
 * estaba primera, vaya donde vaya: la fila saltaría con ella o escondería las que la adelantan.
 *
 * - Con el foco en la fila, la tarjeta enfocada se queda en el mismo punto de la pantalla.
 * - Sin foco, o si esa tarjeta ya no está, la fila no se mueve.
 */
internal fun posicionTrasCambio(
    logins: List<String>,
    actual: PosicionFila,
    enfocada: TarjetaEnFila?,
): PosicionFila {
    val indiceEnfocada = enfocada?.let { logins.indexOf(it.login) } ?: -1
    if (enfocada != null && indiceEnfocada >= 0) {
        val margen = enfocada.margen.coerceIn(0, enfocada.margenMaximo.coerceAtLeast(0))
        return PosicionFila(indiceEnfocada, -margen)
    }
    return actual.copy(indice = actual.indice.coerceIn(0, logins.lastIndex.coerceAtLeast(0)))
}

private fun LazyListState.tarjetaVisible(login: String): TarjetaEnFila? {
    val info = layoutInfo
    val tarjeta = info.visibleItemsInfo.firstOrNull { it.key == login } ?: return null
    return TarjetaEnFila(
        login = login,
        margen = tarjeta.offset,
        margenMaximo = info.viewportEndOffset - info.afterContentPadding - tarjeta.size,
    )
}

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
    if (directos.isEmpty()) return

    val dimensiones = LocalDimensionesPantalla.current
    val restaurador = LocalRestauradorFoco.current
    val clavesDirectos = remember(directos) { directos.map { it.login } }
    RegistrarFilaFoco(
        fila = idFilaFoco,
        orden = ordenFilaFoco,
        claves = clavesDirectos,
        foco = { login -> focosTarjetas[login] },
    )
    var ultimoLoginEnfocado by remember {
        mutableStateOf(ultimoLoginInicial ?: directos.first().login)
    }
    // Sin estado observable: solo se consultan al llegar una lista nueva.
    val filaConFoco = remember { booleanArrayOf(false) }
    val clavesAnteriores = remember { arrayOf(clavesDirectos) }
    SideEffect {
        if (clavesAnteriores[0] == clavesDirectos) return@SideEffect
        clavesAnteriores[0] = clavesDirectos
        val enfocada = if (filaConFoco[0]) listState.tarjetaVisible(ultimoLoginEnfocado) else null
        val posicion = posicionTrasCambio(
            logins = clavesDirectos,
            actual = PosicionFila(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset),
            enfocada = enfocada,
        )
        listState.requestScrollToItem(posicion.indice, posicion.desplazamiento)
        val indiceEnfocada = enfocada?.let { clavesDirectos.indexOf(it.login) } ?: -1
        if (enfocada != null && indiceEnfocada >= 0) {
            restaurador?.recordar(idFilaFoco, enfocada.login, indiceEnfocada)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensiones.margenHorizontal),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = titulo,
                color = TextoClaro,
                fontSize = (22f * dimensiones.escalaTitulos).sp,
                lineHeight = (28f * dimensiones.escalaTitulos).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!textoAyuda.isNullOrBlank()) {
                Text(
                    text = textoAyuda,
                    color = TextoSecundario,
                    fontSize = (14f * dimensiones.escalaTitulos).sp,
                    lineHeight = (18f * dimensiones.escalaTitulos).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { filaConFoco[0] = it.hasFocus }
                .focusProperties {
                    onEnter = {
                        val destino = ultimoLoginEnfocado.let { focosTarjetas[it] }
                            ?: ultimoLoginInicial?.let { focosTarjetas[it] }
                            ?: focosTarjetas[directos.first().login]
                            ?: focosTarjetas.values.firstOrNull()
                        destino?.requestFocus()
                    }
                }
                .focusGroup(),
            contentPadding = PaddingValues(horizontal = dimensiones.margenHorizontal, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
        ) {
            itemsIndexed(
                items = directos,
                key = { _, directo -> directo.login },
            ) { indice, directo ->
                val focoTarjeta = remember(directo.login, indice == 0, focoPrimeraTarjeta) {
                    if (indice == 0) focoPrimeraTarjeta else FocusRequester()
                }
                DisposableEffect(directo.login, focoTarjeta) {
                    focosTarjetas[directo.login] = focoTarjeta
                    onDispose {
                        if (focosTarjetas[directo.login] === focoTarjeta) {
                            focosTarjetas.remove(directo.login)
                        }
                    }
                }
                Box(
                    modifier = Modifier.onFocusChanged { estado ->
                        if (estado.hasFocus) {
                            ultimoLoginEnfocado = directo.login
                            restaurador?.recordar(idFilaFoco, directo.login, indice)
                            onTarjetaEnfocada(directo)
                        }
                    },
                ) {
                    TarjetaDirecto(
                        directo = directo,
                        onClick = { onClickDirecto(directo) },
                        onMantenerOk = onMantenerDirecto?.let { accion ->
                            { accion(directo) }
                        },
                        modifier = Modifier.focusRequester(focoTarjeta),
                    )
                }
            }
        }
    }
}
