package dev.purpura.tv.ui.comun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.helix.Vod
import dev.purpura.tv.datos.helix.formatearSegundosDuracion
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import java.time.Instant

private val FondoPistaProgreso = Color(0x99000000)
private val AltoProgreso = 4.dp

/** Canal que se muestra bajo la miniatura; sin foto se ven sus iniciales. */
@Immutable
data class CanalTarjeta(
    val nombre: String,
    val avatarUrl: String? = null,
    val esPartner: Boolean = false,
)

/** [linea] es la línea gris (la categoría, si se sabe); [progreso] va de 0 a 1. */
@Composable
fun TarjetaVod(
    vod: Vod,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    canal: CanalTarjeta? = null,
    linea: String = "",
    reservarLinea: Boolean = false,
    progreso: Float? = null,
) {
    TarjetaVideo(
        titulo = vod.titulo,
        miniaturaUrl = vod.miniaturaUrl,
        duracion = vod.duracion,
        vistas = textoVistas(vod.vistas, corto = true),
        hace = textoHace(vod.fecha, corto = true),
        vistasLeidas = textoVistas(vod.vistas, corto = false),
        haceLeido = textoHace(vod.fecha, corto = false),
        onClick = onClick,
        modifier = modifier,
        canal = canal,
        linea = linea,
        reservarLinea = reservarLinea,
        progreso = progreso,
        textoSinMiniatura = stringResource(R.string.canal_vod_en_curso),
    )
}

/** La línea gris es «Clip de …»; su hueco se guarda siempre, aunque no se sepa el autor. */
@Composable
fun TarjetaClip(
    clip: Clip,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    canal: CanalTarjeta? = null,
) {
    val duracion = remember(clip.duracionSegundos) {
        if (clip.duracionSegundos > 0) formatearSegundosDuracion(clip.duracionSegundos.toLong()) else ""
    }
    TarjetaVideo(
        titulo = clip.titulo,
        miniaturaUrl = clip.miniaturaUrl,
        duracion = duracion,
        vistas = textoVistas(clip.vistas, corto = true),
        hace = textoHace(clip.fecha, corto = true),
        vistasLeidas = textoVistas(clip.vistas, corto = false),
        haceLeido = textoHace(clip.fecha, corto = false),
        onClick = onClick,
        modifier = modifier,
        canal = canal,
        linea = if (clip.creador.isNotBlank()) {
            stringResource(R.string.tarjeta_clip_autor, clip.creador)
        } else {
            ""
        },
        reservarLinea = true,
    )
}

/**
 * Tarjeta de un video con aire de Twitch. Los textos vacíos no se pintan; con [reservarLinea] la
 * línea gris guarda su hueco. [vistas] y [hace] van juntos en la miniatura, así que conviene que sean
 * cortos; [vistasLeidas] y [haceLeido] son lo que dice el lector de pantalla. Para OK mantenido, pasa
 * `pulsacionOk` en [modifier].
 *
 * En una fila mide `anchoTarjeta`; en una rejilla, pásale `Modifier.tarjetaEnRejilla()`.
 */
@Composable
fun TarjetaVideo(
    titulo: String,
    miniaturaUrl: String?,
    duracion: String,
    vistas: String,
    hace: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    canal: CanalTarjeta? = null,
    linea: String = "",
    reservarLinea: Boolean = false,
    progreso: Float? = null,
    textoSinMiniatura: String = "",
    vistasLeidas: String = vistas,
    haceLeido: String = hace,
) {
    val estilos = rememberEstilosTarjeta()
    val detalles = remember(canal, linea, duracion, vistasLeidas, haceLeido) {
        unirDescripcion(canal?.nombre.orEmpty(), linea, duracion, vistasLeidas, haceLeido)
    }
    val descripcion = stringResource(R.string.canal_tarjeta_video_descripcion, titulo, detalles)

    TarjetaTwitch(
        onClick = onClick,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = descripcion },
    ) {
        MiniaturaVideo(
            url = miniaturaUrl?.takeIf { it.isNotBlank() },
            duracion = duracion,
            vistas = vistas,
            hace = hace,
            progreso = progreso,
            textoSinMiniatura = textoSinMiniatura,
        )
        Row(
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (canal != null) {
                AvatarCanal(
                    avatarUrl = canal.avatarUrl,
                    iniciales = remember(canal.nombre) { obtenerIniciales(canal.nombre) },
                    tamano = avatarTarjeta(LocalDimensionesPantalla.current.anchoTarjeta),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SeparacionLineasTarjeta),
            ) {
                TituloTarjeta(titulo, TextoClaro, estilos.titulo, estilos.altoTitulo)
                if (canal != null) {
                    NombreCanal(nombre = canal.nombre, esPartner = canal.esPartner, estilos = estilos)
                }
                if (reservarLinea || linea.isNotBlank()) {
                    LineaTarjeta(linea, GrisCategoria, estilos.categoria, estilos.altoCategoria)
                }
            }
        }
    }
}

@Composable
private fun MiniaturaVideo(
    url: String?,
    duracion: String,
    vistas: String,
    hace: String,
    progreso: Float?,
    textoSinMiniatura: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(FormaMiniatura)
            .background(SuperficieOscura),
    ) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (textoSinMiniatura.isNotBlank()) {
            RotuloMiniatura(
                texto = textoSinMiniatura,
                modifier = Modifier.align(Alignment.Center),
                colorTexto = AcentoPurpuraClaro,
            )
        }
        if (duracion.isNotBlank()) {
            RotuloMiniatura(texto = duracion, modifier = Modifier.align(Alignment.TopStart).padding(6.dp))
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Si no caben los dos, se recortan las vistas y la fecha queda entera.
            Box(modifier = Modifier.weight(1f)) {
                if (vistas.isNotBlank()) RotuloMiniatura(texto = vistas)
            }
            if (hace.isNotBlank()) RotuloMiniatura(texto = hace)
        }
        if (progreso != null) {
            BarraProgreso(fraccion = progreso, modifier = Modifier.align(Alignment.BottomStart))
        }
    }
}

@Composable
private fun BarraProgreso(fraccion: Float, modifier: Modifier = Modifier) {
    val color = AcentoPurpura
    val visto = fraccionVisible(fraccion)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(AltoProgreso)
            .drawBehind {
                drawRect(FondoPistaProgreso)
                drawRect(color, size = size.copy(width = size.width * visto))
            },
    )
}

/** Entre 0 y 1; una duración desconocida (división entre cero) cuenta como 0. */
internal fun fraccionVisible(fraccion: Float): Float =
    if (fraccion.isNaN()) 0f else fraccion.coerceIn(0f, 1f)

internal fun leerInstante(iso: String): Instant? = runCatching { Instant.parse(iso.trim()) }.getOrNull()

private const val VISTAS_DESDE_MIL = 10_000

/** Hasta 9999 se ve la cifra entera; desde 10.000, «12,3 mil». */
internal fun formatearVistasCortas(vistas: Int): String =
    if (vistas < VISTAS_DESDE_MIL) formatearEspectadoresCompleto(vistas) else formatearEspectadores(vistas)

@Composable
private fun textoVistas(vistas: Int, corto: Boolean): String = pluralStringResource(
    R.plurals.canal_vistas,
    vistas.coerceAtLeast(0),
    if (corto) formatearVistasCortas(vistas) else formatearEspectadoresCompleto(vistas),
)

@Composable
private fun textoHace(fechaIso: String, corto: Boolean): String {
    val instante = remember(fechaIso) { leerInstante(fechaIso) } ?: return ""
    val ahora = remember(fechaIso) { Instant.now() }
    return if (corto) formatearHaceCorto(instante, ahora) else formatearHace(instante, ahora)
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 960, heightDp = 260)
@Composable
private fun PreviewTarjetasVideo() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TarjetaVideo(
                    titulo = "Un título larguísimo que no cabe en una sola línea de la tarjeta",
                    miniaturaUrl = null,
                    duracion = "9:23:48",
                    vistas = "1.189.087 vistas",
                    hace = "hace 13 días",
                    onClick = {},
                    canal = CanalTarjeta("UnCanalConNombreMuyLargo", esPartner = true),
                    linea = "Charlando",
                    progreso = 0.4f,
                )
                TarjetaVideo(
                    titulo = "Sin datos opcionales",
                    miniaturaUrl = null,
                    duracion = "",
                    vistas = "1 vista",
                    hace = "",
                    onClick = {},
                    textoSinMiniatura = "En curso",
                )
                TarjetaVideo(
                    titulo = "あにーやってるー？放送！",
                    miniaturaUrl = null,
                    duracion = "0:30",
                    vistas = "2543 vistas",
                    hace = "ayer",
                    onClick = {},
                    canal = CanalTarjeta("布団ちゃんと申します"),
                    linea = "Clip de 雑談",
                )
                EsqueletoTarjetaVideo(conCanal = true, conLinea = true)
            }
        }
    }
}

/** Título corto (no se mueve) y largo (con el foco espera 1 s y se desliza), uno junto al otro. */
@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 640, heightDp = 260)
@Composable
private fun PreviewTitulosCortoYLargo() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TarjetaVideo(
                    titulo = "Grand Theft Auto V",
                    miniaturaUrl = null,
                    duracion = "1:02:03",
                    vistas = "10 vistas",
                    hace = "ayer",
                    onClick = {},
                )
                TarjetaVideo(
                    titulo = "VEIN STREAMER UNIVERSITY: la gran final de la temporada con todos los invitados",
                    miniaturaUrl = null,
                    duracion = "9:23:48",
                    vistas = "1.189.087 vistas",
                    hace = "hace 13 días",
                    onClick = {},
                )
            }
        }
    }
}
