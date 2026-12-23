package dev.purpura.tv.ui.reproductor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.player.EstadoAvisoCanal
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.formatearEspectadores
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private const val ALFA_FONDO_AVISO = 0.90f
private const val FRACCION_ANCHO_MAX_AVISO = 0.46f

@Composable
fun AvisoCanal(
    aviso: EstadoAvisoCanal?,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    var ultimoAviso by remember { mutableStateOf(aviso) }
    if (aviso != null) {
        ultimoAviso = aviso
    }

    val anchoMaximo = (dimensiones.anchoPantalla * FRACCION_ANCHO_MAX_AVISO - dimensiones.margenHorizontal)
        .coerceAtMost(420.dp)
        .coerceAtLeast(140.dp)
    val paddingHorizontal = (dimensiones.paddingPanel * 0.7f).coerceIn(12.dp, 24.dp)
    val paddingVertical = (dimensiones.paddingPanel * 0.45f).coerceIn(8.dp, 16.dp)

    AnimatedVisibility(
        visible = aviso != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.padding(
            horizontal = dimensiones.margenHorizontal,
            vertical = dimensiones.margenVertical,
        ),
    ) {
        val contenido = ultimoAviso ?: return@AnimatedVisibility
        Box(
            modifier = Modifier
                .widthIn(max = anchoMaximo)
                .background(
                    color = SuperficieOscura.copy(alpha = ALFA_FONDO_AVISO),
                    shape = RoundedCornerShape(10.dp),
                )
                .border(
                    border = BorderStroke(1.5.dp, AcentoPurpura),
                    shape = RoundedCornerShape(10.dp),
                )
                .padding(horizontal = paddingHorizontal, vertical = paddingVertical),
        ) {
            when (contenido) {
                is EstadoAvisoCanal.Canal -> {
                    val directo = contenido.directo
                    val nombreCanal = directo.nombreVisible.ifBlank { directo.login }
                    val categoriaLimpia = directo.categoria.trim()
                    val textoEspectadores = pluralStringResource(
                        R.plurals.cambio_canal_espectadores,
                        directo.espectadores.coerceAtLeast(0),
                        formatearEspectadores(directo.espectadores),
                    )
                    val estiloSecundario = MaterialTheme.typography.bodyMedium.escalar(
                        dimensiones.escalaTitulos,
                    )

                    Column {
                        Text(
                            text = nombreCanal,
                            style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
                            fontWeight = FontWeight.SemiBold,
                            color = TextoClaro,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        if (categoriaLimpia.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = categoriaLimpia,
                                    style = estiloSecundario,
                                    color = TextoSecundario,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Text(
                                    text = stringResource(
                                        R.string.cambio_canal_separador_espectadores,
                                        textoEspectadores,
                                    ),
                                    style = estiloSecundario,
                                    color = TextoSecundario,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        } else {
                            Text(
                                text = textoEspectadores,
                                style = estiloSecundario,
                                color = TextoSecundario,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                EstadoAvisoCanal.SinMasCanales -> {
                    Text(
                        text = stringResource(R.string.cambio_canal_sin_mas_en_vivo),
                        style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                        fontWeight = FontWeight.Medium,
                        color = TextoClaro,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
