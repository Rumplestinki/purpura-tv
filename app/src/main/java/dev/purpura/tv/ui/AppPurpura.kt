package dev.purpura.tv.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import dev.purpura.tv.ui.navegacion.debeRecuperarFocoTrasRechazo
import kotlinx.coroutines.delay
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
import dev.purpura.tv.datos.explorar.RepositorioExplorar
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.progreso.AlmacenProgreso
import dev.purpura.tv.player.ReproductorActivity
import dev.purpura.tv.player.mosaico.MosaicoActivity
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.ui.ajustes.PantallaAjustes
import dev.purpura.tv.ui.buscar.BuscarViewModel
import dev.purpura.tv.ui.buscar.PantallaBuscar
import dev.purpura.tv.ui.canal.CanalActivity
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.LocalRestauradorFoco
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.RestauradorFoco
import dev.purpura.tv.ui.explorar.ExplorarViewModel
import dev.purpura.tv.ui.explorar.PantallaCategoria
import dev.purpura.tv.ui.explorar.PantallaExplorar
import dev.purpura.tv.ui.inicio.PantallaInicio
import dev.purpura.tv.ui.mosaico.PantallaSeleccionMosaico
import dev.purpura.tv.ui.mosaico.SeleccionMosaicoViewModel
import dev.purpura.tv.ui.navegacion.AccionAtras
import dev.purpura.tv.ui.navegacion.Destino
import dev.purpura.tv.ui.navegacion.DialogoSalir
import dev.purpura.tv.ui.navegacion.EstadoNavegacion
import dev.purpura.tv.ui.navegacion.MenuLateral
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import dev.purpura.tv.ui.siguiendo.PantallaSiguiendo
import dev.purpura.tv.ui.siguiendo.SiguiendoViewModel

private const val PAUSA_ENTRE_ATRAS_MS = 350L
private const val PAUSA_RECUPERAR_FOCO_MS = 300L

private tailrec fun Context.buscarActividad(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.buscarActividad()
    else -> null
}

/** Guarda la sección por su nombre; si una versión nueva ya no la tiene, se empieza en Inicio. */
internal val SaverDestino: Saver<Destino, String> = Saver(
    save = { it.name },
    restore = { nombre -> Destino.entries.firstOrNull { it.name == nombre } },
)

/**
 * Ajustes pide su propio foco al abrirse. Repetirlo cuando ya lo tiene no pasa por su `onEnter` y
 * Compose elige el primer botón de la pantalla: «Cerrar sesión».
 */
internal fun debePedirFocoContenido(destino: Destino, contenidoTieneFoco: Boolean): Boolean =
    destino != Destino.Ajustes || !contenidoTieneFoco

/** El punto del menú es un aviso: con los avisos apagados no sale, aunque haya versión nueva. */
internal fun mostrarPuntoActualizacion(hayVersion: Boolean, avisar: Boolean): Boolean = hayVersion && avisar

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
    val versionDisponible by app.buscadorActualizaciones.disponible.collectAsState()
    val avisarVersiones by app.almacenActualizacion.avisar.collectAsState()
    val hayActualizacion = mostrarPuntoActualizacion(versionDisponible != null, avisarVersiones)
    // Sobrevive a que Android recree la pantalla o cierre el proceso en segundo plano.
    var destinoActual by rememberSaveable(stateSaver = SaverDestino) { mutableStateOf(Destino.Inicio) }
    val estadoNavegacion = remember { EstadoNavegacion(destinoActual) }
    val focoEnMenuEstado = remember { mutableStateOf(false) }
    val leerFocoEnMenu: () -> Boolean = remember(focoEnMenuEstado) { { focoEnMenuEstado.value } }
    val salirPendiente = remember { mutableStateOf(false) }
    val leerSalirPendiente: () -> Boolean = remember(salirPendiente) { { salirPendiente.value } }
    // Las pantallas no deben pedir el foco mientras el menú o el diálogo de salir lo tienen.
    val leerFocoEnMenuPantallas: () -> Boolean = remember(focoEnMenuEstado, salirPendiente) {
        { focoEnMenuEstado.value || salirPendiente.value }
    }
    val ultimoAtrasMs = remember { longArrayOf(0L) }
    var solicitudFocoContenido by remember { mutableIntStateOf(0) }
    var reiniciarExplorar by remember { mutableIntStateOf(0) }
    var categoriaPendienteExplorar by remember { mutableStateOf<Categoria?>(null) }
    var seleccionMosaicoAbierta by remember { mutableStateOf(false) }
    var enfocarBotonMosaicoSiguiendo by remember { mutableStateOf(false) }

    val lanzadorCanal = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { resultado ->
        if (CanalActivity.debeIrAAjustes(resultado.resultCode, resultado.data)) {
            seleccionMosaicoAbierta = false
            enfocarBotonMosaicoSiguiendo = false
            estadoNavegacion.ir(Destino.Ajustes)
            destinoActual = estadoNavegacion.destinoActual
            solicitudFocoContenido++
        }
    }

    val abrirPaginaCanal: (String?) -> Unit = { idCanal ->
        val idLimpio = idCanal?.trim().orEmpty()
        if (idLimpio.isNotEmpty()) {
            lanzadorCanal.launch(CanalActivity.intent(context, idLimpio))
        }
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val focosPorDestino = remember { Destino.entries.associateWith { FocusRequester() } }
    val focoGrupoContenido = remember { FocusRequester() }
    val focoContenidoInicial = remember { FocusRequester() }
    val restaurador = remember { RestauradorFoco() }
    // El foco guardado solo vale en la sección y pantalla en que se guardó.
    val seccionFoco = "$destinoActual/$seleccionMosaicoAbierta"
    SideEffect { restaurador.seccion = seccionFoco }
    // OK sobre la sección en la que ya estás recupera el foco; Explorar sigue reiniciándose.
    val restaurarAlSolicitar = remember { booleanArrayOf(false) }
    val restaurarFocoContenido: () -> Unit = {
        if (!restaurador.restaurar()) {
            focoContenidoInicial.requestFocus()
        }
    }
    // Una marca por contenido: al cambiar de sección, el nuevo empieza sin foco.
    val contenidoTieneFoco = remember(destinoActual, seleccionMosaicoAbierta) { booleanArrayOf(false) }
    val ventanaEnfocada = LocalWindowInfo.current.isWindowFocused
    var ultimaSolicitudFocoAplicada by remember { mutableIntStateOf(-1) }

    LaunchedEffect(solicitudFocoContenido, ventanaEnfocada) {
        if (!ventanaEnfocada) return@LaunchedEffect
        if (ultimaSolicitudFocoAplicada == solicitudFocoContenido) return@LaunchedEffect
        withFrameNanos { }
        val restaurar = restaurarAlSolicitar[0]
        restaurarAlSolicitar[0] = false
        if (!debePedirFocoContenido(destinoActual, contenidoTieneFoco[0])) {
            ultimaSolicitudFocoAplicada = solicitudFocoContenido
            return@LaunchedEffect
        }
        val restaurado = restaurar && runCatching { restaurador.restaurar() }.getOrDefault(false)
        if (!restaurado && !runCatching { focoContenidoInicial.requestFocus() }.getOrDefault(false)) {
            withFrameNanos { }
            // Si el elemento inicial está fuera de pantalla, vale cualquiera: nunca quedarse sin foco.
            if (!runCatching { focoContenidoInicial.requestFocus() }.getOrDefault(false)) {
                runCatching { focoGrupoContenido.requestFocus() }
            }
        }
        ultimaSolicitudFocoAplicada = solicitudFocoContenido
    }

    // El menú rechaza el foco que no pide el usuario; esta marca cubre la petición explícita.
    val peticionMenu = remember { booleanArrayOf(false) }
    val enfocarMenu: () -> Unit = {
        peticionMenu[0] = true
        try {
            runCatching { focosPorDestino.getValue(estadoNavegacion.destinoActual).requestFocus() }
        } finally {
            peticionMenu[0] = false
        }
    }
    var algoEnfocado by remember { mutableStateOf(true) }
    var rechazosFocoMenu by remember { mutableIntStateOf(0) }
    LaunchedEffect(rechazosFocoMenu) {
        if (rechazosFocoMenu == 0) return@LaunchedEffect
        // Margen para que la pantalla pida su propio foco antes de recuperarlo desde aquí.
        delay(PAUSA_RECUPERAR_FOCO_MS)
        if (debeRecuperarFocoTrasRechazo(algoEnfocado, salirPendiente.value, ventanaEnfocada)) {
            // Suele ser porque terminó el directo enfocado: se va a la tarjeta que ocupa su sitio.
            restaurarAlSolicitar[0] = true
            solicitudFocoContenido++
        }
    }
    val cancelarSalida: () -> Unit = {
        // Primero el foco al menú y luego cerrar el diálogo, para que Inicio no lo recupere entre medias.
        enfocarMenu()
        salirPendiente.value = false
    }
    // Mantener Atrás pulsado no debe encadenar menú y diálogo en una sola pulsación.
    val atrasPermitido: () -> Boolean = {
        val ahora = SystemClock.uptimeMillis()
        val permitido = ahora - ultimoAtrasMs[0] >= PAUSA_ENTRE_ATRAS_MS
        if (permitido) ultimoAtrasMs[0] = ahora
        permitido
    }

    ManejadoresAtrasApp(
        estadoNavegacion = estadoNavegacion,
        seleccionMosaicoAbierta = seleccionMosaicoAbierta,
        focoEnMenu = leerFocoEnMenu,
        salirPendiente = leerSalirPendiente,
        onAtras = { accion ->
            if (atrasPermitido()) {
                when (accion) {
                    AccionAtras.AbrirMenu -> enfocarMenu()
                    AccionAtras.PedirSalida -> salirPendiente.value = true
                    AccionAtras.CancelarSalida -> cancelarSalida()
                }
            }
        },
        onCerrarSeleccionMosaico = {
            seleccionMosaicoAbierta = false
            enfocarBotonMosaicoSiguiendo = true
        },
    )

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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onFocusChanged { algoEnfocado = it.hasFocus },
        ) {
        ModalNavigationDrawer(
            modifier = Modifier.fillMaxSize(),
            drawerState = drawerState,
            scrimBrush = degradadoMenu,
            drawerContent = {
                MenuLateral(
                    destinoActual = destinoActual,
                    focosPorDestino = focosPorDestino,
                    focoContenido = focoGrupoContenido,
                    hayActualizacion = hayActualizacion,
                    onSeleccionarDestino = { destino ->
                        restaurarAlSolicitar[0] = destino == destinoActual && destino != Destino.Explorar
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
                        focoEnMenuEstado.value = tieneFoco
                    },
                    peticionDelUsuario = { peticionMenu[0] },
                    onFocoRechazado = { rechazosFocoMenu++ },
                )
            },
        ) {
            CompositionLocalProvider(LocalRestauradorFoco provides restaurador) {
            key(destinoActual, seleccionMosaicoAbierta) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = dimensiones.anchoMenuCerrado)
                        .onFocusChanged { contenidoTieneFoco[0] = it.hasFocus }
                        .focusRequester(focoGrupoContenido)
                        .focusProperties {
                            onEnter = {
                                if (requestedFocusDirection == FocusDirection.Right) {
                                    restaurarFocoContenido()
                                }
                            }
                        }
                        .focusGroup(),
                ) {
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
                                focoEnMenu = leerFocoEnMenuPantallas,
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
                                onAbrirCanal = { directo ->
                                    abrirPaginaCanal(directo.idCanal)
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
                                    focoEnMenu = leerFocoEnMenuPantallas,
                                    onClickDirecto = { directo ->
                                        context.startActivity(ReproductorActivity.intent(context, directo.login))
                                    },
                                    onMantenerDirecto = { directo ->
                                        abrirPaginaCanal(directo.idCanal)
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
                            focoEnMenu = leerFocoEnMenuPantallas,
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

                            ManejadorAtrasCategoria(
                                categoriaAbierta = categoriaSeleccionada != null,
                                focoEnMenu = leerFocoEnMenuPantallas,
                                onCerrarCategoria = viewModel::cerrarCategoria,
                            )

                            val categoriaActiva = categoriaSeleccionada
                            if (categoriaActiva != null) {
                                PantallaCategoria(
                                    categoria = categoriaActiva,
                                    viewModel = viewModel,
                                    focoInicial = focoContenidoInicial,
                                    focoEnMenu = leerFocoEnMenuPantallas,
                                    onClickDirecto = { directo ->
                                        context.startActivity(ReproductorActivity.intent(context, directo.login))
                                    },
                                    onMantenerDirecto = { directo ->
                                        abrirPaginaCanal(directo.idCanal)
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
                                    focoEnMenu = leerFocoEnMenuPantallas,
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
                                focoEnMenu = leerFocoEnMenuPantallas,
                                onClickCanalEnVivo = { canal ->
                                    context.startActivity(ReproductorActivity.intent(context, canal.login))
                                },
                                onAbrirPaginaCanal = { canal ->
                                    abrirPaginaCanal(canal.id)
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
        DialogoSalir(
            visible = leerSalirPendiente,
            onCancelar = cancelarSalida,
            onAtras = { if (atrasPermitido()) cancelarSalida() },
            onAceptar = {
                salirPendiente.value = false
                context.buscarActividad()?.finish()
            },
        )
        }
    }
}

@Composable
private fun ManejadoresAtrasApp(
    estadoNavegacion: EstadoNavegacion,
    seleccionMosaicoAbierta: Boolean,
    focoEnMenu: () -> Boolean,
    salirPendiente: () -> Boolean,
    onAtras: (AccionAtras) -> Unit,
    onCerrarSeleccionMosaico: () -> Unit,
) {
    val enMenu = focoEnMenu()
    BackHandler {
        onAtras(
            estadoNavegacion.atras(
                focoEnMenu = focoEnMenu(),
                dialogoSalirAbierto = salirPendiente(),
            ),
        )
    }

    BackHandler(enabled = !enMenu && !salirPendiente() && seleccionMosaicoAbierta) {
        onCerrarSeleccionMosaico()
    }
}

@Composable
private fun ManejadorAtrasCategoria(
    categoriaAbierta: Boolean,
    focoEnMenu: () -> Boolean,
    onCerrarCategoria: () -> Unit,
) {
    BackHandler(enabled = !focoEnMenu() && categoriaAbierta) {
        onCerrarCategoria()
    }
}
