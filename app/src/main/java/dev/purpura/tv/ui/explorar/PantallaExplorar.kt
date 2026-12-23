package dev.purpura.tv.ui.explorar

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.ui.comun.EstadoConAccion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.LocalRestauradorFoco
import dev.purpura.tv.ui.comun.RegistrarFilaFoco
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val FondoTarjetaCategoria = Color(0xFF0A0A0D)
private const val FILA_CATEGORIAS = "explorar_categorias"

@Composable
fun PantallaExplorar(
    viewModel: ExplorarViewModel,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    gridState: LazyGridState = rememberLazyGridState(),
    onClickCategoria: (Categoria) -> Unit = {},
    onIrAAjustes: () -> Unit = {},
) {
    val estado by viewModel.estado.collectAsState()
    val idCategoriaParaRestaurarFoco by viewModel.idCategoriaParaRestaurarFoco.collectAsState()

    // También llega al entrar en la pantalla, no solo al volver a la app.
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.alAbrirPantalla()
    }

    PantallaExplorar(
        estado = estado,
        modifier = modifier,
        focoInicial = focoInicial,
        focoEnMenu = focoEnMenu,
        gridState = gridState,
        idCategoriaParaRestaurarFoco = idCategoriaParaRestaurarFoco,
        onFocoRestaurado = viewModel::consumirRestauracionFoco,
        onClickCategoria = onClickCategoria,
        onEnfocarCategoria = viewModel::alEnfocarCategoria,
        onCargarMas = viewModel::cargarMasCategorias,
        onIrAAjustes = onIrAAjustes,
        onReintentar = viewModel::reintentarCategorias,
    )
}

@Composable
fun PantallaExplorar(
    estado: EstadoExplorar,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    gridState: LazyGridState = rememberLazyGridState(),
    idCategoriaParaRestaurarFoco: String? = null,
    onFocoRestaurado: () -> Unit = {},
    onClickCategoria: (Categoria) -> Unit = {},
    onEnfocarCategoria: (Categoria) -> Unit = {},
    onCargarMas: () -> Unit = {},
    onIrAAjustes: () -> Unit = {},
    onReintentar: () -> Unit = {},
) {
    val claveEstado = when (estado) {
        EstadoExplorar.Cargando -> "cargando"
        EstadoExplorar.SinSesion -> "sin_sesion"
        EstadoExplorar.SesionCaducada -> "sesion_caducada"
        is EstadoExplorar.Error -> "error"
        is EstadoExplorar.Listo -> if (estado.categorias.isEmpty()) "listo_vacio" else "listo"
    }

    val focoEnMenuAlCambiarEstado = remember(claveEstado) {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    var claveAnterior by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(claveEstado) {
        val previa = claveAnterior
        claveAnterior = claveEstado
        val peticion = decidirPeticionFocoAlCambiarEstado(
            claveAnterior = previa,
            claveNueva = claveEstado,
            focoEnMenu = focoEnMenuAlCambiarEstado,
            restaurandoFoco = idCategoriaParaRestaurarFoco != null,
        )
        aplicarPeticionFoco(peticion, focoInicial)
    }

    when (estado) {
        EstadoExplorar.Cargando -> {
            val descripcion = stringResource(R.string.explorar_cargando)
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(FondoOled)
                    .focusRequester(focoInicial)
                    .focusable(),
                contentAlignment = Alignment.Center,
            ) {
                IndicadorCargaExplorar(descripcion = descripcion)
            }
        }

        EstadoExplorar.SinSesion -> {
            EstadoConAccion(
                iconoRes = R.drawable.ic_nav_explorar,
                titulo = stringResource(R.string.explorar_sin_sesion_titulo),
                descripcion = stringResource(R.string.explorar_sin_sesion_descripcion),
                textoBoton = stringResource(R.string.estado_iniciar_sesion),
                focoBoton = focoInicial,
                onClickBoton = onIrAAjustes,
                modifier = modifier,
            )
        }

        EstadoExplorar.SesionCaducada -> {
            EstadoConAccion(
                iconoRes = R.drawable.ic_estado_aviso,
                titulo = stringResource(R.string.estado_sesion_caducada_titulo),
                descripcion = stringResource(R.string.estado_sesion_caducada_descripcion),
                textoBoton = stringResource(R.string.estado_iniciar_sesion),
                focoBoton = focoInicial,
                onClickBoton = onIrAAjustes,
                modifier = modifier,
            )
        }

        is EstadoExplorar.Error -> {
            EstadoConAccion(
                iconoRes = R.drawable.ic_estado_aviso,
                titulo = estado.mensaje,
                textoBoton = stringResource(R.string.explorar_reintentar),
                focoBoton = focoInicial,
                onClickBoton = onReintentar,
                modifier = modifier,
            )
        }

        is EstadoExplorar.Listo -> {
            ContenidoExplorar(
                estado = estado,
                focoInicial = focoInicial,
                focoEnMenu = focoEnMenu,
                gridState = gridState,
                idCategoriaParaRestaurarFoco = idCategoriaParaRestaurarFoco,
                onFocoRestaurado = onFocoRestaurado,
                onClickCategoria = onClickCategoria,
                onEnfocarCategoria = onEnfocarCategoria,
                onCargarMas = onCargarMas,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun ContenidoExplorar(
    estado: EstadoExplorar.Listo,
    focoInicial: FocusRequester,
    focoEnMenu: () -> Boolean,
    gridState: LazyGridState,
    idCategoriaParaRestaurarFoco: String?,
    onFocoRestaurado: () -> Unit,
    onClickCategoria: (Categoria) -> Unit,
    onEnfocarCategoria: (Categoria) -> Unit,
    onCargarMas: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current

    if (estado.categorias.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(FondoOled)
                .focusRequester(focoInicial)
                .focusable()
                .padding(
                    horizontal = dimensiones.margenHorizontal,
                    vertical = dimensiones.margenVertical,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.explorar_vacio),
                style = MaterialTheme.typography.headlineLarge.escalar(dimensiones.escalaTitulos),
                color = TextoSecundario,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val focosActivos = remember { mutableMapOf<String, FocusRequester>() }
    var algunaTarjetaConFoco by remember { mutableStateOf(false) }
    val restaurador = LocalRestauradorFoco.current
    val clavesCategorias = remember(estado.categorias) { estado.categorias.map { it.id } }
    RegistrarFilaFoco(
        fila = FILA_CATEGORIAS,
        orden = 0,
        claves = clavesCategorias,
        foco = { id -> focosActivos[id] },
    )

    ConservarPosicionAlReordenar(gridState, clavesCategorias)

    val focoEnMenuAlRestaurar = remember(idCategoriaParaRestaurarFoco) {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    LaunchedEffect(idCategoriaParaRestaurarFoco) {
        val idObjetivo = idCategoriaParaRestaurarFoco ?: return@LaunchedEffect
        val destinoFoco = resolverDestinoFocoCategoria(estado.categorias, idObjetivo)
        if (destinoFoco == null) {
            onFocoRestaurado()
            return@LaunchedEffect
        }
        if (!focoEnMenuAlRestaurar) {
            withFrameNanos { }
            val visible = gridState.layoutInfo.visibleItemsInfo.any { it.key == destinoFoco.id }
            if (!visible || focosActivos[destinoFoco.id] == null) {
                val indiceEnGrid = if (destinoFoco.indice == 0) 0 else destinoFoco.indice + 1
                gridState.scrollToItem(indiceEnGrid)
                withFrameNanos { }
            }
            (focosActivos[destinoFoco.id] ?: focoInicial).requestFocus()
        }
        onFocoRestaurado()
    }

    val focoEnMenuAlMontar = remember {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    LaunchedEffect(Unit) {
        if (idCategoriaParaRestaurarFoco == null && !focoEnMenuAlMontar && !algunaTarjetaConFoco) {
            withFrameNanos { }
            if (!algunaTarjetaConFoco) {
                runCatching { focoInicial.requestFocus() }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(FondoOled),
    ) {
        val columnas = remember(maxWidth) { columnasCategorias(maxWidth.value) }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columnas),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
            horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
            verticalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
        ) {
            item(
                key = "titulo_explorar",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "titulo",
            ) {
                Text(
                    text = stringResource(R.string.explorar_titulo),
                    color = TextoClaro,
                    fontSize = (28f * dimensiones.escalaTitulos).sp,
                    lineHeight = (34f * dimensiones.escalaTitulos).sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            itemsIndexed(
                items = estado.categorias,
                key = { _, categoria -> categoria.id },
                contentType = { _, _ -> "categoria" },
            ) { indice, categoria ->
                val focoTarjeta = remember(categoria.id, indice == 0, focoInicial) {
                    if (indice == 0) focoInicial else FocusRequester()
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
                            algunaTarjetaConFoco = true
                            onEnfocarCategoria(categoria)
                            restaurador?.recordar(FILA_CATEGORIAS, categoria.id, indice)
                            val umbralUltimaFila = (estado.categorias.size - columnas).coerceAtLeast(0)
                            if (indice >= umbralUltimaFila && estado.hayMasPaginas && !estado.cargandoMas) {
                                onCargarMas()
                            }
                        }
                    },
                ) {
                    TarjetaCategoria(
                        categoria = categoria,
                        onClick = { onClickCategoria(categoria) },
                        modifier = Modifier.focusRequester(focoTarjeta),
                    )
                }
            }

            if (estado.cargandoMas) {
                item(
                    key = "cargando_mas_categorias",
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
                            descripcion = stringResource(R.string.explorar_cargando_mas),
                            tamano = 32.dp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TarjetaCategoria(
    categoria: Categoria,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contexto = LocalContext.current
    val formaTarjeta = RoundedCornerShape(12.dp)
    val urlCaratula = categoria.caratulaUrl?.takeIf { it.isNotBlank() }
    val solicitudCaratula = remember(contexto, urlCaratula) {
        urlCaratula?.let { url ->
            ImageRequest.Builder(contexto)
                .data(url)
                .crossfade(false)
                .build()
        }
    }
    var falloCargaCaratula by remember(urlCaratula) { mutableStateOf(false) }

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = categoria.nombre },
        shape = CardDefaults.shape(shape = formaTarjeta),
        colors = CardDefaults.colors(
            containerColor = FondoTarjetaCategoria,
            focusedContainerColor = SuperficieOscura,
        ),
        scale = CardDefaults.scale(focusedScale = 1.05f),
        border = CardDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(3.dp, AcentoPurpura),
                shape = formaTarjeta,
            ),
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .background(SuperficieOscura),
            ) {
                if (solicitudCaratula != null) {
                    AsyncImage(
                        model = solicitudCaratula,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onSuccess = { falloCargaCaratula = false },
                        onError = { falloCargaCaratula = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                if (solicitudCaratula == null || falloCargaCaratula) {
                    val inicial = remember(categoria.nombre) { obtenerInicialCategoria(categoria.nombre) }
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(52.dp)
                            .background(AcentoTenue, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = inicial,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 24.sp,
                                lineHeight = 28.sp,
                            ),
                            color = AcentoPurpuraClaro,
                        )
                    }
                }
            }

            Text(
                text = categoria.nombre,
                color = TextoClaro,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
    }
}

internal data class DestinoFocoCategoria(
    val id: String,
    val indice: Int,
)

internal fun resolverDestinoFocoCategoria(
    categorias: List<Categoria>,
    idCategoriaObjetivo: String?,
): DestinoFocoCategoria? {
    if (categorias.isEmpty()) return null
    if (idCategoriaObjetivo != null) {
        val indice = categorias.indexOfFirst { it.id == idCategoriaObjetivo }
        if (indice >= 0) {
            return DestinoFocoCategoria(id = categorias[indice].id, indice = indice)
        }
    }
    return DestinoFocoCategoria(id = categorias.first().id, indice = 0)
}

internal enum class PeticionFoco { NINGUNA, AL_INSTANTE, TRAS_UN_FOTOGRAMA }

/**
 * Decide si hay que llevar el foco al contenido cuando cambia el estado de la pantalla.
 *
 * Al pasar a «cargando» se pide al instante: desaparece el botón «Reintentar» con el foco puesto y,
 * si se espera, Compose lo manda al menú. Si el usuario estaba en el menú, el foco no se toca.
 */
internal fun decidirPeticionFocoAlCambiarEstado(
    claveAnterior: String?,
    claveNueva: String,
    focoEnMenu: Boolean,
    restaurandoFoco: Boolean = false,
): PeticionFoco = when {
    claveAnterior == null || claveAnterior == claveNueva -> PeticionFoco.NINGUNA
    focoEnMenu || restaurandoFoco -> PeticionFoco.NINGUNA
    claveNueva == "cargando" -> PeticionFoco.AL_INSTANTE
    else -> PeticionFoco.TRAS_UN_FOTOGRAMA
}

internal suspend fun aplicarPeticionFoco(peticion: PeticionFoco, foco: FocusRequester) {
    when (peticion) {
        PeticionFoco.NINGUNA -> return
        PeticionFoco.AL_INSTANTE -> {
            if (runCatching { foco.requestFocus() }.getOrDefault(false)) return
        }
        PeticionFoco.TRAS_UN_FOTOGRAMA -> Unit
    }
    withFrameNanos { }
    if (!runCatching { foco.requestFocus() }.getOrDefault(false)) {
        withFrameNanos { }
        runCatching { foco.requestFocus() }
    }
}

internal fun obtenerInicialCategoria(nombre: String): String =
    nombre.trim().firstOrNull()?.uppercase() ?: "?"

@Composable
internal fun IndicadorCargaExplorar(
    descripcion: String,
    modifier: Modifier = Modifier,
    tamano: Dp = 48.dp,
) {
    val transicion = rememberInfiniteTransition(label = "carga_explorar")
    val angulo by transicion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_000, easing = LinearEasing),
        ),
        label = "angulo_carga_explorar",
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
