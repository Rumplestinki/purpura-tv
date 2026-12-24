package dev.purpura.tv.ui.inicio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.BarraEsqueleto
import dev.purpura.tv.ui.comun.EsqueletoTarjetaDirecto
import dev.purpura.tv.ui.comun.EstadoConAccion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.RellenoTarjeta
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import dev.purpura.tv.ui.theme.TextoSecundario
import kotlinx.coroutines.launch

@Composable
internal fun ContenedorFilaInicio(
    modifier: Modifier = Modifier,
    onCambioFoco: (Boolean) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    var teniaFoco by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .onFocusChanged { estado ->
                val ahoraTieneFoco = estado.hasFocus
                if (ahoraTieneFoco && !teniaFoco) {
                    scope.launch {
                        bringIntoViewRequester.bringIntoView()
                    }
                }
                teniaFoco = ahoraTieneFoco
                onCambioFoco(ahoraTieneFoco)
            },
    ) {
        content()
    }
}

/** Hueco de una fila que aún no llega: su título y sus tarjetas, con las mismas medidas. */
@Composable
internal fun EsqueletoFilaInicio() {
    val dimensiones = LocalDimensionesPantalla.current
    val descripcion = stringResource(R.string.inicio_cargando_directos)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = descripcion },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(modifier = Modifier.padding(horizontal = dimensiones.margenHorizontal)) {
            BarraEsqueleto(alto = (28f * dimensiones.escalaTitulos).dp, fraccion = 0.3f)
        }
        // Las tarjetas se cortan en el borde: se pintan unas pocas más de las que caben.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .padding(start = dimensiones.margenHorizontal - RellenoTarjeta, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
        ) {
            repeat(TARJETAS_ESQUELETO) { EsqueletoTarjetaDirecto() }
        }
    }
}

private const val TARJETAS_ESQUELETO = 6

/** Debajo de «Continuar viendo» cuando la portada no se pudo cargar. */
@Composable
internal fun FilaReintentarInicio(
    mensaje: String,
    onReintentar: () -> Unit,
    modificadorBoton: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimensiones.margenHorizontal, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = mensaje,
            style = MaterialTheme.typography.bodyLarge.escalar(dimensiones.escalaTitulos),
            color = TextoSecundario,
        )
        BotonInicio(
            texto = stringResource(R.string.sesion_reintentar),
            onClick = onReintentar,
            modifier = modificadorBoton,
        )
    }
}

@Composable
private fun BotonInicio(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.colors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            focusedContainerColor = MaterialTheme.colorScheme.secondary,
            focusedContentColor = MaterialTheme.colorScheme.onSecondary,
        ),
        scale = ButtonDefaults.scale(focusedScale = 1.08f),
        border = ButtonDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
            ),
        ),
    ) {
        Text(
            text = texto,
            style = MaterialTheme.typography.labelLarge.escalar(LocalDimensionesPantalla.current.escalaTitulos),
        )
    }
}

@Composable
internal fun EstadoVacioInicio(
    focoBoton: FocusRequester,
    onExplorarDirectos: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.displaySmall.escalar(dimensiones.escalaTitulos),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.inicio_vacio_mensaje),
            style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
            color = TextoSecundario,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))
        BotonInicio(
            texto = stringResource(R.string.inicio_boton_explorar_directos),
            onClick = onExplorarDirectos,
            modifier = Modifier.focusRequester(focoBoton),
        )
    }
}

@Composable
internal fun EstadoReintentarInicio(
    mensaje: String,
    focoBoton: FocusRequester,
    onReintentar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EstadoConAccion(
        iconoRes = R.drawable.ic_estado_aviso,
        titulo = mensaje,
        textoBoton = stringResource(R.string.sesion_reintentar),
        focoBoton = focoBoton,
        onClickBoton = onReintentar,
        modifier = modifier,
    )
}

@Composable
internal fun EstadoBienvenidaInicio(
    focoBoton: FocusRequester,
    onIniciarSesion: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val tamanoCirculo = (80f * dimensiones.escalaTitulos).dp.coerceIn(60.dp, 96.dp)
    val tamanoLogo = tamanoCirculo * 1.12f

    EstadoConAccion(
        titulo = stringResource(R.string.bienvenida_titulo),
        descripcion = stringResource(R.string.bienvenida_descripcion),
        textoBoton = stringResource(R.string.estado_iniciar_sesion),
        focoBoton = focoBoton,
        onClickBoton = onIniciarSesion,
        modifier = modifier,
        encabezado = {
            Box(
                modifier = Modifier
                    .size(tamanoCirculo)
                    .background(AcentoTenue, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(tamanoLogo),
                )
            }
        },
    )
}

@Preview(
    name = "Bienvenida 1080p",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewBienvenidaInicio1080p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            EstadoBienvenidaInicio(
                focoBoton = remember { FocusRequester() },
                onIniciarSesion = {},
            )
        }
    }
}

@Preview(
    name = "Bienvenida 720p fontScale 1.3",
    widthDp = 640,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewBienvenidaInicio720p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            EstadoBienvenidaInicio(
                focoBoton = remember { FocusRequester() },
                onIniciarSesion = {},
            )
        }
    }
}

@Preview(
    name = "Inicio vacío con sesión 1080p",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewEstadoVacioInicio1080p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            EstadoVacioInicio(
                focoBoton = remember { FocusRequester() },
                onExplorarDirectos = {},
            )
        }
    }
}
