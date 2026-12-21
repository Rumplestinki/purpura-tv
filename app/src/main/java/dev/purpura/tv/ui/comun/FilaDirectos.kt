package dev.purpura.tv.ui.comun

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.theme.TextoClaro

@Composable
fun FilaDirectos(
    titulo: String,
    directos: List<Directo>,
    modifier: Modifier = Modifier,
    focoPrimeraTarjeta: FocusRequester = remember { FocusRequester() },
    onClickDirecto: (Directo) -> Unit = {},
) {
    if (directos.isEmpty()) return

    val focosPorLogin = remember(directos, focoPrimeraTarjeta) {
        directos.mapIndexed { indice, directo ->
            directo.login to if (indice == 0) focoPrimeraTarjeta else FocusRequester()
        }.toMap()
    }
    var ultimoLoginEnfocado by remember(directos) {
        mutableStateOf(directos.first().login)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = titulo,
            color = TextoClaro,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 32.dp),
        )

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties {
                    onEnter = {
                        val destino = focosPorLogin[ultimoLoginEnfocado] ?: focoPrimeraTarjeta
                        val enfocado = runCatching { destino.requestFocus() }.isSuccess
                        if (!enfocado && destino != focoPrimeraTarjeta) {
                            runCatching { focoPrimeraTarjeta.requestFocus() }
                        }
                    }
                }
                .focusRestorer(focoPrimeraTarjeta)
                .focusGroup(),
            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            itemsIndexed(
                items = directos,
                key = { _, directo -> directo.login },
            ) { indice, directo ->
                val focoTarjeta = focosPorLogin[directo.login]
                    ?: if (indice == 0) focoPrimeraTarjeta else remember { FocusRequester() }
                Box(
                    modifier = Modifier.onFocusChanged { estado ->
                        if (estado.hasFocus) {
                            ultimoLoginEnfocado = directo.login
                        }
                    },
                ) {
                    TarjetaDirecto(
                        directo = directo,
                        onClick = { onClickDirecto(directo) },
                        modifier = Modifier.focusRequester(focoTarjeta),
                    )
                }
            }
        }
    }
}
