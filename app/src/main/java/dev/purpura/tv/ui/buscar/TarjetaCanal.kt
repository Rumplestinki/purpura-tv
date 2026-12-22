package dev.purpura.tv.ui.buscar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import dev.purpura.tv.datos.helix.CanalBusqueda
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.pulsacionOk
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val FondoTarjetaCanal = Color(0xFF0A0A0D)
private val RojoEnVivo = Color(0xFFE91916)

@Composable
fun TarjetaCanal(
    canal: CanalBusqueda,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMantenerOk: (() -> Unit)? = null,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val anchoTarjeta = (dimensiones.anchoTarjeta * 0.74f).coerceIn(124.dp, 184.dp)
    val tamanoAvatar = (dimensiones.altoPantalla * 0.105f).coerceIn(44.dp, 72.dp)
    val formaTarjeta = RoundedCornerShape(12.dp)
    val urlAvatar = canal.avatarUrl?.takeIf { it.isNotBlank() }
    val iniciales = remember(canal.nombreVisible) { obtenerInicialesCanal(canal.nombreVisible) }
    val accionLarga = resolverAccionLargaCanal(
        idCanal = canal.id,
        onMantenerOk = onMantenerOk,
    )
    val etiquetaPaginaCanal = stringResource(R.string.canal_accion_ver_pagina)

    val subtitulo = when {
        canal.enVivo && canal.categoria.isNotBlank() -> canal.categoria
        canal.enVivo && canal.titulo.isNotBlank() -> canal.titulo
        !canal.enVivo -> stringResource(R.string.buscar_desconectado)
        else -> ""
    }
    val descripcion = if (canal.enVivo) {
        stringResource(R.string.buscar_canal_en_vivo_descripcion, canal.nombreVisible, subtitulo)
    } else {
        stringResource(R.string.buscar_canal_desconectado_descripcion, canal.nombreVisible)
    }

    Card(
        onClick = onClick,
        onLongClick = null,
        modifier = modifier
            .width(anchoTarjeta)
            .then(
                if (accionLarga != null) {
                    Modifier.pulsacionOk(
                        onCorta = onClick,
                        onLarga = accionLarga,
                        etiquetaLarga = etiquetaPaginaCanal,
                    )
                } else {
                    Modifier
                },
            )
            .semantics(mergeDescendants = true) { contentDescription = descripcion },
        shape = CardDefaults.shape(shape = formaTarjeta),
        colors = CardDefaults.colors(
            containerColor = FondoTarjetaCanal,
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier.size(tamanoAvatar + 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(tamanoAvatar)
                        .clip(CircleShape)
                        .background(AcentoTenue)
                        .then(
                            if (canal.enVivo) {
                                Modifier.border(2.dp, RojoEnVivo, CircleShape)
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = iniciales,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 22.sp,
                            lineHeight = 26.sp,
                        ),
                        color = AcentoPurpuraClaro,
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

                if (canal.enVivo) {
                    Text(
                        text = stringResource(R.string.insignia_en_vivo),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .background(RojoEnVivo, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        color = Color.White,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = canal.nombreVisible,
                    color = TextoClaro,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = subtitulo,
                    color = TextoSecundario,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

internal enum class AccionTarjetaCanal {
    ABRIR_DIRECTO,
    ABRIR_PAGINA_CANAL,
}

internal fun decidirAccionCanalBusqueda(
    enVivo: Boolean,
    esPulsacionLarga: Boolean,
): AccionTarjetaCanal = if (enVivo && !esPulsacionLarga) {
    AccionTarjetaCanal.ABRIR_DIRECTO
} else {
    AccionTarjetaCanal.ABRIR_PAGINA_CANAL
}

internal fun resolverAccionLargaCanal(
    idCanal: String,
    onMantenerOk: (() -> Unit)?,
): (() -> Unit)? = if (onMantenerOk != null && idCanal.isNotBlank()) onMantenerOk else null

internal fun obtenerInicialesCanal(nombre: String): String {
    val palabras = nombre.trim().split(Regex("[\\s_-]+")).filter { it.isNotEmpty() }
    if (palabras.size >= 2) {
        return "${palabras[0].first()}${palabras[1].first()}".uppercase()
    }
    return palabras.firstOrNull().orEmpty().take(2).uppercase().ifEmpty { "?" }
}
