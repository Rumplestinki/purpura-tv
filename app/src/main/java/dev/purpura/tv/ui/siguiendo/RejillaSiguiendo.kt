package dev.purpura.tv.ui.siguiendo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.LocalRestauradorFoco
import dev.purpura.tv.ui.comun.RegistrarFilaFoco
import dev.purpura.tv.ui.comun.RellenoTarjeta
import dev.purpura.tv.ui.comun.separacionRejilla
import dev.purpura.tv.ui.comun.tarjetaEnRejilla
import dev.purpura.tv.ui.theme.TextoSecundario

/** Todas las rejillas de Siguiendo se registran con este orden: va después del botón Mosaico. */
private const val ORDEN_REJILLA = 1

/** El ancho de la miniatura de una tarjeta de [anchoTarjeta]: sin el relleno que sobresale a cada lado. */
internal fun anchoMiniatura(anchoTarjeta: Dp): Dp = anchoTarjeta - RellenoTarjeta * 2

/**
 * Rejilla perezosa de tarjetas con clave estable, foco que vuelve a la última tarjeta usada y,
 * si hay más por pedir, «cargar más» al llegar el foco a la última fila.
 *
 * @param conRelleno las tarjetas usan `TarjetaTwitch` (miniatura con relleno que sobresale por los
 *   lados): el hueco entre columnas es `separacionRejilla`. Si no, es `separacionTarjetas`.
 * @param tarjeta pinta el elemento y aplica el `Modifier` que recibe a su raíz: por ahí llega el foco.
 */
@Composable
internal fun <T> RejillaSiguiendo(
    elementos: List<T>,
    clave: (T) -> String,
    idFila: String,
    memoria: MemoriaFoco,
    focoInicial: FocusRequester,
    estado: LazyGridState,
    anchoTarjeta: Dp,
    modifier: Modifier = Modifier,
    conRelleno: Boolean = true,
    hayMas: Boolean = false,
    cargandoMas: Boolean = false,
    onCargarMas: () -> Unit = {},
    tarjeta: @Composable (elemento: T, modifier: Modifier) -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val restaurador = LocalRestauradorFoco.current
    val focos = memoria.focos(idFila)
    val claves = remember(elementos) { elementos.map(clave) }
    RegistrarFilaFoco(
        fila = idFila,
        orden = ORDEN_REJILLA,
        claves = claves,
        foco = { focos[it] },
    )
    SideEffect {
        memoria.primera = claves.firstOrNull()?.let { UltimaTarjeta(idFila, it) }
    }
    ConservarPosicionAlReordenar(estado, claves)

    val separacion = if (conRelleno) dimensiones.separacionRejilla else dimensiones.separacionTarjetas
    val miniatura = if (conRelleno) anchoMiniatura(anchoTarjeta) else anchoTarjeta
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val anchoInterior = (maxWidth.value - dimensiones.margenHorizontal.value * 2f).coerceAtLeast(0f)
        val columnas = remember(anchoInterior, miniatura, separacion) {
            columnasRejilla(anchoInterior, miniatura.value, separacion.value)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columnas),
            state = estado,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = dimensiones.margenHorizontal,
                end = dimensiones.margenHorizontal,
                top = 12.dp,
                bottom = dimensiones.margenVertical,
            ),
            horizontalArrangement = Arrangement.spacedBy(separacion),
            verticalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
        ) {
            itemsIndexed(
                items = elementos,
                key = { _, elemento -> clave(elemento) },
                contentType = { _, _ -> "tarjeta" },
            ) { indice, elemento ->
                val claveElemento = clave(elemento)
                val focoTarjeta = remember(claveElemento, indice == 0, focoInicial) {
                    if (indice == 0) focoInicial else FocusRequester()
                }
                DisposableEffect(claveElemento, focoTarjeta) {
                    focos[claveElemento] = focoTarjeta
                    onDispose { if (focos[claveElemento] === focoTarjeta) focos.remove(claveElemento) }
                }
                Box(
                    modifier = Modifier.onFocusChanged { estadoFoco ->
                        if (!estadoFoco.hasFocus) return@onFocusChanged
                        memoria.recordar(idFila, claveElemento)
                        restaurador?.recordar(idFila, claveElemento, indice)
                        if (debeCargarMas(indice, elementos.size, columnas, hayMas, cargandoMas)) onCargarMas()
                    },
                ) {
                    tarjeta(
                        elemento,
                        (if (conRelleno) Modifier.tarjetaEnRejilla() else Modifier).focusRequester(focoTarjeta),
                    )
                }
            }

            if (cargandoMas) {
                item(
                    key = "siguiendo_cargando_mas",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "cargando_mas",
                ) {
                    CargandoMas()
                }
            }
        }
    }
}

@Composable
private fun CargandoMas() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val texto = stringResource(R.string.siguiendo_cargando_mas)
        IndicadorCarga(descripcion = texto, tamano = 28.dp)
        Text(text = texto, color = TextoSecundario, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Cuando cambian las tarjetas (se reordenan por espectadores o llegan más), la rejilla se queda donde
 * estaba en vez de seguir a la tarjeta que era la primera.
 */
@Composable
private fun ConservarPosicionAlReordenar(estado: LazyGridState, claves: List<String>) {
    val anteriores = remember(estado) { arrayOf(claves) }
    SideEffect {
        if (anteriores[0] != claves) {
            estado.requestScrollToItem(
                index = estado.firstVisibleItemIndex,
                scrollOffset = estado.firstVisibleItemScrollOffset,
            )
        }
        anteriores[0] = claves
    }
}
