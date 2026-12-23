package dev.purpura.tv.ui.buscar

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.CanalBusqueda
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.ui.comun.EstadoConAccion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.LocalRestauradorFoco
import dev.purpura.tv.ui.comun.RegistrarFilaFoco
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.explorar.TarjetaCategoria
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private const val FILA_RECIENTES_BUSQUEDA = "buscar_recientes"
private const val FILA_CANALES_BUSQUEDA = "buscar_canales"
private const val FILA_CATEGORIAS_BUSQUEDA = "buscar_categorias"

/** Fotogramas que se dan a la primera tarjeta para estar lista y aceptar el foco. */
private const val INTENTOS_FOCO_RESULTADOS = 5

private val FondoChipReciente = Color(0xFF191922)

@Composable
fun PantallaBuscar(
    viewModel: BuscarViewModel,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    onClickCanalEnVivo: (CanalBusqueda) -> Unit = {},
    onAbrirPaginaCanal: (CanalBusqueda) -> Unit = {},
    onClickCategoria: (Categoria) -> Unit = {},
    onIrAAjustes: () -> Unit = {},
) {
    val estado by viewModel.estado.collectAsState()
    val consulta by viewModel.consulta.collectAsState()
    val recientes by viewModel.recientes.collectAsState()

    PantallaBuscar(
        estado = estado,
        consulta = consulta,
        recientes = recientes,
        modifier = modifier,
        focoInicial = focoInicial,
        focoEnMenu = focoEnMenu,
        onCambioConsulta = { texto ->
            // Una reciente o «Limpiar» ya la cambiaron: repetirla reiniciaría la búsqueda.
            if (texto != viewModel.consulta.value) viewModel.actualizarConsulta(texto)
        },
        onBuscarAhora = viewModel::buscarAhora,
        onLimpiarConsulta = viewModel::limpiarConsulta,
        onSeleccionarReciente = viewModel::seleccionarReciente,
        onReintentar = viewModel::reintentar,
        onClickCanalEnVivo = onClickCanalEnVivo,
        onAbrirPaginaCanal = onAbrirPaginaCanal,
        onClickCategoria = onClickCategoria,
        onIrAAjustes = onIrAAjustes,
    )
}

@Composable
fun PantallaBuscar(
    estado: EstadoBusqueda,
    consulta: String,
    recientes: List<String>,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    onCambioConsulta: (String) -> Unit = {},
    onBuscarAhora: () -> Unit = {},
    onLimpiarConsulta: () -> Unit = {},
    onSeleccionarReciente: (String) -> Unit = {},
    onReintentar: () -> Unit = {},
    onClickCanalEnVivo: (CanalBusqueda) -> Unit = {},
    onAbrirPaginaCanal: (CanalBusqueda) -> Unit = {},
    onClickCategoria: (Categoria) -> Unit = {},
    onIrAAjustes: () -> Unit = {},
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focoPrimeraFila = remember { FocusRequester() }
    var focoEnPantalla by remember { mutableStateOf(false) }
    val campo = remember { TextFieldState(consulta) }
    var busquedaPedida by remember { mutableStateOf<BusquedaPedida?>(null) }

    val alCambiarConsulta by rememberUpdatedState(onCambioConsulta)
    LaunchedEffect(campo) {
        snapshotFlow { campo.text.toString() }.collect { texto ->
            if (texto != busquedaPedida?.consulta) busquedaPedida = null
            alCambiarConsulta(texto)
        }
    }

    LaunchedEffect(estado, busquedaPedida) {
        val pedida = busquedaPedida
        when (decidirFocoBusqueda(estado, pedida)) {
            DestinoFocoBusqueda.ESPERAR ->
                if (estado == EstadoBusqueda.Cargando) busquedaPedida = pedida?.copy(estadoPrevio = null)

            DestinoFocoBusqueda.PRIMERA_FILA -> {
                var intentos = 0
                do {
                    withFrameNanos { }
                    // La persona se ha movido mientras tanto: el foco es suyo.
                    if (busquedaPedida == null) return@LaunchedEffect
                    intentos++
                    val enfocado = runCatching { focoPrimeraFila.requestFocus() }.getOrDefault(false)
                } while (!enfocado && intentos < INTENTOS_FOCO_RESULTADOS)
                busquedaPedida = null
            }

            DestinoFocoBusqueda.NO_MOVER -> busquedaPedida = null
        }
    }

    val claveEstado = when (estado) {
        EstadoBusqueda.Inicial -> if (recientes.isEmpty()) "inicial_vacio" else "inicial_recientes"
        EstadoBusqueda.Cargando -> "cargando"
        EstadoBusqueda.SinSesion -> "sin_sesion"
        EstadoBusqueda.SesionCaducada -> "sesion_caducada"
        is EstadoBusqueda.Error -> "error"
        EstadoBusqueda.SinResultados -> "sin_resultados"
        is EstadoBusqueda.Resultados -> "resultados_${estado.canales.isNotEmpty()}_${estado.categorias.isNotEmpty()}"
    }

    val focoEnMenuAlCambiarEstado = remember(claveEstado) {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    var claveAnterior by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(claveEstado) {
        val previa = claveAnterior
        claveAnterior = claveEstado
        if (previa != null && previa != claveEstado && !focoEnMenuAlCambiarEstado) {
            withFrameNanos { }
            if (!focoEnPantalla) {
                if (!runCatching { focoInicial.requestFocus() }.getOrDefault(false)) {
                    withFrameNanos { }
                    runCatching { focoInicial.requestFocus() }
                }
            }
        }
    }

    when (estado) {
        EstadoBusqueda.SinSesion -> {
            EstadoConAccion(
                iconoRes = R.drawable.ic_nav_buscar,
                titulo = stringResource(R.string.buscar_sin_sesion_titulo),
                descripcion = stringResource(R.string.buscar_sin_sesion_descripcion),
                textoBoton = stringResource(R.string.estado_iniciar_sesion),
                focoBoton = focoInicial,
                onClickBoton = onIrAAjustes,
                modifier = modifier.onFocusChanged { focoEnPantalla = it.hasFocus },
            )
            return
        }

        EstadoBusqueda.SesionCaducada -> {
            EstadoConAccion(
                iconoRes = R.drawable.ic_estado_aviso,
                titulo = stringResource(R.string.estado_sesion_caducada_titulo),
                descripcion = stringResource(R.string.estado_sesion_caducada_descripcion),
                textoBoton = stringResource(R.string.estado_iniciar_sesion),
                focoBoton = focoInicial,
                onClickBoton = onIrAAjustes,
                modifier = modifier.onFocusChanged { focoEnPantalla = it.hasFocus },
            )
            return
        }

        else -> Unit
    }

    val tieneFilaInferior = when (estado) {
        EstadoBusqueda.Inicial -> recientes.isNotEmpty()
        is EstadoBusqueda.Error -> true
        is EstadoBusqueda.Resultados -> estado.canales.isNotEmpty() || estado.categorias.isNotEmpty()
        EstadoBusqueda.Cargando,
        EstadoBusqueda.SinResultados,
        EstadoBusqueda.SinSesion,
        EstadoBusqueda.SesionCaducada,
        -> false
    }

    val margenSuperior = (dimensiones.margenVertical * 0.65f).coerceAtLeast(12.dp)
    val espaciadoCompacto = (dimensiones.espaciadoSecciones * 0.6f).coerceAtLeast(8.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FondoOled)
            .onFocusChanged { focoEnPantalla = it.hasFocus },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(espaciadoCompacto),
        ) {
            BarraBusqueda(
                campo = campo,
                consulta = consulta,
                focoCampo = focoInicial,
                focoPrimeraFila = focoPrimeraFila,
                tieneFilaInferior = tieneFilaInferior,
                onBuscarAhora = {
                    val texto = campo.text.toString()
                    busquedaPedida = BusquedaPedida(consulta = texto, estadoPrevio = estado)
                    onCambioConsulta(texto)
                    onBuscarAhora()
                },
                onLimpiarConsulta = onLimpiarConsulta,
                onDejarDeEsperar = { busquedaPedida = null },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = dimensiones.margenHorizontal,
                        end = dimensiones.margenHorizontal,
                        top = margenSuperior,
                    ),
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when (estado) {
                    EstadoBusqueda.Inicial -> ContenidoInicialBuscar(
                        recientes = recientes,
                        focoPrimeraFila = focoPrimeraFila,
                        onSeleccionarReciente = { termino ->
                            campo.setTextAndPlaceCursorAtEnd(termino)
                            runCatching { focoInicial.requestFocus() }
                            busquedaPedida = BusquedaPedida(consulta = termino, estadoPrevio = estado)
                            onSeleccionarReciente(termino)
                        },
                    )

                    EstadoBusqueda.Cargando -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        IndicadorCargaBuscar(descripcion = stringResource(R.string.buscar_cargando))
                    }

                    is EstadoBusqueda.Error -> EstadoConAccion(
                        iconoRes = R.drawable.ic_estado_aviso,
                        titulo = estado.mensaje,
                        textoBoton = stringResource(R.string.buscar_reintentar),
                        focoBoton = focoPrimeraFila,
                        onClickBoton = onReintentar,
                        modificadorBoton = Modifier.focusProperties { up = focoInicial },
                    )

                    EstadoBusqueda.SinResultados -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = dimensiones.margenHorizontal),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.buscar_sin_resultados),
                            style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
                            color = TextoSecundario,
                            textAlign = TextAlign.Center,
                        )
                    }

                    is EstadoBusqueda.Resultados -> ContenidoResultadosBuscar(
                        canales = estado.canales,
                        categorias = estado.categorias,
                        focoPrimeraFila = focoPrimeraFila,
                        onClickCanal = { canal ->
                            when (decidirAccionCanalBusqueda(enVivo = canal.enVivo, esPulsacionLarga = false)) {
                                AccionTarjetaCanal.ABRIR_DIRECTO -> onClickCanalEnVivo(canal)
                                AccionTarjetaCanal.ABRIR_PAGINA_CANAL -> onAbrirPaginaCanal(canal)
                            }
                        },
                        onMantenerCanal = { canal ->
                            when (decidirAccionCanalBusqueda(enVivo = canal.enVivo, esPulsacionLarga = true)) {
                                AccionTarjetaCanal.ABRIR_DIRECTO -> onClickCanalEnVivo(canal)
                                AccionTarjetaCanal.ABRIR_PAGINA_CANAL -> onAbrirPaginaCanal(canal)
                            }
                        },
                        onClickCategoria = onClickCategoria,
                    )

                    EstadoBusqueda.SinSesion,
                    EstadoBusqueda.SesionCaducada,
                    -> Unit
                }
            }
        }
    }
}

@Composable
private fun ContenidoInicialBuscar(
    recientes: List<String>,
    focoPrimeraFila: FocusRequester,
    onSeleccionarReciente: (String) -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    if (recientes.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = dimensiones.margenHorizontal),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.buscar_sugerencia_inicial),
                style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
                color = TextoSecundario,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val formaChip = RoundedCornerShape(20.dp)
    val focosChips = remember(recientes) { mutableMapOf<String, FocusRequester>() }
    var ultimoChipEnfocado by remember(recientes) { mutableStateOf(recientes.first()) }
    val restaurador = LocalRestauradorFoco.current
    RegistrarFilaFoco(
        fila = FILA_RECIENTES_BUSQUEDA,
        orden = 1,
        claves = recientes,
        foco = { termino -> focosChips[termino] },
    )

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.buscar_recientes),
            color = TextoClaro,
            fontSize = (20f * dimensiones.escalaTitulos).sp,
            lineHeight = (26f * dimensiones.escalaTitulos).sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = dimensiones.margenHorizontal),
        )

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties {
                    onEnter = {
                        val destino = focosChips[ultimoChipEnfocado]
                            ?: focosChips[recientes.first()]
                            ?: focosChips.values.firstOrNull()
                        destino?.requestFocus()
                    }
                }
                .focusGroup(),
            contentPadding = PaddingValues(horizontal = dimensiones.margenHorizontal, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(
                items = recientes,
                key = { _, termino -> termino.lowercase() },
            ) { indice, termino ->
                val focoChip = remember(termino, indice == 0, focoPrimeraFila) {
                    if (indice == 0) focoPrimeraFila else FocusRequester()
                }
                DisposableEffect(termino, focoChip) {
                    focosChips[termino] = focoChip
                    onDispose {
                        if (focosChips[termino] === focoChip) {
                            focosChips.remove(termino)
                        }
                    }
                }
                Box(
                    modifier = Modifier.onFocusChanged { estadoFoco ->
                        if (estadoFoco.hasFocus) {
                            ultimoChipEnfocado = termino
                            restaurador?.recordar(FILA_RECIENTES_BUSQUEDA, termino, indice)
                        }
                    },
                ) {
                    Surface(
                        onClick = { onSeleccionarReciente(termino) },
                        modifier = Modifier.focusRequester(focoChip),
                        shape = ClickableSurfaceDefaults.shape(shape = formaChip),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = FondoChipReciente,
                            contentColor = TextoClaro,
                            focusedContainerColor = AcentoPurpura,
                            focusedContentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = Border(
                                border = BorderStroke(2.dp, Color.White),
                                shape = formaChip,
                            ),
                        ),
                    ) {
                        Text(
                            text = termino,
                            fontSize = (15f * dimensiones.escalaTitulos).sp,
                            lineHeight = (20f * dimensiones.escalaTitulos).sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContenidoResultadosBuscar(
    canales: List<CanalBusqueda>,
    categorias: List<Categoria>,
    focoPrimeraFila: FocusRequester,
    onClickCanal: (CanalBusqueda) -> Unit,
    onMantenerCanal: (CanalBusqueda) -> Unit,
    onClickCategoria: (Categoria) -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focoCategorias = remember { FocusRequester() }
    val espaciadoFilas = (dimensiones.espaciadoSecciones * 0.6f).coerceAtLeast(8.dp)
    val margenInferior = (dimensiones.margenVertical * 0.65f).coerceAtLeast(12.dp)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = margenInferior),
        verticalArrangement = Arrangement.spacedBy(espaciadoFilas),
    ) {
        if (canales.isNotEmpty()) {
            item(key = "seccion_canales", contentType = "canales") {
                FilaCanalesBusqueda(
                    canales = canales,
                    focoPrimeraTarjeta = focoPrimeraFila,
                    onClickCanal = onClickCanal,
                    onMantenerCanal = onMantenerCanal,
                )
            }
        }

        if (categorias.isNotEmpty()) {
            item(key = "seccion_categorias", contentType = "categorias") {
                FilaCategoriasBusqueda(
                    categorias = categorias,
                    focoPrimeraTarjeta = if (canales.isEmpty()) focoPrimeraFila else focoCategorias,
                    onClickCategoria = onClickCategoria,
                )
            }
        }
    }
}

@Composable
private fun FilaCanalesBusqueda(
    canales: List<CanalBusqueda>,
    focoPrimeraTarjeta: FocusRequester,
    onClickCanal: (CanalBusqueda) -> Unit,
    onMantenerCanal: (CanalBusqueda) -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val estadoLista = rememberLazyListState()
    val focosActivos = remember(canales) { mutableMapOf<String, FocusRequester>() }
    var ultimoIdEnfocado by remember(canales) { mutableStateOf(canales.first().id) }
    val restaurador = LocalRestauradorFoco.current
    val clavesCanales = remember(canales) { canales.map { it.id } }
    RegistrarFilaFoco(
        fila = FILA_CANALES_BUSQUEDA,
        orden = 1,
        claves = clavesCanales,
        foco = { id -> focosActivos[id] },
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.buscar_seccion_canales),
            color = TextoClaro,
            fontSize = (20f * dimensiones.escalaTitulos).sp,
            lineHeight = (24f * dimensiones.escalaTitulos).sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = dimensiones.margenHorizontal),
        )

        LazyRow(
            state = estadoLista,
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties {
                    onEnter = {
                        val destino = focosActivos[ultimoIdEnfocado]
                            ?: focosActivos[canales.first().id]
                            ?: focosActivos.values.firstOrNull()
                        destino?.requestFocus()
                    }
                }
                .focusGroup(),
            contentPadding = PaddingValues(horizontal = dimensiones.margenHorizontal, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
        ) {
            itemsIndexed(
                items = canales,
                key = { _, canal -> canal.id },
            ) { indice, canal ->
                val focoTarjeta = remember(canal.id, indice == 0, focoPrimeraTarjeta) {
                    if (indice == 0) focoPrimeraTarjeta else FocusRequester()
                }
                DisposableEffect(canal.id, focoTarjeta) {
                    focosActivos[canal.id] = focoTarjeta
                    onDispose {
                        if (focosActivos[canal.id] === focoTarjeta) {
                            focosActivos.remove(canal.id)
                        }
                    }
                }
                Box(
                    modifier = Modifier.onFocusChanged { estadoFoco ->
                        if (estadoFoco.hasFocus) {
                            ultimoIdEnfocado = canal.id
                            restaurador?.recordar(FILA_CANALES_BUSQUEDA, canal.id, indice)
                        }
                    },
                ) {
                    TarjetaCanal(
                        canal = canal,
                        onClick = { onClickCanal(canal) },
                        onMantenerOk = { onMantenerCanal(canal) },
                        modifier = Modifier.focusRequester(focoTarjeta),
                    )
                }
            }
        }
    }
}

@Composable
private fun FilaCategoriasBusqueda(
    categorias: List<Categoria>,
    focoPrimeraTarjeta: FocusRequester,
    onClickCategoria: (Categoria) -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val anchoCategoria = dimensiones.anchoCategoriaBusqueda
    val focosActivos = remember(categorias) { mutableMapOf<String, FocusRequester>() }
    var ultimoIdEnfocado by remember(categorias) { mutableStateOf(categorias.first().id) }
    val restaurador = LocalRestauradorFoco.current
    val clavesCategorias = remember(categorias) { categorias.map { it.id } }
    RegistrarFilaFoco(
        fila = FILA_CATEGORIAS_BUSQUEDA,
        orden = 2,
        claves = clavesCategorias,
        foco = { id -> focosActivos[id] },
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.buscar_seccion_categorias),
            color = TextoClaro,
            fontSize = (20f * dimensiones.escalaTitulos).sp,
            lineHeight = (24f * dimensiones.escalaTitulos).sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = dimensiones.margenHorizontal),
        )

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties {
                    onEnter = {
                        val destino = focosActivos[ultimoIdEnfocado]
                            ?: focosActivos[categorias.first().id]
                            ?: focosActivos.values.firstOrNull()
                        destino?.requestFocus()
                    }
                }
                .focusGroup(),
            contentPadding = PaddingValues(
                start = dimensiones.margenHorizontal,
                end = dimensiones.margenHorizontal,
                top = 6.dp,
                bottom = 8.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
        ) {
            itemsIndexed(
                items = categorias,
                key = { _, categoria -> categoria.id },
            ) { indice, categoria ->
                val focoTarjeta = remember(categoria.id, indice == 0, focoPrimeraTarjeta) {
                    if (indice == 0) focoPrimeraTarjeta else FocusRequester()
                }
                DisposableEffect(categoria.id, focoTarjeta) {
                    focosActivos[categoria.id] = focoTarjeta
                    onDispose {
                        if (focosActivos[categoria.id] === focoTarjeta) {
                            focosActivos.remove(categoria.id)
                        }
                    }
                }
                Box(
                    modifier = Modifier.onFocusChanged { estadoFoco ->
                        if (estadoFoco.hasFocus) {
                            ultimoIdEnfocado = categoria.id
                            restaurador?.recordar(FILA_CATEGORIAS_BUSQUEDA, categoria.id, indice)
                        }
                    },
                ) {
                    TarjetaCategoria(
                        categoria = categoria,
                        onClick = { onClickCategoria(categoria) },
                        modifier = Modifier
                            .width(anchoCategoria)
                            .focusRequester(focoTarjeta),
                    )
                }
            }
        }
    }
}

@Composable
private fun IndicadorCargaBuscar(
    descripcion: String,
    modifier: Modifier = Modifier,
    tamano: Dp = 44.dp,
) {
    val transicion = rememberInfiniteTransition(label = "carga_buscar")
    val angulo by transicion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_000, easing = LinearEasing),
        ),
        label = "angulo_carga_buscar",
    )
    val colorPista = SuperficieOscura
    val colorAcento = AcentoPurpura
    Canvas(
        modifier = modifier
            .size(tamano)
            .semantics { contentDescription = descripcion },
    ) {
        val grosor = 4.dp.toPx()
        drawArc(
            color = colorPista,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
        drawArc(
            color = colorAcento,
            startAngle = angulo,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
    }
}
