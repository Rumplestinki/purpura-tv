package dev.purpura.tv.ui.reproductor

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.player.EstadoReproductor

@OptIn(UnstableApi::class)
@Composable
fun PantallaReproductor(
    canal: String,
    estado: EstadoReproductor,
    player: Player?,
    onReintentar: () -> Unit,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onCerrar)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onKeyEvent { evento ->
                if (
                    estado is EstadoReproductor.Error &&
                    evento.type == KeyEventType.KeyUp &&
                    (
                        evento.key == Key.DirectionCenter ||
                            evento.key == Key.Enter ||
                            evento.key == Key.NumPadEnter
                        )
                ) {
                    onReintentar()
                    true
                } else {
                    false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        when (estado) {
            EstadoReproductor.Cargando -> {
                Text(
                    text = stringResource(R.string.reproductor_cargando),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
            }

            is EstadoReproductor.Reproduciendo -> {
                if (player != null) {
                    PlayerSurface(
                        player = player,
                        surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            EstadoReproductor.Desconectado -> {
                Text(
                    text = stringResource(R.string.reproductor_desconectado, canal),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 48.dp),
                )
            }

            is EstadoReproductor.Error -> {
                val focusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    focusRequester.requestFocus()
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 48.dp),
                ) {
                    Text(
                        text = estado.motivo,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = onReintentar,
                        modifier = Modifier.focusRequester(focusRequester),
                    ) {
                        Text(text = stringResource(R.string.reproductor_error_reintentar))
                    }
                }
            }
        }
    }
}
