package dev.purpura.tv.ui.ajustes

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private val FondoScrimDialogo = Color(0xB8000000)

class ControladorCierreSesion(
    private val onCerrarSesionConfirmado: () -> Unit,
) {
    private val _mostrandoDialogo = MutableStateFlow(false)
    val mostrandoDialogo: StateFlow<Boolean> = _mostrandoDialogo.asStateFlow()

    fun solicitarCierre() {
        _mostrandoDialogo.value = true
    }

    fun cancelar() {
        _mostrandoDialogo.value = false
    }

    fun alPulsarAtras(): Boolean {
        if (!_mostrandoDialogo.value) return false
        _mostrandoDialogo.value = false
        return true
    }

    fun confirmar() {
        if (!_mostrandoDialogo.value) return
        _mostrandoDialogo.value = false
        onCerrarSesionConfirmado()
    }
}

@Composable
internal fun DialogoCerrarSesion(
    onCancelar: () -> Unit,
    onConfirmar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focoCancelar = remember { FocusRequester() }
    val focoConfirmar = remember { FocusRequester() }
    val formaPanel = RoundedCornerShape(16.dp)
    val anchoMaximo = (dimensiones.anchoPantalla * 0.52f).coerceIn(300.dp, 500.dp)

    BackHandler(onBack = onCancelar)

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focoCancelar.requestFocus() }
    }

    Box(
        modifier = Modifier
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
                text = stringResource(R.string.sesion_confirmar_cerrar_titulo),
                style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.sesion_confirmar_cerrar_mensaje),
                style = MaterialTheme.typography.bodyLarge.escalar(dimensiones.escalaTitulos),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onCancelar,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focoCancelar)
                    .focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                        up = FocusRequester.Cancel
                        down = focoConfirmar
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
                    text = stringResource(R.string.sesion_cancelar),
                    style = MaterialTheme.typography.labelLarge.escalar(dimensiones.escalaTitulos),
                )
            }
            OutlinedButton(
                onClick = onConfirmar,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focoConfirmar)
                    .focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                        up = focoCancelar
                        down = FocusRequester.Cancel
                    },
                border = OutlinedButtonDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
                    ),
                ),
            ) {
                Text(
                    text = stringResource(R.string.sesion_cerrar),
                    style = MaterialTheme.typography.labelLarge.escalar(dimensiones.escalaTitulos),
                )
            }
        }
    }
}
