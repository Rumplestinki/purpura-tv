package dev.purpura.tv.ui.comun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.purpura.tv.ui.theme.SuperficieOscura

/** Hueco con la forma de `TarjetaDirecto` y su misma altura, para la carga. Sin animación. */
@Composable
fun EsqueletoTarjetaDirecto(modifier: Modifier = Modifier) {
    val dimensiones = LocalDimensionesPantalla.current
    val estilos = rememberEstilosTarjeta()
    Column(
        modifier = modifier
            .width(dimensiones.anchoTarjeta)
            .padding(RellenoTarjeta),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(FormaMiniatura)
                .background(SuperficieOscura),
        )
        Row(
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.size(avatarTarjeta(dimensiones.anchoTarjeta)).background(SuperficieOscura, CircleShape))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeparacionLineasTarjeta)) {
                BarraEsqueleto(estilos.altoTitulo, 0.9f)
                BarraEsqueleto(estilos.altoCanal, 0.55f)
                BarraEsqueleto(estilos.altoCategoria, 0.7f)
                Row(modifier = Modifier.height(estilos.altoEtiquetas), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(estilos.altoEtiquetas)
                            .background(SuperficieOscura, RoundedCornerShape(50)),
                    )
                }
            }
        }
    }
}

@Composable
internal fun BarraEsqueleto(alto: Dp, fraccion: Float) {
    Box(modifier = Modifier.height(alto), contentAlignment = Alignment.CenterStart) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraccion)
                .height(alto * 0.6f)
                .background(SuperficieOscura, RoundedCornerShape(3.dp)),
        )
    }
}
