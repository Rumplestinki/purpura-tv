package dev.purpura.tv.ui.canal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.PerfilCanal
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.formatearEspectadores
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario
import dev.purpura.tv.ui.theme.TextoSobreAcento

private val RojoEnVivo = Color(0xFFE91916)

@Composable
internal fun CabeceraCanal(
    perfil: PerfilCanal,
    focoVerDirecto: FocusRequester,
    focoPestanaActiva: FocusRequester,
    onVerDirecto: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val altoBanner = (dimensiones.altoPantalla * 0.27f).coerceIn(136.dp, 210.dp)
    val tamanoAvatar = (dimensiones.altoPantalla * 0.125f).coerceIn(56.dp, 84.dp)
    val formaBanner = RoundedCornerShape(14.dp)
    val urlBanner = perfil.bannerUrl?.takeIf { it.isNotBlank() }
    val urlAvatar = perfil.avatarUrl?.takeIf { it.isNotBlank() }
    val iniciales = remember(perfil.nombreVisible) { obtenerInicialesCanalPerfil(perfil.nombreVisible) }

    val textoSeguidores = perfil.seguidores?.let { cantidad ->
        pluralStringResource(R.plurals.canal_seguidores, cantidad.coerceAtLeast(0), formatearEspectadores(cantidad))
    }
    val subtituloInfo = listOfNotNull(
        textoSeguidores,
        perfil.categoria.takeIf { it.isNotBlank() },
    ).joinToString(separator = " · ")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(altoBanner)
            .clip(formaBanner)
            .background(
                Brush.verticalGradient(
                    colors = listOf(AcentoTenue, SuperficieOscura),
                ),
            ),
    ) {
        if (urlBanner != null) {
            AsyncImage(
                model = urlBanner,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.30f),
                                FondoOled.copy(alpha = 0.92f),
                            ),
                        ),
                    ),
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(tamanoAvatar)
                    .clip(CircleShape)
                    .background(AcentoTenue)
                    .border(
                        width = 2.dp,
                        color = if (perfil.enVivo) RojoEnVivo else AcentoPurpuraClaro.copy(alpha = 0.7f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = iniciales,
                    style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
                    color = AcentoPurpuraClaro,
                    fontWeight = FontWeight.Bold,
                )
                if (urlAvatar != null) {
                    AsyncImage(
                        model = urlAvatar,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = perfil.nombreVisible,
                        style = MaterialTheme.typography.headlineMedium.escalar(dimensiones.escalaTitulos),
                        color = TextoClaro,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (perfil.enVivo) {
                        Text(
                            text = stringResource(R.string.insignia_en_vivo),
                            modifier = Modifier
                                .background(RojoEnVivo, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            color = Color.White,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        if (perfil.espectadores > 0) {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.canal_espectadores,
                                    perfil.espectadores,
                                    formatearEspectadores(perfil.espectadores),
                                ),
                                color = TextoSecundario,
                                fontSize = (14f * dimensiones.escalaTitulos).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (subtituloInfo.isNotBlank()) {
                    Text(
                        text = subtituloInfo,
                        color = TextoSecundario,
                        fontSize = (15f * dimensiones.escalaTitulos).sp,
                        lineHeight = (20f * dimensiones.escalaTitulos).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (perfil.enVivo && perfil.titulo.isNotBlank()) {
                    Text(
                        text = perfil.titulo,
                        color = TextoClaro,
                        fontSize = (15f * dimensiones.escalaTitulos).sp,
                        lineHeight = (20f * dimensiones.escalaTitulos).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (perfil.enVivo) {
                Button(
                    onClick = onVerDirecto,
                    modifier = Modifier
                        .focusRequester(focoVerDirecto)
                        .focusProperties {
                            down = focoPestanaActiva
                        },
                    colors = ButtonDefaults.colors(
                        containerColor = AcentoPurpura,
                        contentColor = TextoSobreAcento,
                        focusedContainerColor = Color.White,
                        focusedContentColor = FondoOled,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.canal_ver_directo),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

internal fun obtenerInicialesCanalPerfil(nombre: String): String {
    val palabras = nombre.trim().split(Regex("[\\s_-]+")).filter { it.isNotEmpty() }
    if (palabras.size >= 2) {
        return "${palabras[0].first()}${palabras[1].first()}".uppercase()
    }
    return palabras.firstOrNull().orEmpty().take(2).uppercase().ifEmpty { "?" }
}
