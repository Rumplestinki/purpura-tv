package dev.purpura.tv.ui.navegacion

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.NavigationDrawerScope
import androidx.tv.material3.Text

@Composable
fun NavigationDrawerScope.MenuLateral(
    destinoActual: Destino,
    focosPorDestino: Map<Destino, FocusRequester>,
    focoContenido: FocusRequester,
    onSeleccionarDestino: (Destino) -> Unit,
    onCambioFocoMenu: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 16.dp)
            .selectableGroup()
            .onFocusChanged { estadoFoco ->
                onCambioFocoMenu(estadoFoco.hasFocus)
            }
            .focusProperties {
                onEnter = {
                    focosPorDestino.getValue(destinoActual).requestFocus()
                }
            }
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Destino.entries.forEach { destino ->
            val titulo = stringResource(destino.tituloRes)
            NavigationDrawerItem(
                selected = destino == destinoActual,
                onClick = { onSeleccionarDestino(destino) },
                leadingContent = {
                    Icon(
                        painter = painterResource(destino.iconoRes),
                        contentDescription = if (hasFocus) null else titulo,
                    )
                },
                modifier = Modifier
                    .focusRequester(focosPorDestino.getValue(destino))
                    .focusProperties {
                        left = FocusRequester.Cancel
                        right = focoContenido
                    },
            ) {
                Text(
                    text = titulo,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}
