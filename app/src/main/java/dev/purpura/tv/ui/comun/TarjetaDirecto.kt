package dev.purpura.tv.ui.comun

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.PurpuraTvTheme
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val FondoTarjeta = Color(0xFF0A0A0D)
private val RojoEnVivo = Color(0xFFE91916)
private val FondoEspectadores = Color(0xCC000000)

private val EstiloPlataformaSinPadding = PlatformTextStyle(
    includeFontPadding = false,
)

private val EstiloAltoLineaFijo = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
    mode = LineHeightStyle.Mode.Fixed,
)

private val EstiloNombreDirecto = TextStyle(
    fontSize = 16.sp,
    lineHeight = 24.sp,
    fontWeight = FontWeight.SemiBold,
    platformStyle = EstiloPlataformaSinPadding,
    lineHeightStyle = EstiloAltoLineaFijo,
)

private val EstiloTituloDirecto = TextStyle(
    fontSize = 15.sp,
    lineHeight = 23.sp,
    fontWeight = FontWeight.Normal,
    platformStyle = EstiloPlataformaSinPadding,
    lineHeightStyle = EstiloAltoLineaFijo,
)

private val EstiloCategoriaDirecto = TextStyle(
    fontSize = 14.sp,
    lineHeight = 22.sp,
    fontWeight = FontWeight.Normal,
    platformStyle = EstiloPlataformaSinPadding,
    lineHeightStyle = EstiloAltoLineaFijo,
)

@Composable
fun TarjetaDirecto(
    directo: Directo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMantenerOk: (() -> Unit)? = null,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val espectadoresTexto = formatearEspectadores(directo.espectadores)
    val iniciales = obtenerIniciales(directo.nombreVisible)
    val urlMiniatura = directo.miniaturaUrl?.takeIf { it.isNotBlank() }
    val tamanoIniciales = (dimensiones.anchoTarjeta * 0.28f).coerceIn(40.dp, 64.dp)
    val accionLarga = resolverAccionLargaDirecto(
        idCanal = directo.idCanal,
        onMantenerOk = onMantenerOk,
    )
    val etiquetaPaginaCanal = stringResource(R.string.canal_accion_ver_pagina)
    val descripcion = pluralStringResource(
        R.plurals.tarjeta_directo_descripcion,
        directo.espectadores.coerceAtLeast(0),
        directo.nombreVisible,
        espectadoresTexto,
        directo.titulo,
        directo.categoria,
    )
    val formaTarjeta = RoundedCornerShape(12.dp)

    Card(
        onClick = onClick,
        onLongClick = null,
        modifier = modifier
            .width(dimensiones.anchoTarjeta)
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
            containerColor = FondoTarjeta,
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
                    .background(SuperficieOscura),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(tamanoIniciales)
                        .background(AcentoTenue, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = iniciales,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 24.sp,
                            lineHeight = 28.sp,
                        ),
                        color = AcentoPurpuraClaro,
                    )
                }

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
                        .padding(8.dp)
                        .background(RojoEnVivo, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    color = Color.White,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = espectadoresTexto,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .background(FondoEspectadores, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    color = TextoClaro,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val densidad = LocalDensity.current
            val altoNombre = with(densidad) { EstiloNombreDirecto.lineHeight.toDp() }
            val altoTitulo = with(densidad) { EstiloTituloDirecto.lineHeight.toDp() }
            val altoCategoria = with(densidad) { EstiloCategoriaDirecto.lineHeight.toDp() }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = directo.nombreVisible,
                    color = TextoClaro,
                    style = EstiloNombreDirecto,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(altoNombre),
                )
                Text(
                    text = directo.titulo,
                    color = TextoClaro,
                    style = EstiloTituloDirecto,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(altoTitulo),
                )
                Text(
                    text = directo.categoria,
                    color = TextoSecundario,
                    style = EstiloCategoriaDirecto,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(altoCategoria),
                )
            }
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

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 960, heightDp = 540)
@Composable
fun PreviewTarjetasDirectoMultiIdioma() {
    PurpuraTvTheme {
        ProveedorDimensionesPantalla {
            val dimensiones = LocalDimensionesPantalla.current
            val muestra = listOf(
                Directo(
                    login = "configuracion_es",
                    nombreVisible = "Configuración",
                    titulo = "Jugando rápido en directo",
                    categoria = "Categoría",
                    espectadores = 12400,
                ),
                Directo(
                    login = "jp_stream",
                    nombreVisible = "布団ちゃんと申します",
                    titulo = "あにーやってるー？放送！",
                    categoria = "雑談・ゲーム",
                    espectadores = 16300,
                ),
                Directo(
                    login = "kr_stream",
                    nombreVisible = "페이커_방송국",
                    titulo = "랭크 게임 달리는 중입니다!",
                    categoria = "리그 오브 레전드",
                    espectadores = 8900,
                ),
                Directo(
                    login = "th_stream",
                    nombreVisible = "สตรีมเมอร์ไทย",
                    titulo = "เล่นเกมสนุกๆ กับเพื่อนวันนี้",
                    categoria = "เกมผจญภัย",
                    espectadores = 4200,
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
