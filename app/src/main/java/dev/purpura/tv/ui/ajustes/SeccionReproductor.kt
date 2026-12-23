package dev.purpura.tv.ui.ajustes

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
import kotlinx.coroutines.launch

@Composable
internal fun SeccionReproductor(
    menosRetraso: Boolean,
    focoInterruptor: FocusRequester,
    focoArriba: FocusRequester,
    focoAbajo: FocusRequester = FocusRequester.Cancel,
    onCambiarMenosRetraso: (Boolean) -> Unit,
    onEnfocado: () -> Unit = {},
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
            text = stringResource(R.string.latencia_ajustes_seccion),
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
            Column(modifier = Modifier.padding(dimensiones.paddingPanel)) {
                FilaInterruptor(
                    titulo = stringResource(R.string.latencia_menos_retraso_titulo),
                    descripcion = stringResource(R.string.latencia_menos_retraso_descripcion),
                    activado = menosRetraso,
                    focoInterruptor = focoInterruptor,
                    focoArriba = focoArriba,
                    focoAbajo = focoAbajo,
                    onAlternar = { onCambiarMenosRetraso(!menosRetraso) },
                    onEnfocado = {
                        onEnfocado()
                        alcance.launch { bringIntoViewRequester.bringIntoView() }
                    },
                )
            }
        }
    }
}
