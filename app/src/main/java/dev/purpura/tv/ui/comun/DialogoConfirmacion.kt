package dev.purpura.tv.ui.comun

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.Text

private val FondoScrimDialogo = Color(0xB8000000)

/**
 * Diálogo de confirmación a pantalla completa con dos botones apilados.
 * El botón con el foco inicial va arriba y relleno; el otro, debajo y con borde.
 * Las flechas no sacan el foco del diálogo.
 */
@Composable
fun DialogoConfirmacion(
    titulo: String,
    textoCancelar: String,
    textoConfirmar: String,
    onCancelar: () -> Unit,
    onConfirmar: () -> Unit,
    modifier: Modifier = Modifier,
    mensaje: String? = null,
    focoInicialEnConfirmar: Boolean = false,
    onAtras: () -> Unit = onCancelar,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focoArriba = remember { FocusRequester() }
    val focoAbajo = remember { FocusRequester() }
    val formaPanel = RoundedCornerShape(16.dp)
    val anchoMaximo = (dimensiones.anchoPantalla * 0.52f).coerceIn(300.dp, 500.dp)

    BackHandler(onBack = onAtras)

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focoArriba.requestFocus() }
    }

    val textoArriba = if (focoInicialEnConfirmar) textoConfirmar else textoCancelar
    val accionArriba = if (focoInicialEnConfirmar) onConfirmar else onCancelar
    val textoAbajo = if (focoInicialEnConfirmar) textoCancelar else textoConfirmar
    val accionAbajo = if (focoInicialEnConfirmar) onCancelar else onConfirmar

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FondoScrimDialogo)
            .padding(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 260.dp, max = anchoMaximo)
                // Al abrirse, el lector de pantalla dice la pregunta y no solo el botón enfocado.
                .semantics { paneTitle = listOfNotNull(titulo, mensaje).joinToString(" ") }
                .background(MaterialTheme.colorScheme.surfaceVariant, formaPanel)
                .border(
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                    formaPanel,
                )
                .padding(dimensiones.paddingPanel),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = titulo,
                style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.SemiBold,
            )
            if (mensaje != null) {
                Text(
                    text = mensaje,
                    style = MaterialTheme.typography.bodyLarge.escalar(dimensiones.escalaTitulos),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = accionArriba,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focoArriba)
                    .focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                        up = FocusRequester.Cancel
                        down = focoAbajo
                    },
                colors = ButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    focusedContainerColor = MaterialTheme.colorScheme.secondary,
                    focusedContentColor = MaterialTheme.colorScheme.onSecondary,
                ),
                border = ButtonDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
                    ),
                ),
            ) {
                Text(
                    text = textoArriba,
                    style = MaterialTheme.typography.labelLarge.escalar(dimensiones.escalaTitulos),
                )
            }
            OutlinedButton(
                onClick = accionAbajo,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focoAbajo)
                    .focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                        up = focoArriba
                        down = FocusRequester.Cancel
                    },
                border = OutlinedButtonDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
                    ),
                ),
            ) {
                Text(
                    text = textoAbajo,
                    style = MaterialTheme.typography.labelLarge.escalar(dimensiones.escalaTitulos),
                )
            }
        }
    }
}
