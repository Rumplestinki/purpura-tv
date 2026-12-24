package dev.purpura.tv.ui.comun

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.TextoSecundario

private const val PROPORCION_INICIALES = 0.38f
private const val TEXTO_MINIMO_INICIALES_SP = 11f

/** Foto redonda del canal; sin foto (o mientras llega) se ven sus iniciales. */
@Composable
internal fun AvatarCanal(
    avatarUrl: String?,
    iniciales: String,
    tamano: Dp,
    modifier: Modifier = Modifier,
) {
    var fotoCargada by remember(avatarUrl) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(tamano)
            .clip(CircleShape)
            .background(AcentoTenue),
        contentAlignment = Alignment.Center,
    ) {
        // Con la foto ya cargada las iniciales sobran (y se verían tras una foto transparente).
        if (!fotoCargada) {
            Text(
                text = iniciales,
                color = AcentoPurpuraClaro,
                fontSize = (tamano.value * PROPORCION_INICIALES).coerceAtLeast(TEXTO_MINIMO_INICIALES_SP).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { fotoCargada = true },
                onError = { fotoCargada = false },
                modifier = Modifier.size(tamano),
            )
        }
    }
}

/** Insignia morada de socio verificado. */
@Composable
internal fun InsigniaSocio(tamano: Dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_insignia_verificada),
        contentDescription = null,
        modifier = modifier.size(tamano),
    )
}

/** Nombre del canal en una línea, con su insignia si es socio. */
@Composable
internal fun NombreCanal(nombre: String, esPartner: Boolean, estilos: EstilosTarjeta) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(estilos.altoCanal),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = nombre,
            color = TextoSecundario,
            style = estilos.canal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (esPartner) {
            InsigniaSocio(
                tamano = estilos.altoCanal * 0.8f,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}
