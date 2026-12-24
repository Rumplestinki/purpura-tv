package dev.purpura.tv.ui.inicio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.purpura.tv.R
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.comun.AvatarCanal
import dev.purpura.tv.ui.comun.FilaEtiquetas
import dev.purpura.tv.ui.comun.FormaTarjeta
import dev.purpura.tv.ui.comun.GrisCategoria
import dev.purpura.tv.ui.comun.GrosorFocoTarjeta
import dev.purpura.tv.ui.comun.LineaTarjeta
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.NombreCanal
import dev.purpura.tv.ui.comun.RotuloMiniatura
import dev.purpura.tv.ui.comun.SeparacionLineasTarjeta
import dev.purpura.tv.ui.comun.avatarTarjeta
import dev.purpura.tv.ui.comun.formatearEspectadores
import dev.purpura.tv.ui.comun.formatearEspectadoresCompleto
import dev.purpura.tv.ui.comun.obtenerIniciales
import dev.purpura.tv.ui.comun.pulsacionOk
import dev.purpura.tv.ui.comun.rememberEstilosTarjeta
import dev.purpura.tv.ui.comun.resolverAccionLargaDirecto
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val RojoEnVivo = Color(0xFFE91916)
private val SombraVecina = Color(0xA6000000)
private val PuntoApagado = Color(0xFF55555F)
private const val ANCHO_MAXIMO_MINIATURA_PX = 1280

@Composable
private fun rememberMedidasCarrusel(): MedidasCarrusel {
    val dimensiones = LocalDimensionesPantalla.current
    return remember(dimensiones) { calcularMedidasCarrusel(dimensiones) }
}

/**
 * Los destacados, de uno en uno. Es un solo elemento enfocable: izquierda y derecha cambian el del
 * centro. No avanza solo, porque cambiaría lo que abre OK justo al pulsarlo.
 */
@Composable
internal fun CarruselDestacados(
    destacados: List<Directo>,
    estado: EstadoCarrusel,
    onAbrirDirecto: (Directo) -> Unit,
    onAbrirCanal: (Directo) -> Unit,
    modificadorFoco: Modifier = Modifier,
) {
    if (destacados.isEmpty()) return
    val medidas = rememberMedidasCarrusel()
    val logins = remember(destacados) { destacados.map { it.login } }
    val indice = estado.indiceEn(logins)
    SideEffect { estado.fijar(logins) }
    val directo = destacados[indice]

    Column(
        modifier = Modifier.fillMaxWidth().height(medidas.altoTotal),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.width(medidas.ancho).height(medidas.altoTarjeta)) {
            destacados.getOrNull(indice - 1)?.let {
                VecinaCarrusel(it, medidas, Modifier.align(Alignment.CenterStart))
            }
            destacados.getOrNull(indice + 1)?.let {
                VecinaCarrusel(it, medidas, Modifier.align(Alignment.CenterEnd))
            }
            TarjetaDestacado(
                directo = directo,
                medidas = medidas,
                posicion = stringResource(R.string.inicio_destacado_posicion, indice + 1, destacados.size),
                onClick = { onAbrirDirecto(directo) },
                onMantenerOk = { onAbrirCanal(directo) },
                modifier = Modifier
                    .align(Alignment.Center)
                    .onPreviewKeyEvent { evento ->
                        val tecla = when (evento.key) {
                            Key.DirectionLeft -> TeclaCarrusel.IZQUIERDA
                            Key.DirectionRight -> TeclaCarrusel.DERECHA
                            else -> return@onPreviewKeyEvent false
                        }
                        if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (val accion = decidirTeclaCarrusel(tecla, estado.indiceEn(logins), logins.size)) {
                            is AccionCarrusel.IrA -> {
                                estado.elegir(logins[accion.indice])
                                true
                            }
                            AccionCarrusel.Ignorar -> true
                            AccionCarrusel.Salir -> false
                        }
                    }
                    .then(modificadorFoco),
            )
        }
        PuntosCarrusel(total = destacados.size, actual = indice)
    }
}

@Composable
private fun TarjetaDestacado(
    directo: Directo,
    medidas: MedidasCarrusel,
    posicion: String,
    onClick: () -> Unit,
    onMantenerOk: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val descripcion = pluralStringResource(
        R.plurals.tarjeta_directo_descripcion,
        directo.espectadores.coerceAtLeast(0),
        directo.nombreVisible,
        formatearEspectadores(directo.espectadores),
        directo.titulo,
        directo.categoria,
    )
    Card(
        onClick = onClick,
        modifier = modifier
            .width(medidas.anchoCentro)
            .height(medidas.altoTarjeta)
            .pulsacionOk(
                onCorta = onClick,
                onLarga = resolverAccionLargaDirecto(directo.idCanal, onMantenerOk),
                etiquetaLarga = stringResource(R.string.canal_accion_ver_pagina),
            )
            .semantics(mergeDescendants = true) {
                contentDescription = descripcion
                stateDescription = posicion
            },
        shape = CardDefaults.shape(shape = FormaTarjeta),
        colors = CardDefaults.colors(
            containerColor = SuperficieOscura,
            focusedContainerColor = SuperficieOscura,
        ),
        // Aumentar algo tan ancho taparía las vecinas: basta con el borde.
        scale = CardDefaults.scale(focusedScale = 1f),
        border = CardDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(GrosorFocoTarjeta, AcentoPurpura),
                shape = FormaTarjeta,
            ),
        ),
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.width(medidas.anchoMiniatura).fillMaxHeight()) {
                MiniaturaDestacado(directo, medidas, Modifier.fillMaxSize())
                RotuloMiniatura(
                    texto = stringResource(R.string.insignia_en_vivo),
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                    fondo = RojoEnVivo,
                    colorTexto = Color.White,
                    peso = FontWeight.Bold,
                )
            }
            PanelDestacado(directo, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun PanelDestacado(directo: Directo, modifier: Modifier = Modifier) {
    val dimensiones = LocalDimensionesPantalla.current
    val estilos = rememberEstilosTarjeta()
    val etiquetas = remember(directo.etiquetas) { directo.etiquetas.filter { it.isNotBlank() } }
    Column(
        modifier = modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AvatarCanal(
                avatarUrl = directo.avatarUrl,
                iniciales = remember(directo.nombreVisible) { obtenerIniciales(directo.nombreVisible) },
                tamano = avatarTarjeta(dimensiones.anchoTarjeta),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SeparacionLineasTarjeta),
            ) {
                NombreCanal(nombre = directo.nombreVisible, esPartner = directo.esPartner, estilos = estilos)
                LineaTarjeta(directo.categoria, GrisCategoria, estilos.categoria, estilos.altoCategoria)
                LineaTarjeta(
                    texto = pluralStringResource(
                        R.plurals.canal_espectadores,
                        directo.espectadores.coerceAtLeast(0),
                        formatearEspectadoresCompleto(directo.espectadores),
                    ),
                    color = TextoSecundario,
                    estilo = estilos.categoria,
                    alto = estilos.altoCategoria,
                )
            }
        }
        Text(
            text = directo.titulo,
            color = TextoClaro,
            style = estilos.titulo,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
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

/** Asoma por detrás de la del centro, más pequeña y oscurecida. */
@Composable
private fun VecinaCarrusel(directo: Directo, medidas: MedidasCarrusel, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(medidas.anchoVecina)
            .height(medidas.altoVecina)
            .clip(FormaTarjeta),
    ) {
        MiniaturaDestacado(directo, medidas, Modifier.fillMaxSize())
        Box(modifier = Modifier.fillMaxSize().background(SombraVecina))
    }
}

/** La vecina pide la misma imagen que la del centro: al cambiar ya está en memoria. */
@Composable
private fun MiniaturaDestacado(directo: Directo, medidas: MedidasCarrusel, modifier: Modifier = Modifier) {
    val contexto = LocalContext.current
    val anchoPx = with(LocalDensity.current) { medidas.anchoMiniatura.roundToPx() }
        .coerceIn(1, ANCHO_MAXIMO_MINIATURA_PX)
    val url = directo.miniaturaUrl?.takeIf { it.isNotBlank() }
    val solicitud = remember(contexto, url, anchoPx) {
        val altoPx = (anchoPx * 9 / 16).coerceAtLeast(1)
        url?.let {
            ImageRequest.Builder(contexto)
                .data(miniaturaDeTamano(it, anchoPx, altoPx))
                .size(anchoPx, altoPx)
                .build()
        }
    }
    Box(modifier = modifier.background(SuperficieOscura)) {
        // Con clave, nunca se ve la imagen de un canal con los datos de otro.
        key(directo.login) {
            if (solicitud != null) {
                AsyncImage(
                    model = solicitud,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun PuntosCarrusel(total: Int, actual: Int) {
    val encendido = AcentoPurpura
    Row(
        modifier = Modifier.height(AltoPuntosCarrusel),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (total > 1) {
            repeat(total) { i ->
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(if (i == actual) encendido else PuntoApagado, CircleShape),
                )
            }
        }
    }
}

/** Mide lo mismo que el carrusel: al llegar los destacados, nada se mueve. */
@Composable
internal fun EsqueletoCarrusel() {
    val medidas = rememberMedidasCarrusel()
    val descripcion = stringResource(R.string.inicio_cargando_directos)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(medidas.altoTotal)
            .semantics { contentDescription = descripcion },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .width(medidas.anchoCentro)
                .height(medidas.altoTarjeta)
                .background(SuperficieOscura, FormaTarjeta),
        )
    }
}
