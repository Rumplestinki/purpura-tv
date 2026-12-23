package dev.purpura.tv.ui.explorar

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.comun.EstadoConAccion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.LocalRestauradorFoco
import dev.purpura.tv.ui.comun.RegistrarFilaFoco
import dev.purpura.tv.ui.comun.TarjetaDirecto
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private const val FILA_DIRECTOS_CATEGORIA = "categoria_directos"

@Composable
fun PantallaCategoria(
    categoria: Categoria,
    viewModel: ExplorarViewModel,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    onClickDirecto: (Directo) -> Unit = {},
    onMantenerDirecto: ((Directo) -> Unit)? = null,
    onIrAAjustes: () -> Unit = {},
) {
    val estado by viewModel.estadoCategoria.collectAsState()

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.alAbrirCategoria()
    }

    PantallaCategoria(
        categoria = categoria,
        estado = estado,
        modifier = modifier,
        focoInicial = focoInicial,
        focoEnMenu = focoEnMenu,
        onClickDirecto = onClickDirecto,
        onMantenerDirecto = onMantenerDirecto,
        onEnfocarDirecto = viewModel::alEnfocarDirecto,
        onCargarMas = viewModel::cargarMasDirectosCategoria,
        onIrAAjustes = onIrAAjustes,
        onReintentar = viewModel::reintentarCategoria,
    )
}

@Composable
fun PantallaCategoria(
    categoria: Categoria,
    estado: EstadoCategoriaDirectos,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    onClickDirecto: (Directo) -> Unit = {},
    onMantenerDirecto: ((Directo) -> Unit)? = null,
    onEnfocarDirecto: (Directo) -> Unit = {},
    onCargarMas: () -> Unit = {},
    onIrAAjustes: () -> Unit = {},
    onReintentar: () -> Unit = {},
) {
    val dimensiones = LocalDimensionesPantalla.current
    val claveEstado = when (estado) {
        EstadoCategoriaDirectos.Cargando -> "cargando"
        EstadoCategoriaDirectos.SinSesion -> "sin_sesion"
        EstadoCategoriaDirectos.SesionCaducada -> "sesion_caducada"
        is EstadoCategoriaDirectos.Error -> "error"
        is EstadoCategoriaDirectos.Listo -> if (estado.directos.isEmpty()) "listo_vacio" else "listo"
    }

    val focoEnMenuAlAbrir = remember(categoria.id) {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    LaunchedEffect(categoria.id) {
        if (!focoEnMenuAlAbrir) {
            withFrameNanos { }
            if (!runCatching { focoInicial.requestFocus() }.getOrDefault(false)) {
                withFrameNanos { }
                runCatching { focoInicial.requestFocus() }
            }
        }
    }

    val focoEnMenuAlCambiarEstado = remember(categoria.id, claveEstado) {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    var claveAnterior by remember(categoria.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(categoria.id, claveEstado) {
        val previa = claveAnterior
        claveAnterior = claveEstado
        val peticion = decidirPeticionFocoAlCambiarEstado(
            claveAnterior = previa,
            claveNueva = claveEstado,
            focoEnMenu = focoEnMenuAlCambiarEstado,
        )
        aplicarPeticionFoco(peticion, focoInicial)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FondoOled),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = dimensiones.margenHorizontal,
                    end = dimensiones.margenHorizontal,
                    top = dimensiones.margenVertical,
                    bottom = 8.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = categoria.nombre,
                color = TextoClaro,
                fontSize = (28f * dimensiones.escalaTitulos).sp,
                lineHeight = (34f * dimensiones.escalaTitulos).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (onMantenerDirecto != null && estado is EstadoCategoriaDirectos.Listo && estado.directos.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.canal_ayuda_mantener_ok),
                    color = TextoSecundario,
                    fontSize = (14f * dimensiones.escalaTitulos).sp,
                    lineHeight = (18f * dimensiones.escalaTitulos).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (estado) {
                EstadoCategoriaDirectos.Cargando -> {
                    val descripcion = stringResource(R.string.explorar_categoria_cargando)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRequester(focoInicial)
                            .focusable(),
                        contentAlignment = Alignment.Center,
                    ) {
                        IndicadorCargaExplorar(descripcion = descripcion)
                    }
                }

                EstadoCategoriaDirectos.SinSesion -> {
                    EstadoConAccion(
                        iconoRes = R.drawable.ic_nav_explorar,
                        titulo = stringResource(R.string.explorar_sin_sesion_titulo),
                        descripcion = stringResource(R.string.explorar_sin_sesion_descripcion),
                        textoBoton = stringResource(R.string.estado_iniciar_sesion),
                        focoBoton = focoInicial,
                        onClickBoton = onIrAAjustes,
                    )
                }

                EstadoCategoriaDirectos.SesionCaducada -> {
                    EstadoConAccion(
                        iconoRes = R.drawable.ic_estado_aviso,
                        titulo = stringResource(R.string.estado_sesion_caducada_titulo),
                        descripcion = stringResource(R.string.estado_sesion_caducada_descripcion),
                        textoBoton = stringResource(R.string.estado_iniciar_sesion),
                        focoBoton = focoInicial,
                        onClickBoton = onIrAAjustes,
                    )
                }

                is EstadoCategoriaDirectos.Error -> {
                    EstadoConAccion(
                        iconoRes = R.drawable.ic_estado_aviso,
                        titulo = estado.mensaje,
                        textoBoton = stringResource(R.string.explorar_reintentar),
                        focoBoton = focoInicial,
                        onClickBoton = onReintentar,
                    )
                }

                is EstadoCategoriaDirectos.Listo -> {
                    ContenidoDirectosCategoria(
                        estado = estado,
                        focoInicial = focoInicial,
                        onClickDirecto = onClickDirecto,
                        onMantenerDirecto = onMantenerDirecto,
                        onEnfocarDirecto = onEnfocarDirecto,
                        onCargarMas = onCargarMas,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContenidoDirectosCategoria(
    estado: EstadoCategoriaDirectos.Listo,
    focoInicial: FocusRequester,
    onClickDirecto: (Directo) -> Unit,
    onMantenerDirecto: ((Directo) -> Unit)?,
    onEnfocarDirecto: (Directo) -> Unit,
    onCargarMas: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current

    if (estado.directos.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focoInicial)
                .focusable()
                .padding(
                    horizontal = dimensiones.margenHorizontal,
                    vertical = dimensiones.margenVertical,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.explorar_categoria_vacio),
                style = MaterialTheme.typography.headlineLarge.escalar(dimensiones.escalaTitulos),
                color = TextoSecundario,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val restaurador = LocalRestauradorFoco.current
    val focosTarjetas = remember { mutableMapOf<String, FocusRequester>() }
    val clavesDirectos = remember(estado.directos) { estado.directos.map { it.login } }
    RegistrarFilaFoco(
        fila = FILA_DIRECTOS_CATEGORIA,
        orden = 0,
        claves = clavesDirectos,
        foco = { login -> focosTarjetas[login] },
    )

    val gridState = rememberLazyGridState()
    ConservarPosicionAlReordenar(gridState, clavesDirectos)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val anchoInteriorDp = (maxWidth.value - dimensiones.margenHorizontal.value * 2f)
            .coerceAtLeast(0f)
        val columnas = remember(anchoInteriorDp, dimensiones.anchoTarjeta, dimensiones.separacionTarjetas) {
            columnasDirectos(
                anchoDisponibleDp = anchoInteriorDp,
                anchoTarjetaDp = dimensiones.anchoTarjeta.value,
                separacionDp = dimensiones.separacionTarjetas.value,
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columnas),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = dimensiones.margenHorizontal,
                end = dimensiones.margenHorizontal,
                top = 12.dp,
                bottom = dimensiones.margenVertical,
            ),
            horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
            verticalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
        ) {
            itemsIndexed(
                items = estado.directos,
                key = { _, directo -> directo.login },
                contentType = { _, _ -> "directo" },
            ) { indice, directo ->
                val focoTarjeta = remember(directo.login, indice == 0, focoInicial) {
                    if (indice == 0) focoInicial else FocusRequester()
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
                    contentAlignment = Alignment.TopStart,
                    modifier = Modifier.onFocusChanged { estadoFoco ->
                        if (estadoFoco.hasFocus) {
                            onEnfocarDirecto(directo)
                            restaurador?.recordar(FILA_DIRECTOS_CATEGORIA, directo.login, indice)
                            val umbralUltimaFila = (estado.directos.size - columnas).coerceAtLeast(0)
                            if (indice >= umbralUltimaFila && estado.hayMasPaginas && !estado.cargandoMas) {
                                onCargarMas()
                            }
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

            if (estado.cargandoMas) {
                item(
                    key = "cargando_mas_directos",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "cargando_mas",
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        IndicadorCargaExplorar(
                            descripcion = stringResource(R.string.explorar_categoria_cargando_mas),
                            tamano = 32.dp,
                        )
                    }
                }
            }
        }
    }
}
