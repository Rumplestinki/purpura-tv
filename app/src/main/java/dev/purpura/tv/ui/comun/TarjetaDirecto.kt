package dev.purpura.tv.ui.comun

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val FondoTarjeta = Color(0xFF0A0A0D)
private val RojoEnVivo = Color(0xFFE91916)
private val FondoEspectadores = Color(0xCC000000)
private val FondoIniciales = Color(0xFF1F1A2E)

@Composable
fun TarjetaDirecto(
    directo: Directo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val espectadoresTexto = formatearEspectadores(directo.espectadores)
    val iniciales = obtenerIniciales(directo.nombreVisible)
    val urlMiniatura = urlMiniaturaConCache(directo.miniaturaUrl)
    val descripcion = stringResource(
        R.string.tarjeta_directo_descripcion,
        directo.nombreVisible,
        espectadoresTexto,
        directo.titulo,
        directo.categoria,
    )
    val formaTarjeta = RoundedCornerShape(12.dp)

    Card(
        onClick = onClick,
        modifier = modifier
            .width(248.dp)
            .semantics(mergeDescendants = true) { contentDescription = descripcion },
        shape = CardDefaults.shape(shape = formaTarjeta),
        colors = CardDefaults.colors(
            containerColor = FondoTarjeta,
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
                    .background(SuperficieOscura),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(64.dp)
                        .background(FondoIniciales, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = iniciales,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 24.sp,
                            lineHeight = 28.sp,
                        ),
                        color = AcentoPurpuraClaro,
                    )
                }

                if (urlMiniatura != null) {
                    AsyncImage(
                        model = urlMiniatura,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Text(
                    text = stringResource(R.string.insignia_en_vivo),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .background(RojoEnVivo, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    color = Color.White,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                )

                Text(
                    text = espectadoresTexto,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .background(FondoEspectadores, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    color = TextoClaro,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = directo.nombreVisible,
                    color = TextoClaro,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = directo.titulo,
                    color = TextoClaro,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = directo.categoria,
                    color = TextoSecundario,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

internal fun obtenerIniciales(nombre: String): String {
    val palabras = nombre.trim().split(Regex("[\\s_-]+")).filter { it.isNotEmpty() }
    if (palabras.size >= 2) {
        return "${palabras[0].first()}${palabras[1].first()}".uppercase()
    }
    return palabras.firstOrNull().orEmpty().take(2).uppercase()
}

internal fun urlMiniaturaConCache(
    url: String?,
    ahoraMs: Long = System.currentTimeMillis(),
): String? {
    val limpia = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if ("?t=" in limpia || "&t=" in limpia) return limpia
    val bloque = (ahoraMs / 60_000L) / 5L
    val separador = if ('?' in limpia) '&' else '?'
    return "$limpia${separador}t=$bloque"
}
