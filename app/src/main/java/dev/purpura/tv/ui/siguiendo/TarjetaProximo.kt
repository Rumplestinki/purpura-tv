package dev.purpura.tv.ui.siguiendo

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.DirectoProgramado
import dev.purpura.tv.datos.seguidos.ProximoSeguido
import dev.purpura.tv.ui.comun.AvatarCanal
import dev.purpura.tv.ui.comun.FormaMiniatura
import dev.purpura.tv.ui.comun.GrisCategoria
import dev.purpura.tv.ui.comun.LineaTarjeta
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.NombreCanal
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.RotuloMiniatura
import dev.purpura.tv.ui.comun.SeparacionLineasTarjeta
import dev.purpura.tv.ui.comun.TarjetaTwitch
import dev.purpura.tv.ui.comun.obtenerIniciales
import dev.purpura.tv.ui.comun.rememberEstilosTarjeta
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import dev.purpura.tv.ui.theme.TextoClaro
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** La app solo está en español, sea cual sea el idioma del aparato. */
private val IDIOMA_APP: Locale = Locale("es", "ES")

/** Alto que se deja libre arriba para el rótulo del «cuándo» (con letra grande también). */
private val RESERVA_ROTULO = 52.dp

/** El texto de [cuando] en español: «Empieza en 8 minutos», «Hoy a las 20:00»… */
@Composable
internal fun textoCuandoEmpieza(cuando: CuandoEmpieza): String = when (cuando) {
    CuandoEmpieza.Ahora -> stringResource(R.string.siguiendo_empieza_ahora)
    is CuandoEmpieza.EnMinutos ->
        pluralStringResource(R.plurals.siguiendo_empieza_en_minutos, cuando.minutos, cuando.minutos)
    is CuandoEmpieza.Hoy -> stringResource(R.string.siguiendo_empieza_hoy, cuando.hora)
    is CuandoEmpieza.Manana -> stringResource(R.string.siguiendo_empieza_manana, cuando.hora)
    is CuandoEmpieza.DiaDeSemana -> stringResource(R.string.siguiendo_empieza_dia, cuando.dia, cuando.hora)
    is CuandoEmpieza.Fecha -> cuando.texto
}

/** Cuándo empieza [inicio], siempre en español, con la zona y el reloj (12 o 24 horas) del aparato. */
@Composable
internal fun rememberCuandoEmpieza(inicio: Instant, ahora: Instant): CuandoEmpieza {
    val contexto = LocalContext.current
    val usar24Horas = remember(contexto) { DateFormat.is24HourFormat(contexto) }
    return remember(inicio, ahora, usar24Horas) {
        cuandoEmpieza(inicio, ahora, ZoneId.systemDefault(), IDIOMA_APP, usar24Horas)
    }
}

/**
 * Un directo programado: la foto del canal sobre fondo suave con el «cuándo» en una esquina; debajo,
 * el título («Sin título» si no trae), el canal y la categoría si la hay.
 */
@Composable
internal fun TarjetaProximo(
    proximo: ProximoSeguido,
    ahora: Instant,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val estilos = rememberEstilosTarjeta()
    val sinTitulo = stringResource(R.string.siguiendo_proximo_sin_titulo)
    val titulo = tituloDeProximo(proximo.programado.titulo, proximo.programado.categoria, sinTitulo)
    val cuando = textoCuandoEmpieza(rememberCuandoEmpieza(proximo.programado.inicio, ahora))
    val descripcion = stringResource(R.string.siguiendo_proximo_descripcion, titulo, proximo.nombreCanal, cuando)
    val tamanoFoto = (dimensiones.anchoTarjeta * 0.34f).coerceIn(48.dp, 88.dp)

    TarjetaTwitch(
        onClick = onClick,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = descripcion },
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(FormaMiniatura)
                .background(AcentoTenue),
        ) {
            // El rótulo va arriba a la izquierda y la foto abajo: con lo que sobre de alto, no se pisan.
            val foto = (maxHeight - RESERVA_ROTULO).coerceIn(28.dp, tamanoFoto)
            RotuloMiniatura(
                texto = cuando,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                colorTexto = AcentoPurpuraClaro,
            )
            AvatarCanal(
                avatarUrl = proximo.avatarUrl,
                iniciales = remember(proximo.nombreCanal) { obtenerIniciales(proximo.nombreCanal) },
                tamano = foto,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp),
            )
        }
        Column(
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(SeparacionLineasTarjeta),
        ) {
            LineaTarjeta(titulo, TextoClaro, estilos.titulo, estilos.altoTitulo)
            NombreCanal(nombre = proximo.nombreCanal, esPartner = proximo.esPartner, estilos = estilos)
            // El hueco se guarda aunque no haya categoría, para que todas las tarjetas midan igual.
            LineaTarjeta(proximo.programado.categoria, GrisCategoria, estilos.categoria, estilos.altoCategoria)
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 960, heightDp = 260)
@Composable
private fun PreviewTarjetaProximo() {
    val ahora = Instant.parse("2026-12-22T12:00:00Z")
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                muestrasProximos(ahora).take(3).forEach { TarjetaProximo(it, ahora, onClick = {}) }
            }
        }
    }
}

internal fun muestrasProximos(ahora: Instant): List<ProximoSeguido> = listOf(
    ProximoSeguido(
        programado = DirectoProgramado(
            id = "p1",
            inicio = ahora.plusSeconds(8 * 60),
            fin = null,
            titulo = "Hoy toca terminar el juego",
            categoria = "Elden Ring",
        ),
        idCanal = "1",
        loginCanal = "canal1",
        nombreCanal = "UnCanal",
        avatarUrl = null,
        esPartner = true,
    ),
    ProximoSeguido(
        programado = DirectoProgramado(
            id = "p2",
            inicio = ahora.plusSeconds(26 * 3600),
            fin = null,
            titulo = "",
            categoria = "",
        ),
        idCanal = "2",
        loginCanal = "canal2",
        nombreCanal = "OtroCanalConNombreLargo",
        avatarUrl = null,
        esPartner = false,
    ),
    ProximoSeguido(
        programado = DirectoProgramado(
            id = "p3",
            inicio = ahora.plusSeconds(4 * 24 * 3600),
            fin = null,
            titulo = "雑談配信",
            categoria = "Just Chatting",
        ),
        idCanal = "3",
        loginCanal = "canal3",
        nombreCanal = "雑談チャンネル",
        avatarUrl = null,
        esPartner = false,
    ),
)
