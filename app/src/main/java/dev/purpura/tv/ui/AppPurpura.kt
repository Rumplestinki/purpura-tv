package dev.purpura.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.ModalNavigationDrawer
import androidx.tv.material3.rememberDrawerState
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.datos.busqueda.RepositorioBusqueda
import dev.purpura.tv.datos.canal.RepositorioCanal
import dev.purpura.tv.datos.explorar.RepositorioExplorar
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.progreso.AlmacenProgreso
import dev.purpura.tv.player.ReproductorActivity
import dev.purpura.tv.player.mosaico.MosaicoActivity
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.ui.ajustes.PantallaAjustes
import dev.purpura.tv.ui.buscar.BuscarViewModel
import dev.purpura.tv.ui.buscar.PantallaBuscar
import dev.purpura.tv.ui.canal.CanalViewModel
import dev.purpura.tv.ui.canal.EstadoPerfilCanal
import dev.purpura.tv.ui.canal.PantallaCanal
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.rememberAlmacenViewModelTemporal
import dev.purpura.tv.ui.explorar.ExplorarViewModel
import dev.purpura.tv.ui.explorar.PantallaCategoria
import dev.purpura.tv.ui.explorar.PantallaExplorar
import dev.purpura.tv.ui.inicio.PantallaInicio
import dev.purpura.tv.ui.mosaico.PantallaSeleccionMosaico
import dev.purpura.tv.ui.mosaico.SeleccionMosaicoViewModel
import dev.purpura.tv.ui.navegacion.Destino
import dev.purpura.tv.ui.navegacion.DestinoCanal
import dev.purpura.tv.ui.navegacion.EstadoNavegacion
import dev.purpura.tv.ui.navegacion.MenuLateral
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import dev.purpura.tv.ui.siguiendo.PantallaSiguiendo
import dev.purpura.tv.ui.siguiendo.SiguiendoViewModel

@Composable
fun AppPurpura(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val app = context.applicationContext as PurpuraApp
    val siguiendoViewModel: SiguiendoViewModel = viewModel(
        factory = SiguiendoViewModel.factory(
            gestorSesion = app.gestorSesion,
            repositorio = app.repositorioDirectos,
        ),
    )
    val estadoNavegacion = remember { EstadoNavegacion() }
    var destinoActual by remember { mutableStateOf(estadoNavegacion.destinoActual) }
    var focoEnMenu by remember { mutableStateOf(false) }
    var solicitudFocoContenido by remember { mutableIntStateOf(0) }
    var reiniciarExplorar by remember { mutableIntStateOf(0) }
    var categoriaPendienteExplorar by remember { mutableStateOf<Categoria?>(null) }
    var destinoCanal by remember { mutableStateOf<DestinoCanal?>(null) }
    var idCanalRetornoBuscar by remember { mutableStateOf<String?>(null) }
    var seleccionMosaicoAbierta by remember { mutableStateOf(false) }
    var enfocarBotonMosaicoSiguiendo by remember { mutableStateOf(false) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val focosPorDestino = remember { Destino.entries.associateWith { FocusRequester() } }
    val focoGrupoContenido = remember { FocusRequester() }
    val focoContenidoInicial = remember { FocusRequester() }
    val ventanaEnfocada = LocalWindowInfo.current.isWindowFocused
    var ultimaSolicitudFocoAplicada by remember { mutableIntStateOf(-1) }

    LaunchedEffect(solicitudFocoContenido, ventanaEnfocada) {
        if (!ventanaEnfocada) return@LaunchedEffect
        if (ultimaSolicitudFocoAplicada == solicitudFocoContenido) return@LaunchedEffect
        withFrameNanos { }
        if (runCatching { focoContenidoInicial.requestFocus() }.isFailure) {
            withFrameNanos { }
            runCatching { focoContenidoInicial.requestFocus() }
        }
        ultimaSolicitudFocoAplicada = solicitudFocoContenido
    }

    BackHandler(enabled = estadoNavegacion.debeInterceptarAtras(focoEnMenu)) {
        val estabaEnMenu = focoEnMenu
        if (estadoNavegacion.atras(focoEnMenu = estabaEnMenu)) {
            val cambioDestino = destinoActual != estadoNavegacion.destinoActual
            destinoActual = estadoNavegacion.destinoActual
            if (estabaEnMenu && !cambioDestino) {
                focoGrupoContenido.requestFocus()
            } else {
                destinoCanal = null
                idCanalRetornoBuscar = null
                seleccionMosaicoAbierta = false
                enfocarBotonMosaicoSiguiendo = false
                solicitudFocoContenido++
            }
        }
    }

    BackHandler(enabled = !focoEnMenu && destinoCanal != null) {
        destinoCanal = null
    }

    BackHandler(enabled = !focoEnMenu && seleccionMosaicoAbierta) {
        seleccionMosaicoAbierta = false
        enfocarBotonMosaicoSiguiendo = true
    }

    ProveedorDimensionesPantalla(modifier = modifier) {
        val dimensiones = LocalDimensionesPantalla.current
        val colorScrim = MaterialTheme.colorScheme.surface
        val degradadoMenu = remember(colorScrim) {
            Brush.horizontalGradient(
                0.0f to colorScrim.copy(alpha = 0.90f),
                0.22f to colorScrim.copy(alpha = 0.82f),
                0.55f to colorScrim.copy(alpha = 0.45f),
                1.0f to colorScrim.copy(alpha = 0.15f),
            )
        }
        ModalNavigationDrawer(
            modifier = Modifier.fillMaxSize(),
            drawerState = drawerState,
            scrimBrush = degradadoMenu,
            drawerContent = {
                MenuLateral(
                    destinoActual = destinoActual,
                    focosPorDestino = focosPorDestino,
                    focoContenido = focoGrupoContenido,
                    onSeleccionarDestino = { destino ->
                        destinoCanal = null
                        idCanalRetornoBuscar = null
                        seleccionMosaicoAbierta = false
                        enfocarBotonMosaicoSiguiendo = false
                        if (destino == Destino.Explorar && destinoActual == Destino.Explorar) {
                            reiniciarExplorar++
                        }
                        estadoNavegacion.ir(destino)
                        destinoActual = estadoNavegacion.destinoActual
                        solicitudFocoContenido++
                    },
                    onCambioFocoMenu = { tieneFoco ->
                        focoEnMenu = tieneFoco
                    },
                )
            },
        ) {
            key(destinoActual, destinoCanal, seleccionMosaicoAbierta) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = dimensiones.anchoMenuCerrado)
                        .focusRequester(focoGrupoContenido)
                        .focusRestorer(focoContenidoInicial)
                        .focusGroup(),
                ) {
                    val canalActivo = destinoCanal
                    if (canalActivo != null) {
                        val app = context.applicationContext as PurpuraApp
                        val repositorioCanal = remember(app) {
                            RepositorioCanal(
                                gestorSesion = app.gestorSesion,
                                clienteHelix = app.clienteHelix,
                                mensajeErrorPerfil = app.getString(R.string.canal_error_perfil),
                                mensajeErrorVods = app.getString(R.string.canal_error_videos),
                                mensajeErrorClips = app.getString(R.string.canal_error_clips),
                                mensajeLimiteExcedido = app.getString(R.string.canal_error_limite),
                            )
                        }
                        val almacenCanal = rememberAlmacenViewModelTemporal(canalActivo.idCanal)
                        val viewModel: CanalViewModel = viewModel(
                            viewModelStoreOwner = almacenCanal,
                            key = "canal_${canalActivo.idCanal}",
                            factory = CanalViewModel.factory(
                                idCanal = canalActivo.idCanal,
                                gestorSesion = app.gestorSesion,
                                repositorio = repositorioCanal,
                            ),
                        )
                        PantallaCanal(
                            viewModel = viewModel,
                            focoInicial = focoContenidoInicial,
                            focoEnMenu = focoEnMenu,
                            onVerDirecto = { login ->
                                context.startActivity(ReproductorActivity.intent(context, login))
                            },
                            onVerVod = { vod ->
                                val perfilCargado = (viewModel.estado.value.perfil as? EstadoPerfilCanal.Cargado)?.perfil
                                val nombreCanal = perfilCargado?.nombreVisible?.ifBlank { perfilCargado.login }.orEmpty()
                                context.startActivity(
                                    ReproductorActivity.intent(
                                        context = context,
                                        origen = OrigenStream.Vod(vod.id),
                                        titulo = vod.titulo,
                                        canal = nombreCanal,
                                        miniaturaUrl = vod.miniaturaUrl,
                                    ),
                                )
                            },
                            onVerClip = { clip ->
                                context.startActivity(
                                    ReproductorActivity.intent(
                                        context = context,
                                        origen = OrigenStream.Clip(clip.id),
                                        titulo = clip.titulo,
                                    ),
                                )
                            },
                            onIrAAjustes = {
                                destinoCanal = null
                                idCanalRetornoBuscar = null
                                estadoNavegacion.ir(Destino.Ajustes)
                                destinoActual = estadoNavegacion.destinoActual
                                solicitudFocoContenido++
                            },
                        )
                    } else {
                        when (destinoActual) {
                        Destino.Inicio -> {
                            val almacenProgreso = remember(context) {
                                AlmacenProgreso.obtener(context)
                            }
                            PantallaInicio(
                                almacenProgreso = almacenProgreso,
                                siguiendoViewModel = siguiendoViewModel,
                                gestorSesion = app.gestorSesion,
                                focoInicial = focoContenidoInicial,
                                focoEnMenu = focoEnMenu,
                                solicitarFocoAlIniciar = false,
                                onAbrirVod = { progreso ->
                                    context.startActivity(
                                        ReproductorActivity.intent(
                                            context = context,
                                            origen = OrigenStream.Vod(progreso.idVod),
                                            titulo = progreso.titulo,
                                            canal = progreso.canal,
                                            miniaturaUrl = progreso.miniaturaUrl,
                                        ),
                                    )
                                },
                                onAbrirDirecto = { directo ->
                                    context.startActivity(
                                        ReproductorActivity.intent(context, directo.login),
                                    )
                                },
                                onExplorarDirectos = {
                                    estadoNavegacion.ir(Destino.Explorar)
                                    destinoActual = estadoNavegacion.destinoActual
                                    solicitudFocoContenido++
                                },
                                onIrAAjustes = {
                                    estadoNavegacion.ir(Destino.Ajustes)
                                    destinoActual = estadoNavegacion.destinoActual
                                    solicitudFocoContenido++
                                },
                            )
                        }
                        Destino.Siguiendo -> {
                            if (seleccionMosaicoAbierta) {
                                val estadoSiguiendo by siguiendoViewModel.estado.collectAsState()
                                val directosEnVivo = (estadoSiguiendo as? EstadoSiguiendo.Listo)?.enVivo.orEmpty()
                                val viewModelSeleccion: SeleccionMosaicoViewModel = viewModel()
                                PantallaSeleccionMosaico(
                                    viewModel = viewModelSeleccion,
                                    directosEnVivo = directosEnVivo,
                                    focoInicial = focoContenidoInicial,
                                    onConfirmarMosaico = { canales ->
                                        viewModelSeleccion.reiniciar()
                                        seleccionMosaicoAbierta = false
                                        enfocarBotonMosaicoSiguiendo = true
                                        context.startActivity(MosaicoActivity.intent(context, canales))
                                    },
                                )
                            } else {
                                PantallaSiguiendo(
                                    viewModel = siguiendoViewModel,
                                    focoInicial = focoContenidoInicial,
                                    onClickDirecto = { directo ->
                                        context.startActivity(ReproductorActivity.intent(context, directo.login))
                                    },
                                    onAbrirMosaico = {
                                        enfocarBotonMosaicoSiguiendo = false
                                        seleccionMosaicoAbierta = true
                                    },
                                    enfocarBotonMosaico = enfocarBotonMosaicoSiguiendo,
                                    onFocoMosaicoConsumido = {
                                        enfocarBotonMosaicoSiguiendo = false
                                    },
                                    onIrAAjustes = {
                                        estadoNavegacion.ir(Destino.Ajustes)
                                        destinoActual = estadoNavegacion.destinoActual
                                        solicitudFocoContenido++
                                    },
                                )
                            }
                        }
                        Destino.Ajustes -> PantallaAjustes(
                            gestorSesion = (context.applicationContext as PurpuraApp).gestorSesion,
                            focoInicial = focoContenidoInicial,
                        )
                        Destino.Explorar -> {
                            val app = context.applicationContext as PurpuraApp
                            val repositorioExplorar = remember(app) {
                                RepositorioExplorar(
                                    gestorSesion = app.gestorSesion,
                                    clienteHelix = app.clienteHelix,
                                    mensajeErrorCategorias = app.getString(R.string.explorar_error_generico),
                                    mensajeErrorDirectos = app.getString(R.string.explorar_categoria_error_generico),
                                    mensajeLimiteExcedido = app.getString(R.string.explorar_error_limite),
                                )
                            }
                            val viewModel: ExplorarViewModel = viewModel(
                                factory = ExplorarViewModel.factory(
                                    gestorSesion = app.gestorSesion,
                                    repositorio = repositorioExplorar,
                                ),
                            )
                            val categoriaSeleccionada by viewModel.categoriaSeleccionada.collectAsState()
                            val gridStateCategorias = rememberLazyGridState()

                            LaunchedEffect(reiniciarExplorar) {
                                if (reiniciarExplorar > 0 && categoriaSeleccionada != null) {
                                    viewModel.cerrarCategoria()
                                }
                            }

                            val categoriaPendiente = categoriaPendienteExplorar
                            LaunchedEffect(viewModel, categoriaPendiente) {
                                if (categoriaPendiente != null) {
                                    viewModel.abrirCategoria(categoriaPendiente)
                                    categoriaPendienteExplorar = null
                                }
                            }

                            DisposableEffect(viewModel) {
                                onDispose {
                                    viewModel.limpiarSeleccionAlCambiarDestino()
                                }
                            }

                            BackHandler(enabled = !focoEnMenu && categoriaSeleccionada != null) {
                                viewModel.cerrarCategoria()
                            }

                            val categoriaActiva = categoriaSeleccionada
                            if (categoriaActiva != null) {
                                PantallaCategoria(
                                    categoria = categoriaActiva,
                                    viewModel = viewModel,
                                    focoInicial = focoContenidoInicial,
                                    focoEnMenu = focoEnMenu,
                                    onClickDirecto = { directo ->
                                        context.startActivity(ReproductorActivity.intent(context, directo.login))
                                    },
                                    onIrAAjustes = {
                                        viewModel.limpiarSeleccionAlCambiarDestino()
                                        estadoNavegacion.ir(Destino.Ajustes)
                                        destinoActual = estadoNavegacion.destinoActual
                                        solicitudFocoContenido++
                                    },
                                )
                            } else {
                                PantallaExplorar(
                                    viewModel = viewModel,
                                    focoInicial = focoContenidoInicial,
                                    focoEnMenu = focoEnMenu,
                                    gridState = gridStateCategorias,
                                    onClickCategoria = viewModel::abrirCategoria,
                                    onIrAAjustes = {
                                        estadoNavegacion.ir(Destino.Ajustes)
                                        destinoActual = estadoNavegacion.destinoActual
                                        solicitudFocoContenido++
                                    },
                                )
                            }
                        }
                        Destino.Buscar -> {
                            val app = context.applicationContext as PurpuraApp
                            val repositorioBusqueda = remember(app) {
                                RepositorioBusqueda(
                                    gestorSesion = app.gestorSesion,
                                    clienteHelix = app.clienteHelix,
                                    mensajeError = app.getString(R.string.buscar_error_generico),
                                    mensajeLimiteExcedido = app.getString(R.string.buscar_error_limite),
                                )
                            }
                            val viewModel: BuscarViewModel = viewModel(
                                factory = BuscarViewModel.factory(
                                    gestorSesion = app.gestorSesion,
                                    repositorio = repositorioBusqueda,
                                    context = app,
                                ),
                            )
                            PantallaBuscar(
                                viewModel = viewModel,
                                focoInicial = focoContenidoInicial,
                                focoEnMenu = focoEnMenu,
                                idCanalFocoRetorno = idCanalRetornoBuscar,
                                onFocoRetornoConsumido = { idCanalRetornoBuscar = null },
                                onClickCanalEnVivo = { canal ->
                                    context.startActivity(ReproductorActivity.intent(context, canal.login))
                                },
                                onClickCanalDesconectado = { canal ->
                                    idCanalRetornoBuscar = canal.id
                                    destinoCanal = DestinoCanal(idCanal = canal.id)
                                },
                                onClickCategoria = { categoria ->
                                    categoriaPendienteExplorar = categoria
                                    estadoNavegacion.ir(Destino.Explorar)
                                    destinoActual = estadoNavegacion.destinoActual
                                    solicitudFocoContenido++
                                },
                                onIrAAjustes = {
                                    estadoNavegacion.ir(Destino.Ajustes)
                                    destinoActual = estadoNavegacion.destinoActual
                                    solicitudFocoContenido++
                                },
                            )
                        }
                        }
                    }
                }
            }
        }
    }
}
