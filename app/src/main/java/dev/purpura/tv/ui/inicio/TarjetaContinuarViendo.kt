package dev.purpura.tv.ui.inicio

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.datos.progreso.ProgresoVod
import dev.purpura.tv.datos.progreso.TiempoRestante
import dev.purpura.tv.datos.progreso.calcularFraccionProgreso
import dev.purpura.tv.datos.progreso.calcularTiempoRestante
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.pulsacionOk
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val FondoTarjetaProgreso = Color(0xFF0A0A0D)
private val FondoMarcadorTop = Color(0xFF23183A)
private val FondoMarcadorBottom = Color(0xFF12101A)
private val FondoInsigniaFallback = Color(0xCC000000)
private val FondoPistaBarra = Color(0x99000000)

@Composable
fun TarjetaContinuarViendo(
    progreso: ProgresoVod,
    onClick: () -> Unit,
    onAbrirOpciones: () -> Unit,
    modifier: Modifier = Modifier,
    habilitado: Boolean = true,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val formaTarjeta = RoundedCornerShape(12.dp)
    val urlLimpia = progreso.miniaturaUrl?.takeIf { it.isNotBlank() }
    val fraccion = remember(progreso.posicionMs, progreso.duracionMs) {
        calcularFraccionProgreso(progreso.posicionMs, progreso.duracionMs)
    }
    val textoRestante = textoTiempoRestante(progreso.posicionMs, progreso.duracionMs)
    val etiquetaOpciones = stringResource(R.string.inicio_accion_opciones_video)
    val descripcion = if (progreso.canal.isNotBlank()) {
        stringResource(
            R.string.inicio_tarjeta_vod_descripcion,
            progreso.titulo,
            progreso.canal,
            textoRestante,
        )
    } else {
        stringResource(
            R.string.inicio_tarjeta_vod_sin_canal_descripcion,
            progreso.titulo,
            textoRestante,
        )
    }

    Card(
        onClick = onClick,
        onLongClick = null,
        modifier = modifier
            .width(dimensiones.anchoTarjeta)
            .pulsacionOk(
                onCorta = onClick,
                onLarga = onAbrirOpciones,
                habilitado = habilitado,
                etiquetaLarga = etiquetaOpciones,
            )
            .onPreviewKeyEvent { evento ->
                if (evento.key == Key.Menu) {
                    if (evento.type == KeyEventType.KeyUp) {
                        onAbrirOpciones()
                    }
                    true
                } else {
                    false
                }
            }
            .semantics(mergeDescendants = true) { contentDescription = descripcion },
        shape = CardDefaults.shape(shape = formaTarjeta),
        colors = CardDefaults.colors(
            containerColor = FondoTarjetaProgreso,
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
                            colors = listOf(FondoMarcadorTop, FondoMarcadorBottom),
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
                            .background(FondoInsigniaFallback, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "VOD",
                            color = AcentoPurpuraClaro,
                            fontSize = (13f * dimensiones.escalaTitulos).sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(5.dp)
                        .background(FondoPistaBarra),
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = progreso.titulo,
                    color = TextoClaro,
                    fontSize = (15f * dimensiones.escalaTitulos).sp,
                    lineHeight = (19f * dimensiones.escalaTitulos).sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = progreso.canal,
                    color = TextoSecundario,
                    fontSize = (13f * dimensiones.escalaTitulos).sp,
                    lineHeight = (17f * dimensiones.escalaTitulos).sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    minLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = textoRestante,
                    color = AcentoPurpuraClaro,
                    fontSize = (13f * dimensiones.escalaTitulos).sp,
                    lineHeight = (17f * dimensiones.escalaTitulos).sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun textoTiempoRestante(posicionMs: Long, duracionMs: Long): String =
    when (val restante = calcularTiempoRestante(posicionMs, duracionMs)) {
        TiempoRestante.MenosDeUnMinuto -> stringResource(R.string.inicio_tiempo_restante_menos_minuto)
        is TiempoRestante.SoloMinutos -> if (restante.minutos == 1L) {
            stringResource(R.string.inicio_tiempo_restante_un_minuto)
        } else {
            stringResource(R.string.inicio_tiempo_restante_minutos, restante.minutos)
        }
        is TiempoRestante.SoloHoras -> if (restante.horas == 1L) {
            stringResource(R.string.inicio_tiempo_restante_una_hora)
        } else {
            stringResource(R.string.inicio_tiempo_restante_horas, restante.horas)
        }
        is TiempoRestante.HorasYMinutos -> if (restante.horas == 1L) {
            stringResource(R.string.inicio_tiempo_restante_una_hora_minutos, restante.minutos)
        } else {
            stringResource(
                R.string.inicio_tiempo_restante_horas_minutos,
                restante.horas,
                restante.minutos,
            )
        }
    }
