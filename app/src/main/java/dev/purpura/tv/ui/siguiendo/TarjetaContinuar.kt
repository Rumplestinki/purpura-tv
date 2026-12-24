package dev.purpura.tv.ui.siguiendo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.formatearSegundosDuracion
import dev.purpura.tv.datos.progreso.ProgresoVod
import dev.purpura.tv.datos.progreso.TiempoRestante
import dev.purpura.tv.datos.progreso.calcularFraccionProgreso
import dev.purpura.tv.datos.progreso.calcularTiempoRestante
import dev.purpura.tv.ui.comun.FormaMiniatura
import dev.purpura.tv.ui.comun.GrisCategoria
import dev.purpura.tv.ui.comun.LineaTarjeta
import dev.purpura.tv.ui.comun.NombreCanal
import dev.purpura.tv.ui.comun.RotuloMiniatura
import dev.purpura.tv.ui.comun.SeparacionLineasTarjeta
import dev.purpura.tv.ui.comun.TarjetaTwitch
import dev.purpura.tv.ui.comun.TituloTarjeta
import dev.purpura.tv.ui.comun.rememberEstilosTarjeta
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro

private val FondoPistaProgreso = Color(0x99000000)

/** «Quedan 18 h 11 min»; el texto es de Siguiendo (el de Inicio vive en `ui/inicio`). */
@Composable
internal fun textoTiempoRestante(posicionMs: Long, duracionMs: Long): String =
    when (val restante = calcularTiempoRestante(posicionMs, duracionMs)) {
        TiempoRestante.MenosDeUnMinuto -> stringResource(R.string.siguiendo_restante_menos_minuto)
        is TiempoRestante.SoloMinutos -> if (restante.minutos == 1L) {
            stringResource(R.string.siguiendo_restante_un_minuto)
        } else {
            stringResource(R.string.siguiendo_restante_minutos, restante.minutos)
        }
        is TiempoRestante.SoloHoras -> if (restante.horas == 1L) {
            stringResource(R.string.siguiendo_restante_una_hora)
        } else {
            stringResource(R.string.siguiendo_restante_horas, restante.horas)
        }
        is TiempoRestante.HorasYMinutos -> if (restante.horas == 1L) {
            stringResource(R.string.siguiendo_restante_una_hora_minutos, restante.minutos)
        } else {
            stringResource(R.string.siguiendo_restante_horas_minutos, restante.horas, restante.minutos)
        }
    }

/**
 * Un video a medias: miniatura con su barra de progreso y, debajo, título, canal y cuánto queda,
 * alineados a la izquierda y sin círculo de foto (no hay foto del canal).
 */
@Composable
internal fun TarjetaContinuar(
    progreso: ProgresoVod,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val estilos = rememberEstilosTarjeta()
    val restante = textoTiempoRestante(progreso.posicionMs, progreso.duracionMs)
    val duracion = remember(progreso.duracionMs) { formatearSegundosDuracion(progreso.duracionMs / 1_000L) }
    val fraccion = remember(progreso.posicionMs, progreso.duracionMs) {
        calcularFraccionProgreso(progreso.posicionMs, progreso.duracionMs)
    }
    val miniatura = progreso.miniaturaUrl?.takeIf { it.isNotBlank() }
    val descripcion = listOf(progreso.titulo, progreso.canal, restante).filter { it.isNotBlank() }.joinToString(", ")

    TarjetaTwitch(
        onClick = onClick,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = descripcion },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(FormaMiniatura)
                .background(SuperficieOscura),
        ) {
            if (miniatura != null) {
                AsyncImage(
                    model = miniatura,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (duracion.isNotBlank()) {
                RotuloMiniatura(
                    texto = duracion,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(FondoPistaProgreso),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraccion)
                        .background(AcentoPurpura),
                )
            }
        }
        Column(
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(SeparacionLineasTarjeta),
        ) {
            TituloTarjeta(progreso.titulo, TextoClaro, estilos.titulo, estilos.altoTitulo)
            if (progreso.canal.isNotBlank()) {
                NombreCanal(nombre = progreso.canal, esPartner = false, estilos = estilos)
            }
            LineaTarjeta(restante, GrisCategoria, estilos.categoria, estilos.altoCategoria)
        }
    }
}
