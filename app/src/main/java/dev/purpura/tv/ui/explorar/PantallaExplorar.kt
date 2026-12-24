package dev.purpura.tv.ui.explorar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.purpura.tv.R
import dev.purpura.tv.datos.catalogo.CategoriaCatalogo
import dev.purpura.tv.datos.catalogo.EtiquetaCatalogo
import dev.purpura.tv.datos.catalogo.FiltrosDisponibles
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.comun.DimensionesPantalla
import dev.purpura.tv.ui.comun.EstadoConAccion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.RegistrarFilaFoco
import dev.purpura.tv.ui.comun.RellenoTarjeta
import dev.purpura.tv.ui.theme.FondoOled

/** Todo lo que enseña Explorar con las dos pestañas; la categoría abierta va aparte. */
@Immutable
internal data class DatosExplorar(
    val pestana: PestanaExplorar = PestanaExplorar.CATEGORIAS,
    val categorias: EstadoLista<CategoriaCatalogo> = EstadoLista.Cargando,
    val canales: EstadoLista<Directo> = EstadoLista.Cargando,
    val eleccionCategorias: EleccionCategorias = EleccionCategorias(),
    val eleccionCanales: EleccionCanales = EleccionCanales(),
    val filtrosCategorias: FiltrosDisponibles = FiltrosDisponibles.TODOS,
    val filtrosCanales: FiltrosDisponibles = FiltrosDisponibles.TODOS,
    val webDisponible: Boolean = true,
)

internal class AccionesExplorar(
    val onAcceso: (AccesoExplorar) -> Unit = {},
    val onPestana: (PestanaExplorar) -> Unit = {},
    val onCategorias: (EleccionCategorias) -> Unit = {},
    val onCanales: (EleccionCanales) -> Unit = {},
    val onQuitarFiltros: () -> Unit = {},
    val onPedirEtiquetas: () -> Unit = {},
    val onClickCategoria: (CategoriaCatalogo) -> Unit = {},
    val onClickDirecto: (Directo) -> Unit = {},
    val onMantenerDirecto: ((Directo) -> Unit)? = null,
    val onEnfocarCategoria: (CategoriaCatalogo) -> Unit = {},
    val onEnfocarDirecto: (Directo) -> Unit = {},
    val onCargarMas: () -> Unit = {},
    val onReintentar: () -> Unit = {},
    val onIrAAjustes: () -> Unit = {},
    val onFocoRestaurado: () -> Unit = {},
)

@Composable
fun PantallaExplorar(
    viewModel: ExplorarViewModel,
    focoInicial: FocusRequester,
    focoEnMenu: () -> Boolean,
    gridState: LazyGridState,
    onClickDirecto: (Directo) -> Unit,
    onMantenerDirecto: ((Directo) -> Unit)?,
    onIrAAjustes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val datos = DatosExplorar(
        pestana = viewModel.pestana.collectAsState().value,
        categorias = viewModel.categorias.estado.collectAsState().value,
        canales = viewModel.canales.estado.collectAsState().value,
        eleccionCategorias = viewModel.eleccionCategorias.collectAsState().value,
        eleccionCanales = viewModel.eleccionCanales.collectAsState().value,
        filtrosCategorias = viewModel.categorias.filtrosDisponibles.collectAsState().value,
        filtrosCanales = viewModel.canales.filtrosDisponibles.collectAsState().value,
        webDisponible = viewModel.webDisponible.collectAsState().value,
    )
    val retornoFoco by viewModel.retornoFoco.collectAsState()
    val etiquetas = viewModel.etiquetas.collectAsState()

    // También llega al entrar en la pantalla, no solo al volver a la app.
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.alAbrirPantalla()
    }

    val textosAcceso = mapOf(
        AccesoExplorar.IRL to stringResource(R.string.explorar_acceso_irl),
        AccesoExplorar.CREATIVE to stringResource(R.string.explorar_acceso_creative),
        // La categoría que abre se llama solo «Música».
        AccesoExplorar.MUSICA to stringResource(R.string.explorar_categoria_musica),
    )
    val abrirDirecto by rememberUpdatedState(onClickDirecto)
    val mantenerDirecto by rememberUpdatedState(onMantenerDirecto)
    val irAAjustes by rememberUpdatedState(onIrAAjustes)
    val puedeMantener = onMantenerDirecto != null
    val acciones = remember(viewModel, textosAcceso, puedeMantener) {
        AccionesExplorar(
            onAcceso = { viewModel.abrirAcceso(it, textosAcceso[it].orEmpty()) },
            onPestana = viewModel::seleccionarPestana,
            onCategorias = viewModel::elegirCategorias,
            onCanales = viewModel::elegirCanales,
            onQuitarFiltros = {
                when (viewModel.pestana.value) {
                    PestanaExplorar.CATEGORIAS -> viewModel.quitarFiltrosCategorias()
                    PestanaExplorar.CANALES -> viewModel.quitarFiltrosCanales()
                }
            },
            onPedirEtiquetas = viewModel::pedirEtiquetas,
            onClickCategoria = { viewModel.abrirCategoria(it) },
            onClickDirecto = { abrirDirecto(it) },
            onMantenerDirecto = if (puedeMantener) ({ directo -> mantenerDirecto?.invoke(directo) }) else null,
            onEnfocarCategoria = { viewModel.categorias.claveEnfocada = it.id },
            onEnfocarDirecto = { viewModel.canales.claveEnfocada = it.login.lowercase() },
            onCargarMas = {
                when (viewModel.pestana.value) {
                    PestanaExplorar.CATEGORIAS -> viewModel.categorias.cargarMas()
                    PestanaExplorar.CANALES -> viewModel.canales.cargarMas()
                }
            },
            onReintentar = viewModel::reintentar,
            onIrAAjustes = { irAAjustes() },
            onFocoRestaurado = viewModel::consumirRetornoFoco,
        )
    }

    PantallaExplorar(
        datos = datos,
        acciones = acciones,
        modifier = modifier,
        focoInicial = focoInicial,
        focoEnMenu = focoEnMenu,
        gridState = gridState,
        retornoFoco = retornoFoco,
        etiquetas = { etiquetas.value },
    )
}

@Composable
internal fun PantallaExplorar(
    datos: DatosExplorar,
    acciones: AccionesExplorar,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    gridState: LazyGridState = rememberLazyGridState(),
    retornoFoco: RetornoFoco? = null,
    panelInicial: BotonFiltro? = null,
    etiquetas: () -> List<EtiquetaCatalogo>? = { null },
) {
    val enCategorias = datos.pestana == PestanaExplorar.CATEGORIAS
    val claveEstado = claveDe(if (enCategorias) datos.categorias else datos.canales)
    val focos = remember { FocosCabecera() }
    val tarjetas = remember { FocosTarjetas() }
    var panel by remember { mutableStateOf(panelInicial) }
    val conCabecera = tieneCabecera(claveEstado)
    val focoOcupado = { focoEnMenu() || (conCabecera && (panel != null || focos.enfocada != null)) }

    SeguirEstadoConFoco(
        claveEstado = claveEstado,
        focoInicial = focoInicial,
        restaurandoFoco = retornoFoco != null,
        focoOcupado = focoOcupado,
    )

    val libreAlMontar = remember { Snapshot.withoutReadObservation { retornoFoco == null && !focoOcupado() } }
    LaunchedEffect(Unit) {
        if (!libreAlMontar || tarjetas.algunaConFoco) return@LaunchedEffect
        withFrameNanos { }
        if (!tarjetas.algunaConFoco && !focoOcupado()) runCatching { focoInicial.requestFocus() }
    }

    if (!conCabecera) {
        LaunchedEffect(Unit) { panel = null }
        AvisoSesionExplorar(claveEstado, focoInicial, acciones.onIrAAjustes, modifier)
        return
    }

    val botones = remember(
        enCategorias, datos.filtrosCategorias, datos.filtrosCanales, datos.eleccionCategorias, datos.eleccionCanales,
    ) {
        if (enCategorias) {
            botonesCategorias(datos.filtrosCategorias, datos.eleccionCategorias)
        } else {
            botonesCanales(datos.filtrosCanales, datos.eleccionCanales)
        }
    }
    val accesos = remember(datos.webDisponible) { accesosVisibles(datos.webDisponible) }
    val clavesCabecera = remember(accesos, botones) {
        accesos.map(::claveAcceso) + CLAVE_PESTANAS + botones.map(::claveFiltro)
    }
    val clavesTarjetas = remember(enCategorias, datos.categorias, datos.canales) {
        if (enCategorias) {
            (datos.categorias as? EstadoLista.Listo)?.elementos.orEmpty().map { it.id }
        } else {
            (datos.canales as? EstadoLista.Listo)?.elementos.orEmpty().map { it.login.lowercase() }
        }
    }
    val modeloCategorias = remember(datos.filtrosCategorias, acciones) {
        modeloCategorias(
            conDatosWeb = datos.filtrosCategorias == FiltrosDisponibles.TODOS,
            onClick = acciones.onClickCategoria,
        )
    }
    val modeloCanales = remember(acciones) {
        modeloCanales(R.string.explorar_canales_vacio, acciones.onClickDirecto, acciones.onMantenerDirecto)
    }

    RegistrarFilaFoco(
        fila = if (enCategorias) modeloCategorias.fila else modeloCanales.fila,
        orden = 0,
        claves = clavesTarjetas,
        foco = { tarjetas.activos[it] },
    )
    ConservarPosicionAlReordenar(gridState, clavesTarjetas)
    VolverArribaAlRecargar(gridState, lista = datos.pestana, cargando = claveEstado == "cargando")
    RestaurarFocoExplorar(
        retornoFoco, clavesTarjetas, gridState, tarjetas, focos, focoInicial, focoEnMenu, acciones.onFocoRestaurado,
    )

    val accionesCabecera = remember(acciones) {
        AccionesCabecera(
            onAcceso = acciones.onAcceso,
            onPestana = acciones.onPestana,
            onFiltro = { boton ->
                if (boton == BotonFiltro.ETIQUETAS) acciones.onPedirEtiquetas()
                if (boton == BotonFiltro.QUITAR) acciones.onQuitarFiltros() else panel = boton
            },
        )
    }
    val filtros = remember(botones, datos.eleccionCategorias, datos.eleccionCanales) {
        DatosFiltros(botones, datos.eleccionCategorias, datos.eleccionCanales)
    }
    val hayFiltros = BotonFiltro.QUITAR in botones
    val arriba = { focos.de(claveSobreRejilla(clavesCabecera)) }
    val ayuda = if (!enCategorias && acciones.onMantenerDirecto != null && clavesTarjetas.isNotEmpty()) {
        stringResource(R.string.canal_ayuda_mantener_ok)
    } else {
        null
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(FondoOled)) {
        val dimensiones = LocalDimensionesPantalla.current
        val columnas = remember(maxWidth, dimensiones, enCategorias) {
            if (enCategorias) columnasCategorias(maxWidth.value) else columnasCanales(maxWidth.value, dimensiones)
        }
        RejillaExplorar(
            columnas = columnas,
            gridState = gridState,
            cabecera = {
                CabeceraExplorar(
                    accesos = accesos,
                    pestana = datos.pestana,
                    filtros = filtros,
                    claves = clavesCabecera,
                    focos = focos,
                    acciones = accionesCabecera,
                    ayuda = ayuda,
                )
            },
        ) {
            if (enCategorias) {
                elementosLista(
                    estado = datos.categorias,
                    modelo = modeloCategorias,
                    acciones = AccionesLista(
                        onEnfocar = acciones.onEnfocarCategoria,
                        onCargarMas = acciones.onCargarMas,
                        onReintentar = acciones.onReintentar,
                        onQuitarFiltros = acciones.onQuitarFiltros,
                    ),
                    columnas = columnas,
                    hayFiltros = hayFiltros,
                    focoInicial = focoInicial,
                    focos = tarjetas,
                    gridState = gridState,
                    arriba = arriba,
                )
            } else {
                elementosLista(
                    estado = datos.canales,
                    modelo = modeloCanales,
                    acciones = AccionesLista(
                        onEnfocar = acciones.onEnfocarDirecto,
                        onCargarMas = acciones.onCargarMas,
                        onReintentar = acciones.onReintentar,
                        onQuitarFiltros = acciones.onQuitarFiltros,
                    ),
                    columnas = columnas,
                    hayFiltros = hayFiltros,
                    focoInicial = focoInicial,
                    focos = tarjetas,
                    gridState = gridState,
                    arriba = arriba,
                )
            }
        }

        PanelAbierto(
            panel = { panel },
            categorias = datos.eleccionCategorias,
            canales = datos.eleccionCanales,
            etiquetas = etiquetas,
            estadoCanales = datos.canales,
            acciones = acciones,
            onCerrar = { boton ->
                // Primero el foco: si el panel desaparece con él puesto, Compose lo manda al menú.
                destinoTrasPanel(boton, clavesCabecera)?.let(focos::pedir)
                panel = null
            },
        )
    }
}

/** Aparte, para que abrir un panel o recibir sus etiquetas no recomponga la rejilla. */
@Composable
internal fun PanelAbierto(
    panel: () -> BotonFiltro?,
    categorias: EleccionCategorias,
    canales: EleccionCanales,
    etiquetas: () -> List<EtiquetaCatalogo>?,
    estadoCanales: EstadoLista<Directo>,
    acciones: AccionesExplorar,
    onCerrar: (BotonFiltro) -> Unit,
) {
    val boton = panel() ?: return
    PanelFiltro(
        boton = boton,
        categorias = categorias,
        canales = canales,
        etiquetas = etiquetas(),
        directos = (estadoCanales as? EstadoLista.Listo)?.elementos.orEmpty(),
        onCategorias = acciones.onCategorias,
        onCanales = acciones.onCanales,
        onCerrar = { onCerrar(boton) },
    )
}

/** Sin sesión no hay nada que explorar: ocupa toda la pantalla, como antes. */
@Composable
internal fun AvisoSesionExplorar(
    claveEstado: String,
    focoInicial: FocusRequester,
    onIrAAjustes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val caducada = claveEstado == "sesion_caducada"
    EstadoConAccion(
        iconoRes = if (caducada) R.drawable.ic_estado_aviso else R.drawable.ic_nav_explorar,
        titulo = stringResource(
            if (caducada) R.string.estado_sesion_caducada_titulo else R.string.explorar_sin_sesion_titulo,
        ),
        descripcion = stringResource(
            if (caducada) R.string.estado_sesion_caducada_descripcion else R.string.explorar_sin_sesion_descripcion,
        ),
        textoBoton = stringResource(R.string.estado_iniciar_sesion),
        focoBoton = focoInicial,
        onClickBoton = onIrAAjustes,
        modifier = modifier,
    )
}

/** Al salir de una categoría: a su tarjeta o, si se abrió con «Música y DJ», a ese botón. */
@Composable
private fun RestaurarFocoExplorar(
    retornoFoco: RetornoFoco?,
    claves: List<String>,
    gridState: LazyGridState,
    tarjetas: FocosTarjetas,
    focos: FocosCabecera,
    focoInicial: FocusRequester,
    focoEnMenu: () -> Boolean,
    onFocoRestaurado: () -> Unit,
) {
    val enMenu = remember(retornoFoco) { Snapshot.withoutReadObservation { focoEnMenu() } }
    LaunchedEffect(retornoFoco) {
        if (retornoFoco == null) return@LaunchedEffect
        if (!enMenu) {
            when (retornoFoco) {
                RetornoFoco.AccesoMusica -> {
                    gridState.scrollToItem(0)
                    withFrameNanos { }
                    if (!focos.pedir(claveAcceso(AccesoExplorar.MUSICA))) {
                        runCatching { focoInicial.requestFocus() }
                    }
                }

                is RetornoFoco.Tarjeta -> {
                    val destino = resolverDestinoFoco(claves, retornoFoco.idCategoria)
                    if (destino != null) {
                        enfocarTarjeta(destino, gridState, tarjetas, focoInicial)
                    } else {
                        aplicarPeticionFoco(PeticionFoco.TRAS_UN_FOTOGRAMA, focoInicial)
                    }
                }
            }
        }
        onFocoRestaurado()
    }
}

/** Las tarjetas de una rejilla sobresalen por los lados, así que cuentan con ese sitio de más. */
internal fun columnasCanales(anchoDp: Float, dimensiones: DimensionesPantalla): Int = columnasDirectos(
    anchoDisponibleDp = anchoDp - dimensiones.margenHorizontal.value * 2f + RellenoTarjeta.value * 2f,
    anchoTarjetaDp = dimensiones.anchoTarjeta.value,
    separacionDp = dimensiones.separacionTarjetas.value,
)
