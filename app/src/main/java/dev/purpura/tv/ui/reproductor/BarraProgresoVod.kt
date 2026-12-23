package dev.purpura.tv.ui.reproductor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.player.SENTIDO_ADELANTE
import dev.purpura.tv.player.SENTIDO_ATRAS
import dev.purpura.tv.player.SaltoMantenido
import dev.purpura.tv.player.formatearTiempoReproductor
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura

private val FondoBarraProgreso = Color(0xCC16161E)
private val FondoPistaProgreso = Color(0x55FFFFFF)
private val TamanoIconoEstado = 16.dp

/** Izquierda o derecha como sentido del salto; null para cualquier otra tecla. */
internal fun sentidoDeFlecha(tecla: Key): Int? = when (tecla) {
    Key.DirectionLeft -> SENTIDO_ATRAS
    Key.DirectionRight -> SENTIDO_ADELANTE
    else -> null
}

/**
 * El [SaltoMantenido] de la pantalla, con su ciclo de vida: mueve la barra un cuadro tras otro
 * mientras la flecha está pulsada y se cancela (sin saltar) al salir de la pantalla, al dejar de
 * reproducir o al ocultarse los controles.
 */
@Composable
internal fun rememberSaltoMantenido(
    reproduciendo: Boolean,
    capaVisible: Boolean,
    onSaltarA: (Long) -> Unit,
    leerPosicionActual: () -> Long,
): SaltoMantenido {
    val confirmar by rememberUpdatedState(onSaltarA)
    val leerPosicion by rememberUpdatedState(leerPosicionActual)
    val salto = remember {
        SaltoMantenido(leerPosicionMs = { leerPosicion() }, alConfirmar = { confirmar(it) })
    }
    // Solo cambia al empezar y al terminar: la pantalla no recompone en cada cuadro del salto.
    val activo by remember(salto) { derivedStateOf { salto.activo } }
    DisposableEffect(salto) { onDispose { salto.cancelar() } }
    LaunchedEffect(reproduciendo, capaVisible) {
        if (!reproduciendo || !capaVisible) salto.cancelar()
    }
    LaunchedEffect(activo) {
        while (activo) {
            withFrameNanos { }
            salto.refrescar()
        }
    }
    return salto
}

/**
 * Barra de progreso de grabaciones y clips. Con una flecha mantenida enseña la posición de
 * [salto] (la barra y el tiempo van por delante del video, que salta una sola vez al soltar).
 */
@Composable
internal fun BarraProgresoVod(
    posicionMs: Long,
    duracionMs: Long,
    reproduciendo: Boolean,
    habilitadoFoco: Boolean,
    focoBarra: FocusRequester,
    focoAbajo: FocusRequester,
    onAlternarPausa: () -> Unit,
    salto: SaltoMantenido,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val formaBarra = RoundedCornerShape(12.dp)
    // Se lee aquí, no en la pantalla: cada cuadro del salto solo recompone la barra.
    val posicionMostrada = salto.posicionVista ?: posicionMs
    val textoActual = formatearTiempoReproductor(posicionMostrada)
    val textoDuracion = formatearTiempoReproductor(duracionMs)
    val fraccion = if (duracionMs > 0L) {
        (posicionMostrada.toFloat() / duracionMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val textoEstado = stringResource(
        if (reproduciendo) R.string.reproductor_estado_reproduciendo else R.string.reproductor_estado_pausado,
    )
    // El icono es el del estado (▶ si suena, ⏸ si está en pausa), no el de la acción del botón.
    val iconoEstado = if (reproduciendo) R.drawable.ic_control_reanudar else R.drawable.ic_control_pausa
    val descripcion = stringResource(
        R.string.reproductor_barra_progreso_descripcion,
        textoActual,
        textoDuracion,
    )
    var teniaFoco by remember { mutableStateOf(false) }

    Surface(
        onClick = onAlternarPausa,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focoBarra)
            .focusProperties {
                canFocus = habilitadoFoco
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
                up = FocusRequester.Cancel
                down = focoAbajo
            }
            .onFocusChanged { estado ->
                // Sin foco no llegará la tecla soltada: se salta a lo que ya se está viendo.
                if (teniaFoco && !estado.isFocused) salto.confirmarSiActivo()
                teniaFoco = estado.isFocused
            }
            .onPreviewKeyEvent { evento ->
                val sentido = sentidoDeFlecha(evento.key) ?: return@onPreviewKeyEvent false
                when (evento.type) {
                    KeyEventType.KeyDown -> salto.alBajar(sentido, duracionMs)
                    KeyEventType.KeyUp -> salto.alSoltar(sentido)
                }
                true
            }
            .semantics(mergeDescendants = true) { contentDescription = descripcion },
        shape = ClickableSurfaceDefaults.shape(shape = formaBarra),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = FondoBarraProgreso,
            contentColor = Color.White,
            focusedContainerColor = FondoBarraProgreso,
            focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, AcentoPurpura),
                shape = formaBarra,
            ),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(iconoEstado),
                    contentDescription = null,
                    modifier = Modifier.size(TamanoIconoEstado),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = textoEstado,
                    style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.reproductor_ayuda_controles_vod),
                    style = MaterialTheme.typography.bodySmall.escalar(dimensiones.escalaTitulos),
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                )
                Text(
                    text = "$textoActual / $textoDuracion",
                    style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(FondoPistaProgreso),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = fraccion)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(AcentoPurpura),
                )
            }
        }
    }
}
