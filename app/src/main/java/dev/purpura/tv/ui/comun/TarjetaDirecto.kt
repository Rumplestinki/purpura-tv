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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val RojoEnDirecto = Color(0xFFE91916)
private val FondoEspectadores = Color(0xCC000000)

@Composable
fun TarjetaDirecto(
    directo: Directo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMantenerOk: (() -> Unit)? = null,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val estilos = rememberEstilosTarjeta()
    val accionLarga = resolverAccionLargaDirecto(
        idCanal = directo.idCanal,
        onMantenerOk = onMantenerOk,
    )
    val etiquetaPaginaCanal = stringResource(R.string.canal_accion_ver_pagina)
    val descripcion = pluralStringResource(
        R.plurals.tarjeta_directo_descripcion,
        directo.espectadores.coerceAtLeast(0),
        directo.nombreVisible,
        formatearEspectadores(directo.espectadores),
        directo.titulo,
        directo.categoria,
    )
    val etiquetas = remember(directo.etiquetas) {
        directo.etiquetas.filter { it.isNotBlank() }.take(MAXIMO_ETIQUETAS_TARJETA)
    }

    TarjetaTwitch(
        onClick = onClick,
        modifier = modifier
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
    ) {
        MiniaturaDirecto(directo = directo)
        Row(
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AvatarCanal(
                avatarUrl = directo.avatarUrl,
                iniciales = obtenerIniciales(directo.nombreVisible),
                tamano = avatarTarjeta(dimensiones.anchoTarjeta),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SeparacionLineasTarjeta),
            ) {
                Text(
                    text = directo.titulo,
                    color = TextoClaro,
                    style = estilos.titulo,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(estilos.altoTitulo),
                )
                NombreCanal(directo = directo, estilos = estilos)
                Text(
                    text = directo.categoria,
                    color = GrisCategoria,
                    style = estilos.categoria,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(estilos.altoCategoria),
                )
                FilaEtiquetas(
                    etiquetas = etiquetas,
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
private fun MiniaturaDirecto(directo: Directo) {
    val urlMiniatura = directo.miniaturaUrl?.takeIf { it.isNotBlank() }
    val tamanoTexto = rememberEstilosTarjeta().etiqueta.fontSize
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(FormaMiniatura)
            .background(SuperficieOscura),
    ) {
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
                .padding(6.dp)
                .background(RojoEnDirecto, RoundedCornerShape(3.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color.White,
            fontSize = tamanoTexto,
            lineHeight = tamanoTexto * 1.2f,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = pluralStringResource(
                R.plurals.canal_espectadores,
                directo.espectadores.coerceAtLeast(0),
                formatearEspectadoresCompleto(directo.espectadores),
            ),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
                .background(FondoEspectadores, RoundedCornerShape(3.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            color = TextoClaro,
            fontSize = tamanoTexto,
            lineHeight = tamanoTexto * 1.2f,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NombreCanal(directo: Directo, estilos: EstilosTarjeta) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(estilos.altoCanal),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = directo.nombreVisible,
            color = TextoSecundario,
            style = estilos.canal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (directo.esPartner) {
            InsigniaSocio(
                tamano = estilos.altoCanal * 0.8f,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

internal enum class AccionTarjetaDirecto {
    ABRIR_DIRECTO,
    ABRIR_PAGINA_CANAL,
}

internal fun decidirAccionDirecto(
    idCanal: String?,
    tieneAccionLarga: Boolean,
    esPulsacionLarga: Boolean,
): AccionTarjetaDirecto = if (esPulsacionLarga && tieneAccionLarga && !idCanal.isNullOrBlank()) {
    AccionTarjetaDirecto.ABRIR_PAGINA_CANAL
} else {
    AccionTarjetaDirecto.ABRIR_DIRECTO
}

internal fun resolverAccionLargaDirecto(
    idCanal: String?,
    onMantenerOk: (() -> Unit)?,
): (() -> Unit)? = if (
    decidirAccionDirecto(
        idCanal = idCanal,
        tieneAccionLarga = onMantenerOk != null,
        esPulsacionLarga = true,
    ) == AccionTarjetaDirecto.ABRIR_PAGINA_CANAL
) {
    onMantenerOk
} else {
    null
}

internal fun obtenerIniciales(nombre: String): String {
    val palabras = nombre.trim().split(Regex("[\\s_-]+")).filter { it.isNotEmpty() }
    if (palabras.size >= 2) {
        return "${palabras[0].first()}${palabras[1].first()}".uppercase()
    }
    return palabras.firstOrNull().orEmpty().take(2).uppercase()
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 1280, heightDp = 720)
@Composable
fun PreviewTarjetasDirectoMultiIdioma() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            val dimensiones = LocalDimensionesPantalla.current
            val foto = "https://static-cdn.jtvnw.net/jtv_user_pictures/ejemplo.png"
            val muestra = listOf(
                Directo(
                    login = "con_foto",
                    nombreVisible = "Configuración",
                    titulo = "Jugando rápido en directo",
                    categoria = "Categoría",
                    espectadores = 14329,
                    avatarUrl = foto,
                    etiquetas = listOf("Español", "Competitivo"),
                    esPartner = true,
                ),
                Directo(
                    login = "sin_foto_sin_etiquetas",
                    nombreVisible = "Sin foto",
                    titulo = "Un directo sin etiquetas",
                    categoria = "Just Chatting",
                    espectadores = 1,
                ),
                Directo(
                    login = "etiquetas_largas",
                    nombreVisible = "EtiquetasLargas",
                    titulo = "Etiquetas que no caben en la tarjeta",
                    categoria = "Aventura",
                    espectadores = 350177,
                    etiquetas = listOf(
                        "Una etiqueta muy pero que muy larga que no cabe",
                        "Corta",
                        "Otra",
                    ),
                ),
                Directo(
                    login = "jp_stream",
                    nombreVisible = "布団ちゃんと申します",
                    titulo = "あにーやってるー？放送！",
                    categoria = "雑談・ゲーム",
                    espectadores = 16300,
                    etiquetas = listOf("日本語", "雑談"),
                    esPartner = true,
                ),
                Directo(
                    login = "kr_stream",
                    nombreVisible = "페이커_방송국",
                    titulo = "랭크 게임 달리는 중입니다!",
                    categoria = "리그 오브 레전드",
                    espectadores = 8007,
                    etiquetas = listOf("한국어", "랭크", "솔로"),
                ),
                Directo(
                    login = "th_stream",
                    nombreVisible = "สตรีมเมอร์ไทย",
                    titulo = "เล่นเกมสนุกๆ กับเพื่อนวันนี้",
                    categoria = "เกมผจญภัย",
                    espectadores = 4200,
                    etiquetas = listOf("ภาษาไทย", "เกม"),
                ),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FondoOled)
                    .padding(horizontal = dimensiones.margenHorizontal, vertical = dimensiones.margenVertical),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
                ) {
                    muestra.forEach { directo ->
                        TarjetaDirecto(
                            directo = directo,
                            onClick = {},
                        )
                    }
                }
            }
        }
    }
}
