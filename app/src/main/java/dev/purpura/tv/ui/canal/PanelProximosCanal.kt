package dev.purpura.tv.ui.canal

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.DirectoProgramado
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

private const val REFRESCO_FECHA_MS = 60_000L

/** Filas de la pestaña «Próximos», a todo el ancho de la rejilla del canal. */
internal fun LazyGridScope.elementosProximosCanal(
    proximos: List<DirectoProgramado>,
    focoContenidoPestana: FocusRequester,
    focoPestanaActiva: FocusRequester,
) {
    itemsIndexed(
        items = proximos,
        key = { _, directo -> "proximo_${directo.id}" },
        span = { _, _ -> GridItemSpan(maxLineSpan) },
        contentType = { _, _ -> "proximo" },
    ) { indice, directo ->
        FilaProximoDirecto(
            directo = directo,
            modifier = if (indice == 0) {
                Modifier
                    .focusRequester(focoContenidoPestana)
                    .focusProperties { up = focoPestanaActiva }
            } else {
                Modifier
            },
        )
    }
}

@Composable
private fun FilaProximoDirecto(
    directo: DirectoProgramado,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val forma = RoundedCornerShape(14.dp)
    val titulo = directo.titulo
        .ifBlank { directo.categoria }
        .ifBlank { stringResource(R.string.proximos_sin_titulo) }

    // OK no hace nada: la fila solo recibe foco para poder recorrer la lista.
    Surface(
        onClick = {},
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(shape = forma),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = SuperficieOscura,
            contentColor = TextoClaro,
            focusedContainerColor = SuperficieOscura,
            focusedContentColor = TextoClaro,
            pressedContainerColor = SuperficieOscura,
            pressedContentColor = TextoClaro,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, AcentoPurpura),
                shape = forma,
            ),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensiones.paddingPanel, vertical = dimensiones.paddingPanel * 0.5f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = textoFechaDirecto(directo.inicio),
                color = AcentoPurpuraClaro,
                fontSize = (15f * dimensiones.escalaTitulos).sp,
                lineHeight = (20f * dimensiones.escalaTitulos).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = titulo,
                color = TextoClaro,
                fontSize = (17f * dimensiones.escalaTitulos).sp,
                lineHeight = (24f * dimensiones.escalaTitulos).sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (directo.titulo.isNotBlank() && directo.categoria.isNotBlank()) {
                Text(
                    text = directo.categoria,
                    color = TextoSecundario,
                    fontSize = (15f * dimensiones.escalaTitulos).sp,
                    lineHeight = (20f * dimensiones.escalaTitulos).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Se recalcula cada minuto para que «Hoy» y «Mañana» sigan bien si pasa la medianoche. */
@Composable
private fun textoFechaDirecto(inicio: Instant): String {
    val contexto = LocalContext.current
    val ahora by produceState(initialValue = Instant.now()) {
        while (true) {
            delay(REFRESCO_FECHA_MS)
            value = Instant.now()
        }
    }
    return formatearFechaDirecto(
        inicio = inicio,
        ahora = ahora,
        zona = ZoneId.systemDefault(),
        idioma = LOCALE_ES,
        usar24Horas = DateFormat.is24HourFormat(contexto),
        textoHoy = stringResource(R.string.proximos_hoy),
        textoManana = stringResource(R.string.proximos_manana),
    )
}
