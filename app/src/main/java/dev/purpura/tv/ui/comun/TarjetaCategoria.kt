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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro

/** Lo justo para que «311,4 mil espectadores» quepa con siete carátulas por fila. */
private val TextoLinea = 11.5.sp

private val RosaNuevo = Color(0xFFFF75E6)

/** Ancho con el que la carátula mide lo previsto en `anchoCategoriaBusqueda`. */
internal val DimensionesPantalla.anchoTarjetaCategoria: Dp
    get() = anchoCategoriaBusqueda + RellenoTarjeta * 2

/**
 * Carátula 3:4 con el nombre debajo. [linea], [etiquetas] y [esNueva] son opcionales; con
 * [reservarLinea] y [reservarEtiquetas] su hueco se guarda aunque falten, para que toda la rejilla
 * mida igual. [lineaLeida] es lo que dice el lector de pantalla si [linea] va abreviada.
 *
 * En una fila mide `anchoTarjetaCategoria`; en una rejilla, pásale `Modifier.tarjetaEnRejilla()`.
 */
@Composable
fun TarjetaCategoria(
    categoria: Categoria,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    linea: String = "",
    lineaLeida: String = linea,
    etiquetas: List<String> = emptyList(),
    esNueva: Boolean = false,
    reservarLinea: Boolean = false,
    reservarEtiquetas: Boolean = false,
) {
    val estilos = rememberEstilosTarjeta()
    val textoNueva = stringResource(R.string.tarjeta_categoria_nueva)
    val visibles = remember(etiquetas) {
        etiquetas.filter { it.isNotBlank() }.take(MAXIMO_ETIQUETAS_TARJETA)
    }
    val descripcion = remember(categoria.nombre, lineaLeida, esNueva, textoNueva) {
        unirDescripcion(categoria.nombre, if (esNueva) textoNueva else "", lineaLeida)
    }

    TarjetaTwitch(
        onClick = onClick,
        ancho = LocalDimensionesPantalla.current.anchoTarjetaCategoria,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = descripcion },
    ) {
        CaratulaCategoria(categoria = categoria, textoNueva = if (esNueva) textoNueva else null)
        Column(
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(SeparacionLineasTarjeta),
        ) {
            TituloTarjeta(categoria.nombre, TextoClaro, estilos.titulo, estilos.altoTitulo)
            if (reservarLinea || linea.isNotBlank()) {
                val estiloLinea = remember(estilos) { estilos.categoria.copy(fontSize = TextoLinea) }
                LineaTarjeta(linea, GrisCategoria, estiloLinea, estilos.altoCategoria)
            }
            if (reservarEtiquetas || visibles.isNotEmpty()) {
                FilaEtiquetas(
                    etiquetas = visibles,
                    estilos = estilos,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(estilos.altoEtiquetas),
                )
            }
        }
    }
}

@Composable
private fun CaratulaCategoria(categoria: Categoria, textoNueva: String?) {
    val contexto = LocalContext.current
    val urlCaratula = categoria.caratulaUrl?.takeIf { it.isNotBlank() }
    val solicitud = remember(contexto, urlCaratula) {
        urlCaratula?.let { ImageRequest.Builder(contexto).data(it).crossfade(false).build() }
    }
    var falloCarga by remember(urlCaratula) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            // Sin recuadro, la tarjeta ya no redondea la carátula: hay que recortarla aquí.
            .clip(FormaMiniatura)
            .background(SuperficieOscura),
    ) {
        if (solicitud != null) {
            AsyncImage(
                model = solicitud,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { falloCarga = false },
                onError = { falloCarga = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (solicitud == null || falloCarga) {
            InicialCategoria(nombre = categoria.nombre, modifier = Modifier.align(Alignment.Center))
        }
        if (textoNueva != null) {
            RotuloMiniatura(
                texto = textoNueva,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                fondo = RosaNuevo,
                colorTexto = Color.Black,
                peso = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun InicialCategoria(nombre: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(52.dp)
            .background(AcentoTenue, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = remember(nombre) { obtenerInicialCategoria(nombre) },
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 24.sp, lineHeight = 28.sp),
            color = AcentoPurpuraClaro,
        )
    }
}

internal fun obtenerInicialCategoria(nombre: String): String =
    nombre.trim().firstOrNull()?.uppercase() ?: "?"

/** Lo que lee el lector de pantalla: los datos que haya, separados por comas. */
internal fun unirDescripcion(vararg datos: String): String =
    datos.filter { it.isNotBlank() }.joinToString(", ")

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 960, heightDp = 340)
@Composable
private fun PreviewTarjetasCategoria() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TarjetaCategoria(
                    categoria = Categoria("1", "The Legend of Zelda: Ocarina of Time", null),
                    onClick = {},
                    linea = "350,2 mil espectadores",
                    etiquetas = listOf("Aventura", "Una etiqueta larguísima"),
                    esNueva = true,
                )
                TarjetaCategoria(
                    categoria = Categoria("2", "Sin datos", null),
                    onClick = {},
                    reservarLinea = true,
                    reservarEtiquetas = true,
                )
                TarjetaCategoria(
                    categoria = Categoria("3", "雑談・ゲーム", null),
                    onClick = {},
                    linea = "3 de tus canales",
                    etiquetas = listOf("日本語", "雑談"),
                )
                EsqueletoTarjetaCategoria(conLinea = true, conEtiquetas = true)
            }
        }
    }
}
