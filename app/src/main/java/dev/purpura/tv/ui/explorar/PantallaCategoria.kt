package dev.purpura.tv.ui.explorar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.purpura.tv.R
import dev.purpura.tv.datos.catalogo.CategoriaCatalogo
import dev.purpura.tv.datos.catalogo.FiltrosDisponibles
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.RegistrarFilaFoco
import dev.purpura.tv.ui.theme.FondoOled

@Composable
fun PantallaCategoria(
    categoria: CategoriaCatalogo,
    viewModel: ExplorarViewModel,
    focoInicial: FocusRequester,
    focoEnMenu: () -> Boolean,
    onClickDirecto: (Directo) -> Unit,
    onMantenerDirecto: ((Directo) -> Unit)?,
    onIrAAjustes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val estado by viewModel.canalesCategoria.estado.collectAsState()
    val eleccion by viewModel.eleccionCanales.collectAsState()
    val disponibles by viewModel.canalesCategoria.filtrosDisponibles.collectAsState()

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.alAbrirCategoria()
    }

    val abrirDirecto by rememberUpdatedState(onClickDirecto)
    val mantenerDirecto by rememberUpdatedState(onMantenerDirecto)
    val irAAjustes by rememberUpdatedState(onIrAAjustes)
    val puedeMantener = onMantenerDirecto != null
    val acciones = remember(viewModel, puedeMantener) {
        AccionesExplorar(
            onCanales = viewModel::elegirCanales,
            onQuitarFiltros = viewModel::quitarFiltrosCanales,
            onClickDirecto = { abrirDirecto(it) },
            onMantenerDirecto = if (puedeMantener) ({ directo -> mantenerDirecto?.invoke(directo) }) else null,
            onEnfocarDirecto = { viewModel.canalesCategoria.claveEnfocada = it.login.lowercase() },
            onCargarMas = viewModel.canalesCategoria::cargarMas,
            onReintentar = viewModel::reintentar,
            onIrAAjustes = { irAAjustes() },
        )
    }

    // Otra categoría empieza de cero: arriba, sin panel y con el foco en su primera tarjeta.
    key(categoria.id) {
        PantallaCategoria(
            categoria = categoria,
            estado = estado,
            eleccion = eleccion,
            disponibles = disponibles,
            acciones = acciones,
            modifier = modifier,
            focoInicial = focoInicial,
            focoEnMenu = focoEnMenu,
        )
    }
}

@Composable
internal fun PantallaCategoria(
    categoria: CategoriaCatalogo,
    estado: EstadoLista<Directo>,
    eleccion: EleccionCanales,
    disponibles: FiltrosDisponibles,
    acciones: AccionesExplorar,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val claveEstado = claveDe(estado)
    val conCabecera = tieneCabecera(claveEstado)
    val focos = remember { FocosCabecera() }
    val tarjetas = remember { FocosTarjetas() }
    var panel by remember { mutableStateOf<BotonFiltro?>(null) }

    val enMenuAlAbrir = remember { Snapshot.withoutReadObservation { focoEnMenu() } }
    LaunchedEffect(Unit) {
        if (!enMenuAlAbrir) aplicarPeticionFoco(PeticionFoco.TRAS_UN_FOTOGRAMA, focoInicial)
    }
    SeguirEstadoConFoco(
        claveEstado = claveEstado,
        focoInicial = focoInicial,
        restaurandoFoco = false,
        focoOcupado = { focoEnMenu() || (conCabecera && (panel != null || focos.enfocada != null)) },
    )

    if (!conCabecera) {
        LaunchedEffect(Unit) { panel = null }
        AvisoSesionExplorar(claveEstado, focoInicial, acciones.onIrAAjustes, modifier)
        return
    }

    val botones = remember(disponibles, eleccion) { botonesCanales(disponibles, eleccion) }
    val clavesCabecera = remember(botones) { botones.map(::claveFiltro) }
    val directos = (estado as? EstadoLista.Listo)?.elementos.orEmpty()
    val clavesTarjetas = remember(directos) { directos.map { it.login.lowercase() } }
    val modelo = remember(acciones) {
        modeloCanales(R.string.explorar_categoria_vacio, acciones.onClickDirecto, acciones.onMantenerDirecto)
    }
    val filtros = remember(botones, eleccion) { DatosFiltros(botones, EleccionCategorias(), eleccion) }

    RegistrarFilaFoco(
        fila = modelo.fila,
        orden = 0,
        claves = clavesTarjetas,
        foco = { tarjetas.activos[it] },
    )
    ConservarPosicionAlReordenar(gridState, clavesTarjetas)
    VolverArribaAlRecargar(gridState, lista = Unit, cargando = claveEstado == "cargando")

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(FondoOled)) {
        val dimensiones = LocalDimensionesPantalla.current
        val columnas = remember(maxWidth, dimensiones) { columnasCanales(maxWidth.value, dimensiones) }
        val ayuda = if (acciones.onMantenerDirecto != null && directos.isNotEmpty()) {
            stringResource(R.string.canal_ayuda_mantener_ok)
        } else {
            null
        }
        RejillaExplorar(
            columnas = columnas,
            gridState = gridState,
            cabecera = {
                CabeceraCategoria(
                    categoria = categoria,
                    filtros = filtros,
                    claves = clavesCabecera,
                    focos = focos,
                    onFiltro = { if (it == BotonFiltro.QUITAR) acciones.onQuitarFiltros() else panel = it },
                    ayuda = ayuda,
                )
            },
        ) {
            elementosLista(
                estado = estado,
                modelo = modelo,
                acciones = AccionesLista(
                    onEnfocar = acciones.onEnfocarDirecto,
                    onCargarMas = acciones.onCargarMas,
                    onReintentar = acciones.onReintentar,
                    onQuitarFiltros = acciones.onQuitarFiltros,
                ),
                columnas = columnas,
                hayFiltros = BotonFiltro.QUITAR in botones,
                focoInicial = focoInicial,
                focos = tarjetas,
                gridState = gridState,
                arriba = { focos.de(claveSobreRejilla(clavesCabecera)) },
            )
        }

        val abierto = panel
        if (abierto != null) {
            PanelFiltro(
                boton = abierto,
                categorias = EleccionCategorias(),
                canales = eleccion,
                etiquetas = null,
                directos = directos,
                onCategorias = {},
                onCanales = acciones.onCanales,
                onCerrar = {
                    destinoTrasPanel(abierto, clavesCabecera)?.let(focos::pedir)
                    panel = null
                },
            )
        }
    }
}
