package dev.purpura.tv.ui.comun

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.PurpuraTvTheme

private val ANCHO_MAX_TEXTO_ESTADO = 560.dp

@Composable
fun EstadoConAccion(
    @DrawableRes iconoRes: Int,
    titulo: String,
    textoBoton: String,
    focoBoton: FocusRequester,
    onClickBoton: () -> Unit,
    modifier: Modifier = Modifier,
    descripcion: String? = null,
    modificadorBoton: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val tamanoCirculo = (72f * dimensiones.escalaTitulos).dp.coerceIn(52.dp, 88.dp)
    val tamanoIcono = tamanoCirculo * 0.48f

    EstadoConAccion(
        titulo = titulo,
        textoBoton = textoBoton,
        focoBoton = focoBoton,
        onClickBoton = onClickBoton,
        modifier = modifier,
        descripcion = descripcion,
        modificadorBoton = modificadorBoton,
        encabezado = {
            Box(
                modifier = Modifier
                    .size(tamanoCirculo)
                    .background(AcentoTenue, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconoRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(tamanoIcono),
                )
            }
        },
    )
}

@Composable
fun EstadoConAccion(
    titulo: String,
    textoBoton: String,
    focoBoton: FocusRequester,
    onClickBoton: () -> Unit,
    encabezado: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    descripcion: String? = null,
    modificadorBoton: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val espaciadoIcono = (dimensiones.espaciadoSecciones * 0.75f).coerceIn(10.dp, 20.dp)
    val espaciadoTexto = (dimensiones.espaciadoSecciones * 0.45f).coerceIn(6.dp, 12.dp)
    val espaciadoBoton = dimensiones.espaciadoSecciones.coerceIn(14.dp, 28.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = ANCHO_MAX_TEXTO_ESTADO),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            encabezado()
            Spacer(modifier = Modifier.height(espaciadoIcono))
            Text(
                text = titulo,
                style = MaterialTheme.typography.headlineSmall
                    .copy(fontWeight = FontWeight.SemiBold)
                    .escalar(dimensiones.escalaTitulos),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            if (!descripcion.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(espaciadoTexto))
                Text(
                    text = descripcion,
                    style = MaterialTheme.typography.bodyLarge.escalar(dimensiones.escalaTitulos),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(modifier = Modifier.height(espaciadoBoton))
            Button(
                onClick = onClickBoton,
                modifier = Modifier
                    .focusRequester(focoBoton)
                    .then(modificadorBoton),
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
                    text = textoBoton,
                    style = MaterialTheme.typography.labelLarge.escalar(dimensiones.escalaTitulos),
                )
            }
        }
    }
}

@Preview(
    name = "Sin sesión 1080p",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewEstadoSinSesion1080p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            EstadoConAccion(
                iconoRes = R.drawable.ic_nav_siguiendo,
                titulo = "Tus canales, aquí",
                descripcion = "Inicia sesión con Twitch para ver quién está en directo.",
                textoBoton = "Iniciar sesión",
                focoBoton = remember { FocusRequester() },
                onClickBoton = {},
            )
        }
    }
}

@Preview(
    name = "Sesión caducada 1080p",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewEstadoSesionCaducada1080p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            EstadoConAccion(
                iconoRes = R.drawable.ic_estado_aviso,
                titulo = "Tu sesión ha caducado",
                descripcion = "Vuelve a iniciar sesión con Twitch para continuar.",
                textoBoton = "Iniciar sesión",
                focoBoton = remember { FocusRequester() },
                onClickBoton = {},
            )
        }
    }
}

@Preview(
    name = "Error 1080p",
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewEstadoError1080p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            EstadoConAccion(
                iconoRes = R.drawable.ic_estado_aviso,
                titulo = "No se pudieron cargar los directos. Inténtalo de nuevo.",
                textoBoton = "Reintentar",
                focoBoton = remember { FocusRequester() },
                onClickBoton = {},
            )
        }
    }
}

@Preview(
    name = "Error largo 720p fontScale 1.3",
    widthDp = 640,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
    backgroundColor = 0xFF000000,
)
@Composable
private fun PreviewEstadoErrorLargo720p() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            EstadoConAccion(
                iconoRes = R.drawable.ic_estado_aviso,
                titulo = "Twitch está limitando las peticiones en este momento. Espera unos segundos y vuelve a intentarlo de nuevo.",
                textoBoton = "Reintentar",
                focoBoton = remember { FocusRequester() },
                onClickBoton = {},
            )
        }
    }
}
