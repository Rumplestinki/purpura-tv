package dev.purpura.tv.ui.navegacion

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.NavigationDrawerScope
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSobreAcento

private val ALTO_OPCION_MENU = 48.dp
private val TAMANO_ICONO_MENU = 24.dp
private val MARGEN_INTERNO_OPCION = 12.dp
private val SEPARACION_ICONO_TEXTO = 12.dp
private val MARGEN_HORIZONTAL_MIN_MENU = 8.dp
private val TAMANO_PUNTO_AVISO = 10.dp

/**
 * El menú solo recibe el foco si el usuario lo pide: Izquierda desde el contenido o una petición
 * explícita (Atrás, cancelar el diálogo de salir). Si no, cuando desaparece el nodo enfocado Compose
 * lo reasigna al primer elemento de la ventana —el menú— y el menú se abriría solo.
 */
internal fun menuAceptaFoco(direccion: FocusDirection, peticionDelUsuario: Boolean): Boolean =
    peticionDelUsuario || direccion == FocusDirection.Left

/** Tras rechazar el foco, la app no puede quedarse sin foco: se lleva al contenido salvo que lo pida otro. */
internal fun debeRecuperarFocoTrasRechazo(
    hayAlgoEnfocado: Boolean,
    salirPendiente: Boolean,
    ventanaEnfocada: Boolean,
): Boolean = !hayAlgoEnfocado && !salirPendiente && ventanaEnfocada

@Composable
fun NavigationDrawerScope.MenuLateral(
    destinoActual: Destino,
    focosPorDestino: Map<Destino, FocusRequester>,
    focoContenido: FocusRequester,
    hayActualizacion: Boolean,
    onSeleccionarDestino: (Destino) -> Unit,
    onCambioFocoMenu: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    peticionDelUsuario: () -> Boolean = { false },
    onFocoRechazado: () -> Unit = {},
) {
    val dimensiones = LocalDimensionesPantalla.current
    val estaAbierto = hasFocus
    val anchoMenu = if (estaAbierto) dimensiones.anchoMenuAbierto else dimensiones.anchoMenuCerrado
    val margenHorizontal = ((dimensiones.anchoMenuCerrado - ALTO_OPCION_MENU) / 2)
        .coerceAtLeast(MARGEN_HORIZONTAL_MIN_MENU)

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(anchoMenu)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = margenHorizontal, vertical = dimensiones.margenVertical)
            .selectableGroup()
            .onFocusChanged { estadoFoco ->
                onCambioFocoMenu(estadoFoco.hasFocus)
            }
            .focusProperties {
                onEnter = {
                    if (menuAceptaFoco(requestedFocusDirection, peticionDelUsuario())) {
                        focosPorDestino.getValue(destinoActual).requestFocus()
                    } else {
                        cancelFocusChange()
                        onFocoRechazado()
                    }
                }
            }
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Destino.entries.forEach { destino ->
            val titulo = stringResource(destino.tituloRes)
            OpcionMenuLateral(
                destino = destino,
                titulo = titulo,
                seleccionado = destino == destinoActual,
                abierto = estaAbierto,
                conPunto = hayActualizacion && destino == Destino.Ajustes,
                onClick = { onSeleccionarDestino(destino) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ALTO_OPCION_MENU)
                    .focusRequester(focosPorDestino.getValue(destino))
                    .focusProperties {
                        left = FocusRequester.Cancel
                        right = focoContenido
                    },
            )
        }
    }
}

@Composable
private fun OpcionMenuLateral(
    destino: Destino,
    titulo: String,
    seleccionado: Boolean,
    abierto: Boolean,
    conPunto: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val aviso = if (conPunto) stringResource(R.string.acerca_de_menu_aviso) else null
    Surface(
        selected = seleccionado,
        onClick = onClick,
        modifier = modifier,
        shape = SelectableSurfaceDefaults.shape(shape = CircleShape),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = TextoClaro,
            focusedContainerColor = AcentoPurpura,
            focusedContentColor = TextoSobreAcento,
            pressedContainerColor = AcentoPurpura,
            pressedContentColor = TextoSobreAcento,
            selectedContainerColor = AcentoTenue,
            selectedContentColor = TextoClaro,
            focusedSelectedContainerColor = AcentoPurpura,
            focusedSelectedContentColor = TextoSobreAcento,
            pressedSelectedContainerColor = AcentoPurpura,
            pressedSelectedContentColor = TextoSobreAcento,
        ),
        scale = SelectableSurfaceDefaults.scale(
            scale = 1f,
            focusedScale = 1f,
            pressedScale = 1f,
            selectedScale = 1f,
            focusedSelectedScale = 1f,
            pressedSelectedScale = 1f,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = MARGEN_INTERNO_OPCION),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    painter = painterResource(destino.iconoRes),
                    contentDescription = when {
                        aviso == null -> if (abierto) null else titulo
                        abierto -> aviso
                        else -> stringResource(R.string.nav_ajustes_con_aviso)
                    },
                    modifier = Modifier.size(TAMANO_ICONO_MENU),
                )
                if (conPunto) {
                    Box(
                        modifier = Modifier
                            .size(TAMANO_PUNTO_AVISO)
                            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                            .padding(2.dp)
                            .background(AcentoPurpuraClaro, CircleShape),
                    )
                }
            }
            if (abierto) {
                Spacer(modifier = Modifier.width(SEPARACION_ICONO_TEXTO))
                Text(
                    text = titulo,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
