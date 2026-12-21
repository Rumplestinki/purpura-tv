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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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

    ContenidoAjustes(
        estado = estado,
        onIniciarSesion = { gestorSesion.iniciarSesion() },
        onCancelarInicio = { gestorSesion.cancelarInicio() },
        onCerrarSesion = { gestorSesion.cerrarSesion() },
        onReintentar = { gestorSesion.iniciarSesion() },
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
    focoInicial: FocusRequester = remember { FocusRequester() },
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(estado::class) {
        runCatching { focoInicial.requestFocus() }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        colors = SurfaceDefaults.colors(
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.Top,
        ) {
            Text(
                text = stringResource(R.string.nav_ajustes),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.sesion_seccion_cuenta),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.secondary,
            )
            Spacer(modifier = Modifier.height(24.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = SurfaceDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ),
            ) {
                Box(modifier = Modifier.padding(32.dp)) {
                    when (estado) {
                        EstadoSesion.Restaurando -> SeccionRestaurando(
                            focoInicial = focoInicial,
                        )

                        is EstadoSesion.SinSesion -> SeccionSinSesion(
                            mensaje = estado.mensaje,
                            onIniciarSesion = onIniciarSesion,
                            focoInicial = focoInicial,
                        )

                        is EstadoSesion.EsperandoAprobacion -> SeccionEsperandoAprobacion(
                            estado = estado,
                            onCancelar = onCancelarInicio,
                            focoInicial = focoInicial,
                        )

                        is EstadoSesion.Conectado -> SeccionConectado(
                            login = estado.login,
                            onCerrarSesion = onCerrarSesion,
                            focoInicial = focoInicial,
                        )

                        is EstadoSesion.Error -> SeccionError(
                            mensaje = estado.mensaje,
                            onReintentar = onReintentar,
                            focoInicial = focoInicial,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeccionRestaurando(
    focoInicial: FocusRequester,
) {
    Box(
        modifier = Modifier
            .focusRequester(focoInicial)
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
        )
    }
}

@Composable
private fun SeccionEsperandoAprobacion(
    estado: EstadoSesion.EsperandoAprobacion,
    onCancelar: () -> Unit,
    focoInicial: FocusRequester,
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

    Row(
        horizontalArrangement = Arrangement.spacedBy(36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodigoQr(
            contenido = estado.urlVerificacion,
            tamano = 224.dp,
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.sesion_instruccion_qr),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = estado.codigoUsuario,
                fontSize = 40.sp,
                lineHeight = 46.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 4.sp,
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
            )
        }
    }
}

@Composable
private fun SeccionConectado(
    login: String,
    onCerrarSesion: () -> Unit,
    focoInicial: FocusRequester,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = stringResource(R.string.sesion_conectado_como, login),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        BotonAjustes(
            texto = stringResource(R.string.sesion_cerrar),
            onClick = onCerrarSesion,
            focoRequester = focoInicial,
        )
    }
}

@Composable
private fun SeccionError(
    mensaje: String,
    onReintentar: () -> Unit,
    focoInicial: FocusRequester,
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
        )
    }
}

@Composable
private fun BotonAjustes(
    texto: String,
    onClick: () -> Unit,
    focoRequester: FocusRequester,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.focusRequester(focoRequester),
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
