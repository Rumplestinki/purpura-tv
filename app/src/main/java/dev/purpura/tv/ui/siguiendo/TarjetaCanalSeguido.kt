package dev.purpura.tv.ui.siguiendo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.CanalSeguido
import dev.purpura.tv.datos.seguidos.CanalSeguidoEnLista
import dev.purpura.tv.ui.comun.AvatarCanal
import dev.purpura.tv.ui.comun.DimensionesPantalla
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.formatearEspectadores
import dev.purpura.tv.ui.comun.obtenerIniciales
import dev.purpura.tv.ui.comun.pulsacionOk
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val FondoTarjetaCanal = Color(0xFF0A0A0D)
private val RojoEnVivo = Color(0xFFE91916)
private val FormaTarjetaCanal = RoundedCornerShape(12.dp)

/** Ancho de la tarjeta de un canal: más estrecha que las de video, como en Buscar. */
internal val DimensionesPantalla.anchoTarjetaCanal: Dp
    get() = (anchoTarjeta * 0.74f).coerceIn(124.dp, 184.dp)

/**
 * Un canal que sigues: foto redonda y nombre. Si está en vivo lleva el aro rojo, la marca «EN VIVO»
 * y sus espectadores. OK abre lo que diga [onClick]; OK mantenido, [onMantenerOk].
 */
@Composable
internal fun TarjetaCanalSeguido(
    canal: CanalSeguidoEnLista,
    onClick: () -> Unit,
    onMantenerOk: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val tamanoAvatar = (dimensiones.altoPantalla * 0.105f).coerceIn(44.dp, 72.dp)
    val nombre = canal.canal.nombreVisible
    val iniciales = remember(nombre) { obtenerIniciales(nombre) }
    val subtitulo = if (canal.enVivo) {
        pluralStringResource(
            R.plurals.canal_espectadores,
            canal.espectadores.coerceAtLeast(0),
            formatearEspectadores(canal.espectadores),
        )
    } else {
        stringResource(R.string.siguiendo_canal_desconectado)
    }
    val descripcion = if (canal.enVivo) {
        stringResource(R.string.siguiendo_canal_en_vivo_descripcion, nombre, subtitulo)
    } else {
        stringResource(R.string.siguiendo_canal_desconectado_descripcion, nombre)
    }
    val etiquetaPaginaCanal = stringResource(R.string.canal_accion_ver_pagina)

    Card(
        onClick = onClick,
        onLongClick = null,
        modifier = modifier
            .fillMaxWidth()
            .pulsacionOk(onCorta = onClick, onLarga = onMantenerOk, etiquetaLarga = etiquetaPaginaCanal)
            .semantics(mergeDescendants = true) { contentDescription = descripcion },
        shape = CardDefaults.shape(shape = FormaTarjetaCanal),
        colors = CardDefaults.colors(
            containerColor = FondoTarjetaCanal,
            focusedContainerColor = SuperficieOscura,
        ),
        scale = CardDefaults.scale(focusedScale = 1.05f),
        border = CardDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(3.dp, AcentoPurpura),
                shape = FormaTarjetaCanal,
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
                AvatarCanal(
                    avatarUrl = canal.avatarUrl,
                    iniciales = iniciales,
                    tamano = tamanoAvatar,
                    modifier = if (canal.enVivo) Modifier.border(2.dp, RojoEnVivo, CircleShape) else Modifier,
                )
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
                    text = nombre,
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 640, heightDp = 200)
@Composable
private fun PreviewTarjetaCanalSeguido() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                listOf(
                    muestraCanal(1, "UnCanalEnVivo", enVivo = true, espectadores = 12_345),
                    muestraCanal(2, "Un nombre larguísimo de canal", enVivo = false, espectadores = 0),
                    muestraCanal(3, "雑談チャンネル", enVivo = true, espectadores = 87),
                ).forEach { canal ->
                    Box(Modifier.size(width = LocalDimensionesPantalla.current.anchoTarjetaCanal, height = 150.dp)) {
                        TarjetaCanalSeguido(canal = canal, onClick = {}, onMantenerOk = {})
                    }
                }
            }
        }
    }
}

internal fun muestraCanal(n: Int, nombre: String, enVivo: Boolean, espectadores: Int) = CanalSeguidoEnLista(
    canal = CanalSeguido(id = n.toString(), login = "canal$n", nombreVisible = nombre, seguidoDesde = null),
    avatarUrl = null,
    esPartner = false,
    enVivo = enVivo,
    espectadores = espectadores,
)
