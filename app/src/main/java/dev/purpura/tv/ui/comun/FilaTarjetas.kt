package dev.purpura.tv.ui.comun

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private const val CLAVE_MOSTRAR_TODO = "fila_mostrar_todo"
private const val PROPORCION_MOSTRAR_TODO = 0.6f

/** Desde dónde se dibuja la fila: primera tarjeta visible y píxeles que lleva desplazada. */
internal data class PosicionFila(val indice: Int, val desplazamiento: Int)

/** Tarjeta con el foco y a cuántos píxeles del inicio de la fila está; `margenMaximo` la deja entera a la vista. */
internal data class TarjetaEnFila(val clave: String, val margen: Int, val margenMaximo: Int)

/**
 * Posición de la fila cuando cambian las tarjetas o su orden. `LazyRow` seguiría a la tarjeta que
 * estaba primera, vaya donde vaya: la fila saltaría con ella o escondería las que la adelantan.
 *
 * - Con el foco en la fila, la tarjeta enfocada se queda en el mismo punto de la pantalla.
 * - Sin foco, o si esa tarjeta ya no está, la fila no se mueve.
 */
internal fun posicionTrasCambio(
    claves: List<String>,
    actual: PosicionFila,
    enfocada: TarjetaEnFila?,
): PosicionFila {
    val indiceEnfocada = enfocada?.let { claves.indexOf(it.clave) } ?: -1
    if (enfocada != null && indiceEnfocada >= 0) {
        val margen = enfocada.margen.coerceIn(0, enfocada.margenMaximo.coerceAtLeast(0))
        return PosicionFila(indiceEnfocada, -margen)
    }
    return actual.copy(indice = actual.indice.coerceIn(0, claves.lastIndex.coerceAtLeast(0)))
}

private fun LazyListState.tarjetaVisible(clave: String): TarjetaEnFila? {
    val info = layoutInfo
    val tarjeta = info.visibleItemsInfo.firstOrNull { it.key == clave } ?: return null
    return TarjetaEnFila(
        clave = clave,
        margen = tarjeta.offset,
        margenMaximo = info.viewportEndOffset - info.afterContentPadding - tarjeta.size,
    )
}

/**
 * Título de una fila en trozos: «Canales de» + «Minecraft» (en morado) + «recomendados». Los espacios
 * entre trozos los pone la fila.
 */
@Immutable
data class TituloFila(
    val antes: String,
    val resaltado: String = "",
    val despues: String = "",
)

internal fun componerTitulo(titulo: TituloFila, colorResaltado: Color): AnnotatedString = buildAnnotatedString {
    fun trozo(texto: String, pintar: (String) -> Unit) {
        val limpio = texto.trim()
        if (limpio.isEmpty()) return
        if (length > 0) append(' ')
        pintar(limpio)
    }
    trozo(titulo.antes) { append(it) }
    trozo(titulo.resaltado) { withStyle(SpanStyle(color = colorResaltado)) { append(it) } }
    trozo(titulo.despues) { append(it) }
}

/**
 * Fila horizontal de tarjetas de cualquier tipo. El foco vuelve a la última tarjeta visitada y, si la
 * lista cambia, la enfocada no se mueve de sitio.
 *
 * @param clave identificador estable y único de cada elemento dentro de la fila.
 * @param idFilaFoco nombre de la fila para `RestauradorFoco`; distinto en cada fila de la pantalla.
 * @param onMostrarTodo si no es `null`, la fila termina en un botón «Mostrar todo».
 * @param tarjeta pinta el elemento y aplica el `Modifier` que recibe a su raíz: por ahí llega el foco.
 */
@Composable
fun <T> FilaTarjetas(
    titulo: TituloFila,
    elementos: List<T>,
    clave: (T) -> String,
    idFilaFoco: String,
    modifier: Modifier = Modifier,
    ordenFilaFoco: Int = 0,
    focoPrimeraTarjeta: FocusRequester = remember { FocusRequester() },
    textoAyuda: String? = null,
    listState: LazyListState = rememberLazyListState(),
    focosTarjetas: MutableMap<String, FocusRequester> = remember { mutableMapOf() },
    onTarjetaEnfocada: (T) -> Unit = {},
    ultimaClaveInicial: String? = null,
    onMostrarTodo: (() -> Unit)? = null,
    tarjeta: @Composable (elemento: T, modifier: Modifier) -> Unit,
) {
    if (elementos.isEmpty()) return

    val dimensiones = LocalDimensionesPantalla.current
    val restaurador = LocalRestauradorFoco.current
    val conMostrarTodo = onMostrarTodo != null
    val claves = remember(elementos, conMostrarTodo) {
        val deElementos = elementos.map(clave)
        if (conMostrarTodo) deElementos + CLAVE_MOSTRAR_TODO else deElementos
    }
    RegistrarFilaFoco(
        fila = idFilaFoco,
        orden = ordenFilaFoco,
        claves = claves,
        foco = { focosTarjetas[it] },
    )
    var ultimaClaveEnfocada by remember { mutableStateOf(ultimaClaveInicial ?: claves.first()) }
    // Sin estado observable: solo se consultan al llegar una lista nueva.
    val filaConFoco = remember { booleanArrayOf(false) }
    val clavesAnteriores = remember { arrayOf(claves) }
    SideEffect {
        if (clavesAnteriores[0] == claves) return@SideEffect
        clavesAnteriores[0] = claves
        val enfocada = if (filaConFoco[0]) listState.tarjetaVisible(ultimaClaveEnfocada) else null
        val posicion = posicionTrasCambio(
            claves = claves,
            actual = PosicionFila(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset),
            enfocada = enfocada,
        )
        listState.requestScrollToItem(posicion.indice, posicion.desplazamiento)
        val indiceEnfocada = enfocada?.let { claves.indexOf(it.clave) } ?: -1
        if (enfocada != null && indiceEnfocada >= 0) {
            restaurador?.recordar(idFilaFoco, enfocada.clave, indiceEnfocada)
        }
    }
    var altoTarjetaPx by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        EncabezadoFila(titulo = titulo, textoAyuda = textoAyuda)

        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { filaConFoco[0] = it.hasFocus }
                .focusProperties {
                    onEnter = {
                        val destino = focosTarjetas[ultimaClaveEnfocada]
                            ?: ultimaClaveInicial?.let { focosTarjetas[it] }
                            ?: focosTarjetas[claves.first()]
                            ?: focosTarjetas.values.firstOrNull()
                        destino?.requestFocus()
                    }
                }
                .focusGroup(),
            // Se descuenta el relleno de la tarjeta para que la miniatura empiece donde el título.
            contentPadding = PaddingValues(
                horizontal = dimensiones.margenHorizontal - RellenoTarjeta,
                vertical = 12.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
        ) {
            itemsIndexed(
                items = elementos,
                key = { _, elemento -> clave(elemento) },
                contentType = { _, _ -> "tarjeta" },
            ) { indice, elemento ->
                val claveElemento = clave(elemento)
                val focoTarjeta = remember(claveElemento, indice == 0, focoPrimeraTarjeta) {
                    if (indice == 0) focoPrimeraTarjeta else FocusRequester()
                }
                RegistrarFocoTarjeta(claveElemento, focoTarjeta, focosTarjetas)
                Box(
                    modifier = Modifier
                        .onFocusChanged { estado ->
                            if (estado.hasFocus) {
                                ultimaClaveEnfocada = claveElemento
                                restaurador?.recordar(idFilaFoco, claveElemento, indice)
                                onTarjetaEnfocada(elemento)
                            }
                        }
                        .then(
                            if (conMostrarTodo) Modifier.onSizeChanged { altoTarjetaPx = it.height } else Modifier,
                        ),
                ) {
                    tarjeta(elemento, Modifier.focusRequester(focoTarjeta))
                }
            }

            if (onMostrarTodo != null) {
                item(key = CLAVE_MOSTRAR_TODO, contentType = "mostrar_todo") {
                    val foco = remember { FocusRequester() }
                    RegistrarFocoTarjeta(CLAVE_MOSTRAR_TODO, foco, focosTarjetas)
                    TarjetaMostrarTodo(
                        onClick = onMostrarTodo,
                        altoPx = { altoTarjetaPx },
                        modifier = Modifier
                            .onFocusChanged { estado ->
                                if (estado.hasFocus) {
                                    ultimaClaveEnfocada = CLAVE_MOSTRAR_TODO
                                    restaurador?.recordar(idFilaFoco, CLAVE_MOSTRAR_TODO, elementos.size)
                                }
                            }
                            .focusRequester(foco),
                    )
                }
            }
        }
    }
}

@Composable
private fun RegistrarFocoTarjeta(
    clave: String,
    foco: FocusRequester,
    focosTarjetas: MutableMap<String, FocusRequester>,
) {
    DisposableEffect(clave, foco) {
        focosTarjetas[clave] = foco
        onDispose {
            if (focosTarjetas[clave] === foco) focosTarjetas.remove(clave)
        }
    }
}

@Composable
private fun EncabezadoFila(titulo: TituloFila, textoAyuda: String?) {
    val dimensiones = LocalDimensionesPantalla.current
    val colorResaltado = AcentoPurpuraClaro
    val texto = remember(titulo, colorResaltado) { componerTitulo(titulo, colorResaltado) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimensiones.margenHorizontal),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = texto,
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
}

/** [altoPx] es el alto de las tarjetas vecinas; se lee al medir, sin recomponer la fila. */
@Composable
private fun TarjetaMostrarTodo(
    onClick: () -> Unit,
    altoPx: () -> Int,
    modifier: Modifier = Modifier,
) {
    TarjetaTwitch(
        onClick = onClick,
        ancho = LocalDimensionesPantalla.current.anchoTarjeta * PROPORCION_MOSTRAR_TODO,
        modifier = modifier.layout { medible, restricciones ->
            val alto = altoPx()
            val pieza = medible.measure(
                if (alto > 0) restricciones.copy(minHeight = alto, maxHeight = alto) else restricciones,
            )
            layout(pieza.width, pieza.height) { pieza.place(0, 0) }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(SuperficieOscura, FormaMiniatura)
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_mostrar_todo),
                contentDescription = null,
                tint = AcentoPurpuraClaro,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = stringResource(R.string.fila_mostrar_todo),
                color = AcentoPurpuraClaro,
                style = rememberEstilosTarjeta().titulo,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 1200, heightDp = 400)
@Composable
private fun PreviewFilaTarjetas() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            FilaTarjetas(
                titulo = TituloFila("Canales de", "Minecraft", "recomendados"),
                elementos = listOf("Just Chatting", "Un nombre larguísimo que no cabe", "雑談・ゲーム"),
                clave = { it },
                idFilaFoco = "vista_previa",
                onMostrarTodo = {},
            ) { nombre, modificador ->
                TarjetaCategoria(
                    categoria = Categoria(id = nombre, nombre = nombre, caratulaUrl = null),
                    onClick = {},
                    modifier = modificador,
                )
            }
        }
    }
}
