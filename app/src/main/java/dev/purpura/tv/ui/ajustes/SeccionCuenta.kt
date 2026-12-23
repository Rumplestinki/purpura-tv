package dev.purpura.tv.ui.ajustes

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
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
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import kotlinx.coroutines.delay
import java.util.Locale

private val ColorAviso = Color(0xFFFFB74D)
private val ColorError = Color(0xFFFF8A80)

/** Contenido del panel «Cuenta de Twitch»: cada estado tiene un único elemento con foco, [focoCuenta]. */
@Composable
internal fun SeccionCuenta(
    estado: EstadoSesion,
    onIniciarSesion: () -> Unit,
    onCancelarInicio: () -> Unit,
    onSolicitarCerrarSesion: () -> Unit,
    onReintentar: () -> Unit,
    onReintentarConexion: () -> Unit,
    focoCuenta: FocusRequester,
    focoAbajo: FocusRequester,
    onEnfocado: () -> Unit,
    onPosicionado: (LayoutCoordinates) -> Unit,
) {
    when (estado) {
        EstadoSesion.Restaurando -> SeccionRestaurando(
            focoCuenta = focoCuenta,
            focoAbajo = focoAbajo,
            onEnfocado = onEnfocado,
            onPosicionado = onPosicionado,
        )

        is EstadoSesion.SinSesion -> SeccionSinSesion(
            mensaje = estado.mensaje,
            onIniciarSesion = onIniciarSesion,
            focoCuenta = focoCuenta,
            focoAbajo = focoAbajo,
            onEnfocado = onEnfocado,
            onPosicionado = onPosicionado,
        )

        EstadoSesion.PidiendoCodigo -> SeccionPidiendoCodigo(
            onCancelar = onCancelarInicio,
            focoCuenta = focoCuenta,
            focoAbajo = focoAbajo,
            onEnfocado = onEnfocado,
            onPosicionado = onPosicionado,
        )

        is EstadoSesion.EsperandoAprobacion -> SeccionEsperandoAprobacion(
            estado = estado,
            onCancelar = onCancelarInicio,
            focoCuenta = focoCuenta,
            focoAbajo = focoAbajo,
            onEnfocado = onEnfocado,
            onPosicionado = onPosicionado,
        )

        is EstadoSesion.Conectado -> SeccionConectado(
            login = estado.login,
            onSolicitarCerrarSesion = onSolicitarCerrarSesion,
            focoCuenta = focoCuenta,
            focoAbajo = focoAbajo,
            onEnfocado = onEnfocado,
            onPosicionado = onPosicionado,
        )

        EstadoSesion.SinConexion -> SeccionError(
            mensaje = stringResource(R.string.sin_conexion_mensaje),
            onReintentar = onReintentarConexion,
            focoCuenta = focoCuenta,
            focoAbajo = focoAbajo,
            onEnfocado = onEnfocado,
            onPosicionado = onPosicionado,
        )

        is EstadoSesion.Error -> SeccionError(
            mensaje = estado.mensaje,
            onReintentar = onReintentar,
            focoCuenta = focoCuenta,
            focoAbajo = focoAbajo,
            onEnfocado = onEnfocado,
            onPosicionado = onPosicionado,
        )
    }
}

@Composable
private fun SeccionRestaurando(
    focoCuenta: FocusRequester,
    focoAbajo: FocusRequester,
    onEnfocado: () -> Unit,
    onPosicionado: (LayoutCoordinates) -> Unit,
) {
    Box(
        modifier = Modifier
            .onGloballyPositioned(onPosicionado)
            .focusRequester(focoCuenta)
            .onFocusChanged { if (it.hasFocus) onEnfocado() }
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
private fun SeccionPidiendoCodigo(
    onCancelar: () -> Unit,
    focoCuenta: FocusRequester,
    focoAbajo: FocusRequester,
    onEnfocado: () -> Unit,
    onPosicionado: (LayoutCoordinates) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.sesion_pidiendo_codigo),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BotonAjustes(
            texto = stringResource(R.string.sesion_cancelar),
            onClick = onCancelar,
            focoRequester = focoCuenta,
            focoAbajo = focoAbajo,
            onEnfocado = onEnfocado,
            onPosicionado = onPosicionado,
        )
    }
}

@Composable
private fun SeccionSinSesion(
    mensaje: String?,
    onIniciarSesion: () -> Unit,
    focoCuenta: FocusRequester,
    focoAbajo: FocusRequester,
    onEnfocado: () -> Unit,
    onPosicionado: (LayoutCoordinates) -> Unit,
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
            focoRequester = focoCuenta,
            focoAbajo = focoAbajo,
            onEnfocado = onEnfocado,
            onPosicionado = onPosicionado,
        )
    }
}

@Composable
private fun SeccionEsperandoAprobacion(
    estado: EstadoSesion.EsperandoAprobacion,
    onCancelar: () -> Unit,
    focoCuenta: FocusRequester,
    focoAbajo: FocusRequester,
    onEnfocado: () -> Unit,
    onPosicionado: (LayoutCoordinates) -> Unit,
) {
    // Se calcula con el reloj, no contando desde que se abre la pantalla: al volver sigue bien.
    var restantes by remember(estado.caducaEnMs) {
        mutableIntStateOf(segundosRestantes(estado.caducaEnMs, SystemClock.elapsedRealtime()))
    }

    LaunchedEffect(estado.caducaEnMs) {
        while (restantes > 0) {
            delay(1_000L)
            restantes = segundosRestantes(estado.caducaEnMs, SystemClock.elapsedRealtime())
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
                segundosRestantes = restantes,
                onCancelar = onCancelar,
                focoCuenta = focoCuenta,
                focoAbajo = focoAbajo,
                onEnfocado = onEnfocado,
                onPosicionado = onPosicionado,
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
                segundosRestantes = restantes,
                onCancelar = onCancelar,
                focoCuenta = focoCuenta,
                focoAbajo = focoAbajo,
                onEnfocado = onEnfocado,
                onPosicionado = onPosicionado,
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
    focoCuenta: FocusRequester,
    focoAbajo: FocusRequester,
    onEnfocado: () -> Unit,
    onPosicionado: (LayoutCoordinates) -> Unit,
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
            focoRequester = focoCuenta,
            focoAbajo = focoAbajo,
            onEnfocado = onEnfocado,
            onPosicionado = onPosicionado,
        )
    }
}

@Composable
private fun SeccionConectado(
    login: String,
    onSolicitarCerrarSesion: () -> Unit,
    focoCuenta: FocusRequester,
    focoAbajo: FocusRequester,
    onEnfocado: () -> Unit,
    onPosicionado: (LayoutCoordinates) -> Unit,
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
            focoRequester = focoCuenta,
            focoAbajo = focoAbajo,
            onEnfocado = onEnfocado,
            onPosicionado = onPosicionado,
        )
    }
}

@Composable
private fun SeccionError(
    mensaje: String,
    onReintentar: () -> Unit,
    focoCuenta: FocusRequester,
    focoAbajo: FocusRequester,
    onEnfocado: () -> Unit,
    onPosicionado: (LayoutCoordinates) -> Unit,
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
            focoRequester = focoCuenta,
            focoAbajo = focoAbajo,
            onEnfocado = onEnfocado,
            onPosicionado = onPosicionado,
        )
    }
}

@Composable
private fun BotonAjustes(
    texto: String,
    onClick: () -> Unit,
    focoRequester: FocusRequester,
    focoAbajo: FocusRequester,
    onEnfocado: () -> Unit,
    onPosicionado: (LayoutCoordinates) -> Unit = {},
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .onGloballyPositioned(onPosicionado)
            .focusRequester(focoRequester)
            .onFocusChanged { if (it.hasFocus) onEnfocado() }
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

/** Segundos que faltan, redondeando hacia arriba: solo es 0 cuando ya ha caducado. */
internal fun segundosRestantes(caducaEnMs: Long, ahoraMs: Long): Int =
    (((caducaEnMs - ahoraMs).coerceAtLeast(0L) + 999L) / 1_000L).toInt()

internal fun formatearCuentaAtras(segundosTotales: Int): String {
    val seguro = segundosTotales.coerceAtLeast(0)
    val minutos = seguro / 60
    val segundos = seguro % 60
    return String.format(Locale.US, "%02d:%02d", minutos, segundos)
}
