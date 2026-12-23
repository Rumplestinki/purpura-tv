package dev.purpura.tv.ui.ajustes

import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.avisos.PreferenciaAvisosDirecto
import dev.purpura.tv.datos.chat.PreferenciaGifChat
import dev.purpura.tv.datos.chat.PreferenciaHistorialChat
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.TamanoInterfaz
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoApp
import dev.purpura.tv.ui.theme.AlmacenApariencia
import dev.purpura.tv.ui.theme.EstadoApariencia
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import kotlin.reflect.KClass

@Composable
fun PantallaAjustes(
    gestorSesion: GestorSesion,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
) {
    val estado by gestorSesion.estado.collectAsState()
    val contexto = LocalContext.current
    val app = contexto.applicationContext as? PurpuraApp
    val almacenApariencia = remember(contexto) { AlmacenApariencia.obtener(contexto) }
    val apariencia by almacenApariencia.apariencia.collectAsState()
    val preferenciaHistorial = remember(contexto) {
        app?.preferenciaHistorialChat ?: PreferenciaHistorialChat(contexto)
    }
    var historialActivado by remember { mutableStateOf(preferenciaHistorial.activado()) }
    val preferenciaGif = remember(contexto) { app?.preferenciaGifChat ?: PreferenciaGifChat(contexto) }
    val gifAnimados by preferenciaGif.animados.collectAsState()
    val preferenciaAvisos = remember(contexto) {
        app?.preferenciaAvisosDirecto ?: PreferenciaAvisosDirecto(contexto)
    }
    var avisosActivados by remember { mutableStateOf(preferenciaAvisos.activado()) }
    val preferenciaMenosRetraso = remember(contexto) { PreferenciaMenosRetraso(contexto) }
    var menosRetraso by remember { mutableStateOf(preferenciaMenosRetraso.activado()) }

    val (acercaDe, accionesAcercaDe) = rememberAcercaDe()

    ContenidoAjustes(
        estado = estado,
        acercaDe = acercaDe,
        accionesAcercaDe = accionesAcercaDe,
        onIniciarSesion = { gestorSesion.iniciarSesion() },
        onCancelarInicio = { gestorSesion.cancelarInicio() },
        onCerrarSesion = { gestorSesion.cerrarSesion() },
        onReintentar = { gestorSesion.iniciarSesion() },
        onReintentarConexion = { gestorSesion.reintentarConexion() },
        apariencia = apariencia,
        onSeleccionarAcento = almacenApariencia::guardarAcento,
        onSeleccionarTamano = almacenApariencia::guardarTamanoInterfaz,
        onCambiarFondoOled = almacenApariencia::guardarFondoNegroOled,
        historialActivado = historialActivado,
        onCambiarHistorial = { nuevo ->
            preferenciaHistorial.guardar(nuevo)
            historialActivado = nuevo
        },
        gifAnimados = valorInterruptorGif(gifAnimados, Build.VERSION.SDK_INT),
        onCambiarGifAnimados = preferenciaGif::guardar,
        avisosActivados = avisosActivados,
        onCambiarAvisos = { nuevo ->
            preferenciaAvisos.guardar(nuevo)
            avisosActivados = nuevo
        },
        menosRetraso = menosRetraso,
        onCambiarMenosRetraso = { nuevo ->
            preferenciaMenosRetraso.guardar(nuevo)
            menosRetraso = nuevo
        },
        focoInicial = focoInicial,
        focoEnMenu = focoEnMenu,
        modifier = modifier,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContenidoAjustes(
    estado: EstadoSesion,
    onIniciarSesion: () -> Unit,
    onCancelarInicio: () -> Unit,
    onCerrarSesion: () -> Unit,
    onReintentar: () -> Unit,
    onReintentarConexion: () -> Unit = {},
    apariencia: EstadoApariencia = EstadoApariencia(),
    onSeleccionarAcento: (AcentoApp) -> Unit = {},
    onSeleccionarTamano: (TamanoInterfaz) -> Unit = {},
    onCambiarFondoOled: (Boolean) -> Unit = {},
    historialActivado: Boolean = true,
    onCambiarHistorial: (Boolean) -> Unit = {},
    gifAnimados: Boolean? = false,
    onCambiarGifAnimados: (Boolean) -> Unit = {},
    avisosActivados: Boolean = true,
    onCambiarAvisos: (Boolean) -> Unit = {},
    menosRetraso: Boolean = true,
    onCambiarMenosRetraso: (Boolean) -> Unit = {},
    acercaDe: EstadoAcercaDe = EstadoAcercaDe(),
    accionesAcercaDe: AccionesAcercaDe = AccionesAcercaDe(),
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    modifier: Modifier = Modifier,
) {
    val onCerrarSesionActual by rememberUpdatedState(onCerrarSesion)
    val controladorCierre = remember {
        ControladorCierreSesion(onCerrarSesionConfirmado = { onCerrarSesionActual() })
    }
    val mostrandoDialogoCierre by controladorCierre.mostrandoDialogo.collectAsState()
    var dialogoEstuvoAbierto by remember { mutableStateOf(false) }

    val focoCuenta = remember { FocusRequester() }
    val focosColores = remember { AcentoApp.entries.associateWith { FocusRequester() } }
    val focoColorElegido = focosColores.getValue(apariencia.acento)
    val focosTamanos = remember { TamanoInterfaz.entries.associateWith { FocusRequester() } }
    val focoTamanoElegido = focosTamanos.getValue(apariencia.tamanoInterfaz)
    val focoInterruptorOled = remember { FocusRequester() }
    val focoInterruptorHistorial = remember { FocusRequester() }
    val focoInterruptorGif = remember { FocusRequester() }
    val focoInterruptorMenosRetraso = remember { FocusRequester() }
    val focoInterruptorAvisos = remember { FocusRequester() }
    val focosAcercaDe = remember { FocosAcercaDe() }

    var ultimoFoco by remember { mutableStateOf<FocoAjustes?>(null) }
    val ultimoFocoActual by rememberUpdatedState(ultimoFoco)
    val focoColorElegidoActual by rememberUpdatedState(focoColorElegido)
    val focoTamanoElegidoActual by rememberUpdatedState(focoTamanoElegido)
    val focoPorDefectoActual by rememberUpdatedState(
        if (estado is EstadoSesion.Conectado) focoColorElegido else focoCuenta,
    )
    var estadoAnterior by remember { mutableStateOf(estado::class) }

    // El botón de la sección Cuenta solo admite foco cuando ya está colocado: al entrar en Ajustes
    // (o al cambiar de sección) el foco se pide antes de la primera colocación y se pierde, y cae
    // en el primer elemento enfocable. Se guarda para qué estado ya está colocado y, si el foco
    // se pidió antes, se repite en cuanto el botón avisa de su posición.
    var cuentaColocadaEn by remember { mutableStateOf<KClass<out EstadoSesion>?>(null) }
    val cuentaListaActual by rememberUpdatedState(cuentaColocadaEn == estado::class)
    val estadoActual by rememberUpdatedState(estado)
    val hayActualizacionActual by rememberUpdatedState(acercaDe.busqueda is BusquedaActualizacion.Disponible)
    var focoPendiente by remember { mutableStateOf(false) }

    LaunchedEffect(focoPendiente, cuentaColocadaEn, estado::class) {
        if (focoPendiente && cuentaColocadaEn == estado::class) {
            focoPendiente = false
            // Si mientras tanto se conectó, toca el color elegido y no «Cerrar sesión».
            pedirFoco(focoPorDefectoActual)
        }
    }

    // Se mira al componer: después, el botón que tenía el foco ya ha desaparecido.
    val focoEnMenuAlCambiar = remember(estado::class) {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    val focoEnCuentaAlCambiar = remember(estado::class) {
        Snapshot.withoutReadObservation { ultimoFoco == null || ultimoFoco == FocoAjustes.CUENTA }
    }
    LaunchedEffect(estado::class) {
        if (estado !is EstadoSesion.Conectado) {
            controladorCierre.cancelar()
        }
        val estadoPrevio = estadoAnterior
        estadoAnterior = estado::class
        if (estadoPrevio == estado::class) {
            // Al entrar en Ajustes: lo ha pedido la persona desde el menú.
            pedirFoco(focoInicial)
            return@LaunchedEffect
        }
        if (focoEnCuentaAlCambiar) {
            ultimoFoco = null
        }
        when (decidirFocoAlCambiarSesion(estadoPrevio, estado, focoEnMenuAlCambiar, focoEnCuentaAlCambiar)) {
            FocoTrasCambioSesion.NINGUNO -> Unit
            // El foco del grupo ya está dentro (en el botón que desaparece): no basta pedírselo al grupo.
            FocoTrasCambioSesion.COLOR_ELEGIDO -> {
                if (!pedirFoco(focoColorElegidoActual)) focoPendiente = true
            }
            FocoTrasCambioSesion.CUENTA -> {
                pedirFoco(focoInicial)
                focoPendiente = true
            }
        }
    }

    LaunchedEffect(mostrandoDialogoCierre) {
        if (mostrandoDialogoCierre) {
            dialogoEstuvoAbierto = true
        } else if (dialogoEstuvoAbierto) {
            dialogoEstuvoAbierto = false
            pedirFoco(focoCuenta)
        }
    }

    val dimensiones = LocalDimensionesPantalla.current
    val scrollState = rememberScrollState()
    var solicitudScrollArriba by remember { mutableIntStateOf(0) }
    var coordsViewport by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var coordsControlCuenta by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val densidad = LocalDensity.current
    val margenScrollPx = with(densidad) { 20.dp.toPx() }
    val margenBordeFocoPx = with(densidad) { 4.dp.toPx() }
    val bringIntoViewAjustes = remember(margenScrollPx) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float,
            ): Float = calcularDesplazamientoAjustes(
                offset = offset,
                size = size,
                containerSize = containerSize,
                margen = margenScrollPx,
            )
        }
    }

    LaunchedEffect(solicitudScrollArriba) {
        if (solicitudScrollArriba > 0 && scrollState.value > 0) {
            withFrameNanos { }
            val viewport = coordsViewport
            val control = coordsControlCuenta
            if (
                ultimoFocoActual == FocoAjustes.CUENTA &&
                viewport != null && viewport.isAttached &&
                control != null && control.isAttached
            ) {
                val rectEnViewport = viewport.localBoundingBoxOf(control, clipBounds = false)
                val scrollActual = scrollState.value
                val debeSubir = debeSubirAlTopeAjustes(
                    scrollActual = scrollActual,
                    topControlEnScrollCero = rectEnViewport.top + scrollActual,
                    bottomControlEnScrollCero = rectEnViewport.bottom + scrollActual,
                    altoViewport = viewport.size.height.toFloat(),
                    margenInferior = margenBordeFocoPx,
                )
                if (debeSubir) {
                    scrollState.animateScrollTo(0)
                }
            }
        }
    }

    val registrarFocoCuenta: () -> Unit = {
        ultimoFoco = FocoAjustes.CUENTA
        if (scrollState.value > 0) {
            solicitudScrollArriba++
        }
    }
    val registrarPosicionCuenta: (LayoutCoordinates) -> Unit = { coords ->
        coordsControlCuenta = coords
        if (coords.isAttached && cuentaColocadaEn != estadoActual::class) {
            cuentaColocadaEn = estadoActual::class
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coordsViewport = it }
                .focusRequester(focoInicial)
                .focusProperties {
                    onEnter = {
                        val destino = when (ultimoFocoActual) {
                            FocoAjustes.CUENTA -> focoCuenta
                            FocoAjustes.COLOR_ELEGIDO -> focoColorElegidoActual
                            FocoAjustes.TAMANO_ELEGIDO -> focoTamanoElegidoActual
                            FocoAjustes.INTERRUPTOR_OLED -> focoInterruptorOled
                            FocoAjustes.INTERRUPTOR_HISTORIAL -> focoInterruptorHistorial
                            FocoAjustes.INTERRUPTOR_GIF -> focoInterruptorGif
                            FocoAjustes.INTERRUPTOR_MENOS_RETRASO -> focoInterruptorMenosRetraso
                            FocoAjustes.INTERRUPTOR_AVISOS -> focoInterruptorAvisos
                            FocoAjustes.BOTON_ACTUALIZAR -> focosAcercaDe.boton
                            // Sin versión disponible el botón no existe: se cae en «Buscar actualizaciones».
                            FocoAjustes.BOTON_INSTALAR ->
                                if (hayActualizacionActual) focosAcercaDe.actualizar else focosAcercaDe.boton
                            FocoAjustes.INTERRUPTOR_ACTUALIZACIONES -> focosAcercaDe.interruptor
                            null -> focoPorDefectoActual
                        }
                        if (destino === focoCuenta && !cuentaListaActual) {
                            // Aún sin colocar: se enfoca al colocarse, sin dejar que caiga en otro elemento.
                            focoPendiente = true
                            cancelFocusChange()
                        } else if (!pedirFoco(destino) && !pedirFoco(focoPorDefectoActual)) {
                            // Si nadie lo acepta, Compose elegiría el primer botón: «Cerrar sesión».
                            focoPendiente = true
                            cancelFocusChange()
                        }
                    }
                }
                .focusGroup(),
            colors = SurfaceDefaults.colors(
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ),
        ) {
            CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewAjustes) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(
                            horizontal = dimensiones.margenHorizontal,
                            vertical = dimensiones.margenVertical,
                        ),
                    verticalArrangement = Arrangement.Top,
                ) {
                    Text(
                        text = stringResource(R.string.nav_ajustes),
                        style = MaterialTheme.typography.headlineLarge.escalar(dimensiones.escalaTitulos),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.sesion_seccion_cuenta),
                        style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = SurfaceDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onBackground,
                        ),
                    ) {
                        Box(modifier = Modifier.padding(dimensiones.paddingPanel)) {
                            SeccionCuenta(
                                estado = estado,
                                onIniciarSesion = onIniciarSesion,
                                onCancelarInicio = onCancelarInicio,
                                onSolicitarCerrarSesion = controladorCierre::solicitarCierre,
                                onReintentar = onReintentar,
                                onReintentarConexion = onReintentarConexion,
                                focoCuenta = focoCuenta,
                                focoAbajo = focoColorElegido,
                                onEnfocado = registrarFocoCuenta,
                                onPosicionado = registrarPosicionCuenta,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))

                    SeccionApariencia(
                        apariencia = apariencia,
                        focoCuenta = focoCuenta,
                        focosColores = focosColores,
                        focoInterruptorOled = focoInterruptorOled,
                        focosTamanos = focosTamanos,
                        onSeleccionarAcento = onSeleccionarAcento,
                        onSeleccionarTamano = onSeleccionarTamano,
                        onCambiarFondoOled = onCambiarFondoOled,
                        focoAbajoOled = focoInterruptorHistorial,
                        onFocoColor = { ultimoFoco = FocoAjustes.COLOR_ELEGIDO },
                        onFocoTamano = { ultimoFoco = FocoAjustes.TAMANO_ELEGIDO },
                        onFocoOled = { ultimoFoco = FocoAjustes.INTERRUPTOR_OLED },
                    )

                    Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))

                    SeccionChat(
                        historialActivado = historialActivado,
                        gifAnimados = gifAnimados,
                        focoInterruptor = focoInterruptorHistorial,
                        focoInterruptorGif = focoInterruptorGif,
                        focoArriba = focoInterruptorOled,
                        focoAbajo = focoInterruptorMenosRetraso,
                        onCambiarHistorial = onCambiarHistorial,
                        onCambiarGifAnimados = onCambiarGifAnimados,
                        onEnfocado = { ultimoFoco = FocoAjustes.INTERRUPTOR_HISTORIAL },
                        onEnfocadoGif = { ultimoFoco = FocoAjustes.INTERRUPTOR_GIF },
                    )

                    Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))

                    SeccionReproductor(
                        menosRetraso = menosRetraso,
                        focoInterruptor = focoInterruptorMenosRetraso,
                        focoArriba = if (gifAnimados != null) focoInterruptorGif else focoInterruptorHistorial,
                        focoAbajo = focoInterruptorAvisos,
                        onCambiarMenosRetraso = onCambiarMenosRetraso,
                        onEnfocado = { ultimoFoco = FocoAjustes.INTERRUPTOR_MENOS_RETRASO },
                    )

                    Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))

                    SeccionAvisos(
                        avisosActivados = avisosActivados,
                        focoInterruptor = focoInterruptorAvisos,
                        focoArriba = focoInterruptorMenosRetraso,
                        onCambiarAvisos = onCambiarAvisos,
                        onEnfocado = { ultimoFoco = FocoAjustes.INTERRUPTOR_AVISOS },
                        modifier = Modifier.abajoVaA(focosAcercaDe.boton),
                    )

                    Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))

                    SeccionAcercaDe(
                        estado = acercaDe,
                        acciones = accionesAcercaDe,
                        focos = focosAcercaDe,
                        focoArriba = focoInterruptorAvisos,
                        onFocoBoton = { ultimoFoco = FocoAjustes.BOTON_ACTUALIZAR },
                        onFocoActualizar = { ultimoFoco = FocoAjustes.BOTON_INSTALAR },
                        onFocoInterruptor = { ultimoFoco = FocoAjustes.INTERRUPTOR_ACTUALIZACIONES },
                    )
                }
            }
        }

        if (mostrandoDialogoCierre) {
            DialogoCerrarSesion(
                onCancelar = controladorCierre::cancelar,
                onConfirmar = controladorCierre::confirmar,
            )
        }
    }
}

/** Al quedar conectado el foco va al color elegido, como al entrar en Ajustes con sesión. */
internal fun debeEnfocarColorAlConectar(anterior: KClass<out EstadoSesion>, actual: EstadoSesion): Boolean =
    actual is EstadoSesion.Conectado && anterior != EstadoSesion.Conectado::class

internal enum class FocoTrasCambioSesion { NINGUNO, COLOR_ELEGIDO, CUENTA }

/**
 * Cuando la sesión cambia sola, el foco solo se mueve si estaba en la sección Cuenta, cuyo botón
 * desaparece. En el menú, en el diálogo de salir o en otro ajuste, se queda donde está.
 */
internal fun decidirFocoAlCambiarSesion(
    anterior: KClass<out EstadoSesion>,
    actual: EstadoSesion,
    focoEnMenu: Boolean,
    focoEnCuenta: Boolean,
): FocoTrasCambioSesion = when {
    anterior == actual::class || focoEnMenu || !focoEnCuenta -> FocoTrasCambioSesion.NINGUNO
    debeEnfocarColorAlConectar(anterior, actual) -> FocoTrasCambioSesion.COLOR_ELEGIDO
    else -> FocoTrasCambioSesion.CUENTA
}

private fun pedirFoco(foco: FocusRequester): Boolean =
    runCatching { foco.requestFocus() }.getOrDefault(false)

private enum class FocoAjustes {
    CUENTA,
    COLOR_ELEGIDO,
    TAMANO_ELEGIDO,
    INTERRUPTOR_OLED,
    INTERRUPTOR_HISTORIAL,
    INTERRUPTOR_GIF,
    INTERRUPTOR_MENOS_RETRASO,
    INTERRUPTOR_AVISOS,
    BOTON_ACTUALIZAR,
    BOTON_INSTALAR,
    INTERRUPTOR_ACTUALIZACIONES,
}

internal fun debeSubirAlTopeAjustes(
    scrollActual: Int,
    topControlEnScrollCero: Float,
    bottomControlEnScrollCero: Float,
    altoViewport: Float,
    margenInferior: Float = 0f,
): Boolean {
    if (scrollActual <= 0) return false
    if (altoViewport <= 0f) return false
    if (bottomControlEnScrollCero <= topControlEnScrollCero) return false
    val margenSeguro = margenInferior.coerceAtLeast(0f)
    return topControlEnScrollCero >= 0f &&
        bottomControlEnScrollCero <= altoViewport - margenSeguro
}

internal fun calcularDesplazamientoAjustes(
    offset: Float,
    size: Float,
    containerSize: Float,
    margen: Float = 0f,
): Float {
    if (containerSize <= 0f) return 0f
    if (size >= containerSize) {
        return when {
            offset > 0f -> offset
            offset + size < containerSize -> (offset + size) - containerSize
            else -> 0f
        }
    }
    val margenEfectivo = margen.coerceIn(0f, ((containerSize - size) / 2f).coerceAtLeast(0f))
    val limiteSuperior = margenEfectivo
    val limiteInferior = containerSize - margenEfectivo
    return when {
        offset < limiteSuperior -> offset - limiteSuperior
        offset + size > limiteInferior -> (offset + size) - limiteInferior
        else -> 0f
    }
}

@Preview(
    name = "Ajustes sin sesión 1080p",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewAjustesSinSesion1080p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            ContenidoAjustes(
                estado = EstadoSesion.SinSesion(),
                onIniciarSesion = {},
                onCancelarInicio = {},
                onCerrarSesion = {},
                onReintentar = {},
            )
        }
    }
}

@Preview(
    name = "Ajustes esperando aprobación 720p fontScale 1.3",
    widthDp = 640,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewAjustesEsperandoAprobacion720p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            ContenidoAjustes(
                estado = EstadoSesion.EsperandoAprobacion(
                    codigoUsuario = "DEMO-1234",
                    urlVerificacion = "https://example.invalid/activate",
                    expiraEnSeg = 600,
                    caducaEnMs = SystemClock.elapsedRealtime() + 600_000L,
                ),
                onIniciarSesion = {},
                onCancelarInicio = {},
                onCerrarSesion = {},
                onReintentar = {},
            )
        }
    }
}

@Preview(
    name = "Ajustes pidiendo el código 720p fontScale 1.3",
    widthDp = 640,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewAjustesPidiendoCodigo720p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            ContenidoAjustes(
                estado = EstadoSesion.PidiendoCodigo,
                onIniciarSesion = {},
                onCancelarInicio = {},
                onCerrarSesion = {},
                onReintentar = {},
            )
        }
    }
}
