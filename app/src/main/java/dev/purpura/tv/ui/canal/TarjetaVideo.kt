package dev.purpura.tv.ui.canal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.helix.Vod
import dev.purpura.tv.datos.helix.formatearSegundosDuracion
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.formatearEspectadores
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val FondoTarjetaVideo = Color(0xFF0A0A0D)
private val FondoDuracion = Color(0xCC000000)

@Composable
private fun textoVistas(vistas: Int): String =
    pluralStringResource(R.plurals.canal_vistas, vistas.coerceAtLeast(0), formatearEspectadores(vistas))

@Composable
fun TarjetaVod(
    vod: Vod,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fecha = remember(vod.fecha) { formatearFechaCortaCanal(vod.fecha) }
    val vistasTexto = textoVistas(vod.vistas)
    val meta = remember(vistasTexto, fecha) {
        if (fecha.isNotBlank()) "$vistasTexto · $fecha" else vistasTexto
    }
    val etiquetaMarcador = stringResource(R.string.canal_vod_en_curso)

    TarjetaVideo(
        titulo = vod.titulo,
        miniaturaUrl = vod.miniaturaUrl,
        duracion = vod.duracion,
        meta = meta,
        etiquetaSinMiniatura = etiquetaMarcador,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
fun TarjetaClip(
    clip: Clip,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val duracion = remember(clip.duracionSegundos) {
        if (clip.duracionSegundos > 0) {
            formatearSegundosDuracion(clip.duracionSegundos.toLong())
        } else {
            ""
        }
    }
    val fecha = remember(clip.fecha) { formatearFechaCortaCanal(clip.fecha) }
    val vistasTexto = textoVistas(clip.vistas)
    val creadorTexto = if (clip.creador.isNotBlank()) {
        stringResource(R.string.canal_clip_creador, clip.creador)
    } else {
        ""
    }
    val meta = remember(vistasTexto, fecha, creadorTexto) {
        listOf(vistasTexto, fecha, creadorTexto)
            .filter { it.isNotBlank() }
            .joinToString(separator = " · ")
    }

    TarjetaVideo(
        titulo = clip.titulo,
        miniaturaUrl = clip.miniaturaUrl,
        duracion = duracion,
        meta = meta,
        etiquetaSinMiniatura = null,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
fun TarjetaVideo(
    titulo: String,
    miniaturaUrl: String?,
    duracion: String,
    meta: String,
    etiquetaSinMiniatura: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val formaTarjeta = RoundedCornerShape(12.dp)
    val urlLimpia = miniaturaUrl?.takeIf { it.isNotBlank() }
    val descripcion = stringResource(R.string.canal_tarjeta_video_descripcion, titulo, meta)

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = descripcion },
        shape = CardDefaults.shape(shape = formaTarjeta),
        colors = CardDefaults.colors(
            containerColor = FondoTarjetaVideo,
            focusedContainerColor = SuperficieOscura,
        ),
        scale = CardDefaults.scale(focusedScale = 1.05f),
        border = CardDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(3.dp, AcentoPurpura),
                shape = formaTarjeta,
            ),
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(AcentoTenue, SuperficieOscura),
                        ),
                    ),
            ) {
                if (urlLimpia != null) {
                    AsyncImage(
                        model = urlLimpia,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .background(FondoDuracion, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = etiquetaSinMiniatura?.takeIf { it.isNotBlank() } ?: "VOD",
                            color = AcentoPurpuraClaro,
                            fontSize = (13f * dimensiones.escalaTitulos).sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }

                if (duracion.isNotBlank()) {
                    Text(
                        text = duracion,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .background(FondoDuracion, RoundedCornerShape(4.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        color = TextoClaro,
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = titulo,
                    color = TextoClaro,
                    fontSize = (15f * dimensiones.escalaTitulos).sp,
                    lineHeight = (19f * dimensiones.escalaTitulos).sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = meta,
                    color = TextoSecundario,
                    fontSize = (13f * dimensiones.escalaTitulos).sp,
                    lineHeight = (17f * dimensiones.escalaTitulos).sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
