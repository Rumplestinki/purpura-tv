package dev.purpura.tv.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.reproductor.sePuedeAnimarGif
import kotlinx.coroutines.launch

/** Lo que muestra el interruptor de los GIF; null si este Android no puede animarlos y no sale. */
internal fun valorInterruptorGif(animados: Boolean, versionSdk: Int): Boolean? =
    animados.takeIf { sePuedeAnimarGif(preferenciaActivada = true, versionSdk = versionSdk) }

/** Con [gifAnimados] a null no sale su interruptor y el foco pasa de largo. */
@Composable
internal fun SeccionChat(
    historialActivado: Boolean,
    gifAnimados: Boolean?,
    focoInterruptor: FocusRequester,
    focoInterruptorGif: FocusRequester,
    focoArriba: FocusRequester,
    focoAbajo: FocusRequester = FocusRequester.Cancel,
    onCambiarHistorial: (Boolean) -> Unit,
    onCambiarGifAnimados: (Boolean) -> Unit,
    onEnfocado: () -> Unit = {},
    onEnfocadoGif: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val alcance = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester),
    ) {
        Text(
            text = stringResource(R.string.chat_ajustes_seccion),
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
            Column(
                modifier = Modifier.padding(dimensiones.paddingPanel),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilaInterruptor(
                    titulo = stringResource(R.string.chat_historial_titulo),
                    descripcion = stringResource(R.string.chat_historial_descripcion),
                    activado = historialActivado,
                    focoInterruptor = focoInterruptor,
                    focoArriba = focoArriba,
                    focoAbajo = if (gifAnimados != null) focoInterruptorGif else focoAbajo,
                    onAlternar = { onCambiarHistorial(!historialActivado) },
                    onEnfocado = {
                        onEnfocado()
                        alcance.launch { bringIntoViewRequester.bringIntoView() }
                    },
                )
                if (gifAnimados != null) {
                    FilaInterruptor(
                        titulo = stringResource(R.string.chat_gif_animados_titulo),
                        descripcion = stringResource(R.string.chat_gif_animados_descripcion),
                        activado = gifAnimados,
                        focoInterruptor = focoInterruptorGif,
                        focoArriba = focoInterruptor,
                        focoAbajo = focoAbajo,
                        onAlternar = { onCambiarGifAnimados(!gifAnimados) },
                        onEnfocado = onEnfocadoGif,
                    )
                }
            }
        }
    }
}
