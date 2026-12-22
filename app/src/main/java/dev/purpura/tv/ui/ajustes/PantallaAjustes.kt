package dev.purpura.tv.ui.ajustes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.chat.PreferenciaHistorialChat
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoApp
import dev.purpura.tv.ui.theme.AlmacenApariencia
import dev.purpura.tv.ui.theme.EstadoApariencia
import kotlinx.coroutines.delay
import java.util.Locale

private val ColorAviso = Color(0xFFFFB74D)
private val ColorError = Color(0xFFFF8A80)

@Composable
fun PantallaAjustes(
    gestorSesion: GestorSesion,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
) {
    val estado by gestorSesion.estado.collectAsState()
    val contexto = LocalContext.current
    val almacenApariencia = remember(contexto) { AlmacenApariencia.obtener(contexto) }
    val apariencia by almacenApariencia.apariencia.collectAsState()
    val preferenciaHistorial = remember(contexto) { PreferenciaHistorialChat(contexto) }
    var historialActivado by remember { mutableStateOf(preferenciaHistorial.activado()) }

    ContenidoAjustes(
        estado = estado,
        onIniciarSesion = { gestorSesion.iniciarSesion() },
        onCancelarInicio = { gestorSesion.cancelarInicio() },
        onCerrarSesion = { gestorSesion.cerrarSesion() },
        onReintentar = { gestorSesion.iniciarSesion() },
        apariencia = apariencia,
        onSeleccionarAcento = almacenApariencia::guardarAcento,
        onCambiarFondoOled = almacenApariencia::guardarFondoNegroOled,
        historialActivado = historialActivado,
        onCambiarHistorial = { nuevo ->
            preferenciaHistorial.guardar(nuevo)
            historialActivado = nuevo
        },
        focoInicial = focoInicial,
        modifier = modifier,
    )
}

@Composable
fun ContenidoAjustes(
    estado: EstadoSesion,
    onIniciarSesion: () -> Unit,
    onCancelarInicio: () -> Unit,
    onCerrarSesion: () -> Unit,
    onReintentar: () -> Unit,
    apariencia: EstadoApariencia = EstadoApariencia(),
    onSeleccionarAcento: (AcentoApp) -> Unit = {},
    onCambiarFondoOled: (Boolean) -> Unit = {},
    historialActivado: Boolean = true,
    onCambiarHistorial: (Boolean) -> Unit = {},
    focoInicial: FocusRequester = remember { FocusRequester() },
    modifier: Modifier = Modifier,
) {
    val onCerrarSesionActual by rememberUpdatedState(onCerrarSesion)
    val controladorCierre = remember {
        ControladorCierreSesion(onCerrarSesionConfirmado = { onCerrarSesionActual() })
    }
    val mostrandoDialogoCierre by controladorCierre.mostrandoDialogo.collectAsState()
    var dialogoEstuvoAbierto by remember { mutableStateOf(false) }

    val focosColores = remember { AcentoApp.entries.associateWith { FocusRequester() } }
    val focoPrimerColor = focosColores.getValue(AcentoApp.entries.first())
    val focoInterruptorOled = remember { FocusRequester() }
    val focoInterruptorHistorial = remember { FocusRequester() }

    LaunchedEffect(estado::class) {
        if (estado !is EstadoSesion.Conectado) {
            controladorCierre.cancelar()
        }
        runCatching { focoInicial.requestFocus() }
    }

    LaunchedEffect(mostrandoDialogoCierre) {
        if (mostrandoDialogoCierre) {
            dialogoEstuvoAbierto = true
        } else if (dialogoEstuvoAbierto) {
            dialogoEstuvoAbierto = false
            runCatching { focoInicial.requestFocus() }
        }
    }

    val dimensiones = LocalDimensionesPantalla.current

    Box(modifier = modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            colors = SurfaceDefaults.colors(
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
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
                        when (estado) {
                            EstadoSesion.Restaurando -> SeccionRestaurando(
                                focoInicial = focoInicial,
                                focoAbajo = focoPrimerColor,
                            )

                            is EstadoSesion.SinSesion -> SeccionSinSesion(
                                mensaje = estado.mensaje,
                                onIniciarSesion = onIniciarSesion,
                                focoInicial = focoInicial,
                                focoAbajo = focoPrimerColor,
                            )

                            is EstadoSesion.EsperandoAprobacion -> SeccionEsperandoAprobacion(
                                estado = estado,
                                onCancelar = onCancelarInicio,
                                focoInicial = focoInicial,
                                focoAbajo = focoPrimerColor,
                            )

                            is EstadoSesion.Conectado -> SeccionConectado(
                                login = estado.login,
                                onSolicitarCerrarSesion = controladorCierre::solicitarCierre,
                                focoInicial = focoInicial,
                                focoAbajo = focoPrimerColor,
                            )

                            is EstadoSesion.Error -> SeccionError(
                                mensaje = estado.mensaje,
                                onReintentar = onReintentar,
                                focoInicial = focoInicial,
                                focoAbajo = focoPrimerColor,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))

                SeccionApariencia(
                    apariencia = apariencia,
                    focoCuenta = focoInicial,
                    focosColores = focosColores,
                    focoInterruptorOled = focoInterruptorOled,
                    onSeleccionarAcento = onSeleccionarAcento,
                    onCambiarFondoOled = onCambiarFondoOled,
                    focoAbajoOled = focoInterruptorHistorial,
                )

                Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))

                SeccionChat(
                    historialActivado = historialActivado,
                    focoInterruptor = focoInterruptorHistorial,
                    focoArriba = focoInterruptorOled,
                    onCambiarHistorial = onCambiarHistorial,
                )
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

@Composable
private fun SeccionRestaurando(
    focoInicial: FocusRequester,
    focoAbajo: FocusRequester,
) {
    Box(
        modifier = Modifier
            .focusRequester(focoInicial)
            .focusProperties { down = focoAbajo }
            .focusable(),
    ) {
        Text(
            text = stringResource(R.string.sesion_restaurando),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SeccionSinSesion(
    mensaje: String?,
    onIniciarSesion: () -> Unit,
    focoInicial: FocusRequester,
    focoAbajo: FocusRequester,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.sesion_descripcion_sin_sesion),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!mensaje.isNullOrBlank()) {
            Text(
                text = mensaje,
                style = MaterialTheme.typography.bodyLarge,
                color = ColorAviso,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        BotonAjustes(
            texto = stringResource(R.string.sesion_iniciar),
            onClick = onIniciarSesion,
            focoRequester = focoInicial,
            focoAbajo = focoAbajo,
        )
    }
}

@Composable
private fun SeccionEsperandoAprobacion(
    estado: EstadoSesion.EsperandoAprobacion,
    onCancelar: () -> Unit,
    focoInicial: FocusRequester,
    focoAbajo: FocusRequester,
) {
    var segundosRestantes by remember(estado.codigoUsuario, estado.expiraEnSeg) {
        mutableIntStateOf(estado.expiraEnSeg.coerceAtLeast(0))
    }

    LaunchedEffect(estado.codigoUsuario, estado.expiraEnSeg) {
        while (segundosRestantes > 0) {
            delay(1_000L)
            segundosRestantes = (segundosRestantes - 1).coerceAtLeast(0)
        }
    }

    val dimensiones = LocalDimensionesPantalla.current
    if (dimensiones.ajustesEnColumna) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(dimensiones.espaciadoSecciones),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CodigoQr(
                contenido = estado.urlVerificacion,
                tamano = dimensiones.tamanoQr,
            )
            DetalleAprobacion(
                codigoUsuario = estado.codigoUsuario,
                segundosRestantes = segundosRestantes,
                onCancelar = onCancelar,
                focoInicial = focoInicial,
                focoAbajo = focoAbajo,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(dimensiones.paddingPanel),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodigoQr(
                contenido = estado.urlVerificacion,
                tamano = dimensiones.tamanoQr,
            )
            DetalleAprobacion(
                codigoUsuario = estado.codigoUsuario,
                segundosRestantes = segundosRestantes,
                onCancelar = onCancelar,
                focoInicial = focoInicial,
                focoAbajo = focoAbajo,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DetalleAprobacion(
    codigoUsuario: String,
    segundosRestantes: Int,
    onCancelar: () -> Unit,
    focoInicial: FocusRequester,
    focoAbajo: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.sesion_instruccion_qr),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = codigoUsuario,
            fontSize = (40f * dimensiones.escalaTitulos).sp,
            lineHeight = (46f * dimensiones.escalaTitulos).sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = stringResource(R.string.sesion_instruccion_activar),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(
                R.string.sesion_expira_en,
                formatearCuentaAtras(segundosRestantes),
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.secondary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        BotonAjustes(
            texto = stringResource(R.string.sesion_cancelar),
            onClick = onCancelar,
            focoRequester = focoInicial,
            focoAbajo = focoAbajo,
        )
    }
}

@Composable
private fun SeccionConectado(
    login: String,
    onSolicitarCerrarSesion: () -> Unit,
    focoInicial: FocusRequester,
    focoAbajo: FocusRequester,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Column(
        verticalArrangement = Arrangement.spacedBy(dimensiones.espaciadoSecciones),
    ) {
        Text(
            text = stringResource(R.string.sesion_conectado_como, login),
            style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        BotonAjustes(
            texto = stringResource(R.string.sesion_cerrar),
            onClick = onSolicitarCerrarSesion,
            focoRequester = focoInicial,
            focoAbajo = focoAbajo,
        )
    }
}

@Composable
private fun SeccionError(
    mensaje: String,
    onReintentar: () -> Unit,
    focoInicial: FocusRequester,
    focoAbajo: FocusRequester,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = mensaje,
            style = MaterialTheme.typography.bodyLarge,
            color = ColorError,
        )
        BotonAjustes(
            texto = stringResource(R.string.sesion_reintentar),
            onClick = onReintentar,
            focoRequester = focoInicial,
            focoAbajo = focoAbajo,
        )
    }
}

@Composable
private fun BotonAjustes(
    texto: String,
    onClick: () -> Unit,
    focoRequester: FocusRequester,
    focoAbajo: FocusRequester,
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .focusRequester(focoRequester)
            .focusProperties { down = focoAbajo },
        colors = ButtonDefaults.colors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            focusedContainerColor = MaterialTheme.colorScheme.secondary,
            focusedContentColor = MaterialTheme.colorScheme.onSecondary,
        ),
        scale = ButtonDefaults.scale(focusedScale = 1.06f),
        border = ButtonDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
            ),
        ),
    ) {
        Text(
            text = texto,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

internal fun formatearCuentaAtras(segundosTotales: Int): String {
    val seguro = segundosTotales.coerceAtLeast(0)
    val minutos = seguro / 60
    val segundos = seguro % 60
    return String.format(Locale.US, "%02d:%02d", minutos, segundos)
}
