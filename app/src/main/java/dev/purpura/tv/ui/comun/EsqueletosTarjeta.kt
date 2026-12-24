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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.purpura.tv.ui.theme.SuperficieOscura

/** Hueco con la forma y la altura de `TarjetaCategoria`. Sin animación. */
@Composable
fun EsqueletoTarjetaCategoria(
    modifier: Modifier = Modifier,
    conLinea: Boolean = false,
    conEtiquetas: Boolean = false,
) {
    val estilos = rememberEstilosTarjeta()
    Column(
        modifier = modifier
            .width(LocalDimensionesPantalla.current.anchoTarjetaCategoria)
            .padding(RellenoTarjeta),
    ) {
        MiniaturaEsqueleto(proporcion = 3f / 4f)
        Column(
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(SeparacionLineasTarjeta),
        ) {
            BarraEsqueleto(estilos.altoTitulo, 0.8f)
            if (conLinea) BarraEsqueleto(estilos.altoCategoria, 0.6f)
            if (conEtiquetas) {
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

/** Hueco con la forma y la altura de `TarjetaVideo`. Sin animación. */
@Composable
fun EsqueletoTarjetaVideo(
    modifier: Modifier = Modifier,
    conCanal: Boolean = false,
    conLinea: Boolean = false,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val estilos = rememberEstilosTarjeta()
    Column(
        modifier = modifier
            .width(dimensiones.anchoTarjeta)
            .padding(RellenoTarjeta),
    ) {
        MiniaturaEsqueleto(proporcion = 16f / 9f)
        Row(
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (conCanal) {
                Box(
                    modifier = Modifier
                        .size(avatarTarjeta(dimensiones.anchoTarjeta))
                        .background(SuperficieOscura, CircleShape),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SeparacionLineasTarjeta),
            ) {
                BarraEsqueleto(estilos.altoTitulo, 0.9f)
                if (conCanal) BarraEsqueleto(estilos.altoCanal, 0.55f)
                if (conLinea) BarraEsqueleto(estilos.altoCategoria, 0.7f)
            }
        }
    }
}

@Composable
private fun MiniaturaEsqueleto(proporcion: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(proporcion)
            .background(SuperficieOscura, FormaMiniatura),
    )
}
