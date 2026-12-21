package dev.purpura.tv.ui.siguiendo

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.comun.FilaDirectos
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.TextoSecundario

@Composable
fun PantallaSiguiendo(
    modifier: Modifier = Modifier,
    enVivo: List<Directo> = DirectosDeEjemplo.enVivoAhora,
    recomendados: List<Directo> = DirectosDeEjemplo.recomendados,
    focoInicial: FocusRequester = remember { FocusRequester() },
    onClickDirecto: (Directo) -> Unit = {},
) {
    if (enVivo.isEmpty() && recomendados.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(FondoOled)
                .focusRequester(focoInicial)
                .focusable()
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.siguiendo_vacio),
                style = MaterialTheme.typography.headlineLarge,
                color = TextoSecundario,
            )
        }
        return
    }

    val focoRecomendados = remember { FocusRequester() }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(FondoOled),
        contentPadding = PaddingValues(top = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (enVivo.isEmpty()) {
            item(key = "siguiendo_vacio") {
                Text(
                    text = stringResource(R.string.siguiendo_vacio),
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextoSecundario,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
                )
            }
        } else {
            item(key = "fila_en_vivo") {
                FilaDirectos(
                    titulo = stringResource(R.string.siguiendo_en_vivo_ahora),
                    directos = enVivo,
                    focoPrimeraTarjeta = focoInicial,
                    onClickDirecto = onClickDirecto,
                )
            }
        }

        if (recomendados.isNotEmpty()) {
            item(key = "fila_recomendados") {
                FilaDirectos(
                    titulo = stringResource(R.string.siguiendo_recomendados),
                    directos = recomendados,
                    focoPrimeraTarjeta = if (enVivo.isEmpty()) focoInicial else focoRecomendados,
                    onClickDirecto = onClickDirecto,
                )
            }
        }
    }
}
