package dev.purpura.tv.ui.explorar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.catalogo.CategoriaCatalogo
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.comun.EsqueletoTarjetaCategoria
import dev.purpura.tv.ui.comun.EsqueletoTarjetaDirecto
import dev.purpura.tv.ui.comun.EstadoConAccion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.LocalRestauradorFoco
import dev.purpura.tv.ui.comun.MAXIMO_ETIQUETAS_TARJETA
import dev.purpura.tv.ui.comun.TarjetaCategoria
import dev.purpura.tv.ui.comun.TarjetaDirecto
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.separacionRejilla
import dev.purpura.tv.ui.comun.tarjetaEnRejilla
import dev.purpura.tv.ui.theme.TextoSecundario

private const val CLAVE_CABECERA = "cabecera"
private const val FILAS_ESQUELETO = 2
private const val FILAS_ANTES_DE_CARGAR_MAS = 2

/** Focos de las tarjetas a la vista. No es estado de Compose. */
internal class FocosTarjetas {
    val activos = HashMap<String, FocusRequester>()
    var algunaConFoco = false
}

/**
 * Arriba del todo, lo que ya se ve entero no mueve la rejilla: al entrar, con el foco en la primera
 * tarjeta, los accesos y las pestañas siguen a la vista.
 */
internal fun sobraDesplazar(arribaDelTodo: Boolean, inicio: Float, tamano: Float, visible: Float): Boolean =
    arribaDelTodo && inicio >= 0f && inicio + tamano <= visible

/** Rejilla con la cabecera como primer elemento. La misma sirve para las dos pestañas y la categoría. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RejillaExplorar(
    columnas: Int,
    gridState: LazyGridState,
    cabecera: @Composable () -> Unit,
    contenido: LazyGridScope.() -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val deSiempre = LocalBringIntoViewSpec.current
    val acercar = remember(gridState, deSiempre) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                if (sobraDesplazar(!gridState.canScrollBackward, offset, size, containerSize)) {
                    0f
                } else {
                    deSiempre.calculateScrollDistance(offset, size, containerSize)
                }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides acercar) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columnas),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
            horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionRejilla),
            verticalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
        ) {
            item(
                key = CLAVE_CABECERA,
                span = { GridItemSpan(maxLineSpan) },
                contentType = CLAVE_CABECERA,
            ) {
                cabecera()
            }
            contenido()
        }
    }
}

/** Con la lista nueva la rejilla vuelve arriba; al volver de una categoría se queda donde estaba. */
@Composable
internal fun VolverArribaAlRecargar(gridState: LazyGridState, lista: Any, cargando: Boolean) {
    val anterior = remember { arrayOf<Any?>(null) }
    LaunchedEffect(lista, cargando) {
        val listaAnterior = anterior[0]
        anterior[0] = lista
        if (listaAnterior != null && (cargando || listaAnterior != lista)) gridState.scrollToItem(0)
    }
}

/** Enfoca una tarjeta aunque esté fuera de pantalla. */
internal suspend fun enfocarTarjeta(
    destino: DestinoFoco,
    gridState: LazyGridState,
    focos: FocosTarjetas,
    focoInicial: FocusRequester,
) {
    withFrameNanos { }
    if (focos.activos[destino.clave] == null) {
        // La cabecera es el elemento 0.
        gridState.scrollToItem(if (destino.indice == 0) 0 else destino.indice + 1)
        withFrameNanos { }
    }
    runCatching { (focos.activos[destino.clave] ?: focoInicial).requestFocus() }
}

/** Lo que cambia entre una lista de categorías y una de canales. */
internal class ModeloLista<T>(
    val fila: String,
    val clave: (T) -> String,
    val descripcionCarga: Int,
    val descripcionCargaMas: Int,
    val textoVacio: Int,
    val esqueleto: @Composable (Modifier) -> Unit,
    val tarjeta: @Composable (T, Modifier) -> Unit,
)

internal class AccionesLista<T>(
    val onEnfocar: (T) -> Unit = {},
    val onCargarMas: () -> Unit = {},
    val onReintentar: () -> Unit = {},
    val onQuitarFiltros: () -> Unit = {},
)

/**
 * Las tarjetas, sus esqueletos, el error o el vacío. [arriba] es el botón de la cabecera al que se
 * sube desde la primera fila; con la cabecera fuera de pantalla decide Compose, que la trae.
 */
internal fun <T> LazyGridScope.elementosLista(
    estado: EstadoLista<T>,
    modelo: ModeloLista<T>,
    acciones: AccionesLista<T>,
    columnas: Int,
    hayFiltros: Boolean,
    focoInicial: FocusRequester,
    focos: FocosTarjetas,
    gridState: LazyGridState,
    arriba: () -> FocusRequester,
) {
    val subir: () -> FocusRequester = {
        Snapshot.withoutReadObservation {
            val cabeceraVisible = gridState.layoutInfo.visibleItemsInfo.any { it.key == CLAVE_CABECERA }
            if (cabeceraVisible) arriba() else FocusRequester.Default
        }
    }
    when (estado) {
        EstadoLista.Cargando -> items(
            count = columnas * FILAS_ESQUELETO,
            key = { "${modelo.fila}_esqueleto_$it" },
            contentType = { "${modelo.fila}_esqueleto" },
        ) { indice ->
            // El primero guarda el foco hasta que lleguen las tarjetas.
            val primero = if (indice == 0) {
                val descripcion = stringResource(modelo.descripcionCarga)
                Modifier
                    .semantics { contentDescription = descripcion }
                    .focusRequester(focoInicial)
                    .focusProperties { up = subir() }
                    .focusable()
            } else {
                Modifier
            }
            modelo.esqueleto(Modifier.tarjetaEnRejilla().then(primero))
        }

        is EstadoLista.Error -> elementoAncho("${modelo.fila}_error") {
            EstadoConAccion(
                iconoRes = R.drawable.ic_estado_aviso,
                titulo = estado.mensaje,
                textoBoton = stringResource(R.string.explorar_reintentar),
                focoBoton = focoInicial,
                onClickBoton = acciones.onReintentar,
                modificadorBoton = Modifier.focusProperties { up = subir() },
            )
        }

        is EstadoLista.Listo -> when {
            estado.elementos.isNotEmpty() ->
                tarjetas(estado, modelo, acciones, columnas, focoInicial, focos, gridState, subir)

            hayFiltros -> elementoAncho("${modelo.fila}_nada") {
                EstadoConAccion(
                    iconoRes = R.drawable.ic_nav_explorar,
                    titulo = stringResource(R.string.explorar_nada_con_filtros),
                    textoBoton = stringResource(R.string.explorar_filtro_quitar),
                    focoBoton = focoInicial,
                    onClickBoton = acciones.onQuitarFiltros,
                    modificadorBoton = Modifier.focusProperties { up = subir() },
                )
            }

            else -> elementoAncho("${modelo.fila}_vacia") {
                val dimensiones = LocalDimensionesPantalla.current
                Text(
                    text = stringResource(modelo.textoVacio),
                    style = MaterialTheme.typography.headlineLarge.escalar(dimensiones.escalaTitulos),
                    color = TextoSecundario,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focoInicial)
                        .focusProperties { up = subir() }
                        .focusable()
                        .padding(vertical = 48.dp),
                )
            }
        }

        // Ocupan toda la pantalla, fuera de la rejilla.
        EstadoLista.SinSesion, EstadoLista.SesionCaducada -> Unit
    }
}

private fun LazyGridScope.elementoAncho(clave: String, contenido: @Composable () -> Unit) {
    item(key = clave, span = { GridItemSpan(maxLineSpan) }, contentType = "aviso") { contenido() }
}

private fun <T> LazyGridScope.tarjetas(
    estado: EstadoLista.Listo<T>,
    modelo: ModeloLista<T>,
    acciones: AccionesLista<T>,
    columnas: Int,
    focoInicial: FocusRequester,
    focos: FocosTarjetas,
    gridState: LazyGridState,
    subir: () -> FocusRequester,
) {
    itemsIndexed(
        items = estado.elementos,
        key = { _, elemento -> "${modelo.fila}_${modelo.clave(elemento)}" },
        contentType = { _, _ -> modelo.fila },
    ) { indice, elemento ->
        val clave = modelo.clave(elemento)
        val restaurador = LocalRestauradorFoco.current
        val foco = remember(clave, indice == 0, focoInicial) {
            if (indice == 0) focoInicial else FocusRequester()
        }
        DisposableEffect(clave, foco) {
            focos.activos[clave] = foco
            onDispose { if (focos.activos[clave] === foco) focos.activos.remove(clave) }
        }
        val saltos = Modifier.focusProperties {
            up = if (indice < columnas) subir() else destinoVertical(gridState, estado, modelo, focos, indiceArriba(indice, columnas))
            down = destinoVertical(gridState, estado, modelo, focos, indiceAbajo(indice, columnas, estado.elementos.size))
        }
        Box(
            modifier = Modifier.onFocusChanged {
                if (!it.hasFocus) return@onFocusChanged
                focos.algunaConFoco = true
                acciones.onEnfocar(elemento)
                restaurador?.recordar(modelo.fila, clave, indice)
                val cercaDelFinal = indice >= estado.elementos.size - columnas * FILAS_ANTES_DE_CARGAR_MAS
                if (cercaDelFinal && estado.hayMasPaginas && !estado.cargandoMas) acciones.onCargarMas()
            },
        ) {
            modelo.tarjeta(elemento, Modifier.tarjetaEnRejilla().focusRequester(foco).then(saltos))
        }
    }

    if (estado.cargandoMas) {
        elementoAncho("${modelo.fila}_cargando_mas") {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                IndicadorCargaExplorar(
                    descripcion = stringResource(modelo.descripcionCargaMas),
                    tamano = 32.dp,
                )
            }
        }
    }
}

/**
 * Foco de la tarjeta [destino] (o [SIN_TARJETA]). Si aún no está pintada y la rejilla se desplaza,
 * cancela la búsqueda: con una flecha mantenida Compose se quedaría con la primera tarjeta que
 * apareciera (otra columna). Con la rejilla quieta decide Compose.
 */
private fun <T> destinoVertical(
    gridState: LazyGridState,
    estado: EstadoLista.Listo<T>,
    modelo: ModeloLista<T>,
    focos: FocosTarjetas,
    destino: Int,
): FocusRequester = Snapshot.withoutReadObservation {
    if (destino == SIN_TARJETA) return@withoutReadObservation FocusRequester.Default
    val visibles = gridState.layoutInfo.visibleItemsInfo
    var enPantalla = false
    for (i in visibles.indices) {
        // La cabecera es el elemento 0.
        if (visibles[i].index == destino + 1) {
            enPantalla = true
            break
        }
    }
    val foco = if (enPantalla) focos.activos[modelo.clave(estado.elementos[destino])] else null
    when {
        foco != null -> foco
        gridState.isScrollInProgress -> FocusRequester.Cancel
        else -> FocusRequester.Default
    }
}

/** [conDatosWeb]: la lista trae espectadores y etiquetas, así que todas las tarjetas les guardan sitio. */
internal fun modeloCategorias(
    conDatosWeb: Boolean,
    onClick: (CategoriaCatalogo) -> Unit,
): ModeloLista<CategoriaCatalogo> = ModeloLista(
    fila = "explorar_categorias",
    clave = CategoriaCatalogo::id,
    descripcionCarga = R.string.explorar_cargando,
    descripcionCargaMas = R.string.explorar_cargando_mas,
    textoVacio = R.string.explorar_vacio,
    esqueleto = { EsqueletoTarjetaCategoria(it, conLinea = conDatosWeb, conEtiquetas = conDatosWeb) },
    tarjeta = { categoria, modifier ->
        TarjetaCategoria(
            categoria = remember(categoria) { categoria.aCategoria() },
            onClick = { onClick(categoria) },
            modifier = modifier,
            linea = textoEspectadoresCorto(categoria.espectadores),
            lineaLeida = textoEspectadores(categoria.espectadores),
            etiquetas = remember(categoria.etiquetas) {
                categoria.etiquetas.take(MAXIMO_ETIQUETAS_TARJETA).map { it.nombre }
            },
            esNueva = categoria.esNueva,
            reservarLinea = conDatosWeb,
            reservarEtiquetas = conDatosWeb,
        )
    },
)

internal fun modeloCanales(
    textoVacio: Int,
    onClick: (Directo) -> Unit,
    onMantener: ((Directo) -> Unit)?,
): ModeloLista<Directo> = ModeloLista(
    fila = "explorar_canales",
    clave = { it.login.lowercase() },
    descripcionCarga = R.string.explorar_canales_cargando,
    descripcionCargaMas = R.string.explorar_canales_cargando_mas,
    textoVacio = textoVacio,
    esqueleto = { EsqueletoTarjetaDirecto(it) },
    tarjeta = { directo, modifier ->
        TarjetaDirecto(
            directo = directo,
            onClick = { onClick(directo) },
            onMantenerOk = onMantener?.let { accion -> { accion(directo) } },
            modifier = modifier,
        )
    },
)
