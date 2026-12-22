package dev.purpura.tv.ui.mosaico

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.player.mosaico.CanalMosaico
import dev.purpura.tv.player.mosaico.CapacidadDispositivo
import dev.purpura.tv.player.mosaico.PreferenciasMosaico
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.formatearEspectadores
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.BordeFoco
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario
import kotlinx.coroutines.launch

private val FondoTarjetaSeleccion = Color(0xFF0A0A0D)
private val FondoTarjetaMarcada = Color(0xFF1A1229)
private val FondoContador = Color(0xFF1E1A2B)
private val FondoIniciales = Color(0xFF1F1A2E)
private val FondoEspectadores = Color(0xCC000000)
private val ColorAvisoCapacidad = Color(0xFFFFC107)

@Composable
fun PantallaSeleccionMosaico(
    viewModel: SeleccionMosaicoViewModel,
    directosEnVivo: List<Directo>,
    onConfirmarMosaico: (List<CanalMosaico>) -> Unit,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
) {
    val estado by viewModel.estado.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferencias = remember(context) { PreferenciasMosaico(context) }

    LaunchedEffect(context) {
        val recomendacion = CapacidadDispositivo.obtenerRecomendacionFinal(context, preferencias)
        viewModel.actualizarMaxRecomendado(recomendacion.maxDirectos)
    }

    DisposableEffect(context) {
        val owner = context as? LifecycleOwner
        if (owner == null) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    scope.launch {
                        val recomendacion = CapacidadDispositivo.obtenerRecomendacionFinal(
                            context = context,
                            preferencias = preferencias,
                        )
                        viewModel.actualizarMaxRecomendado(recomendacion.maxDirectos)
                    }
                }
            }
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer) }
        }
    }

    LaunchedEffect(directosEnVivo) {
        viewModel.actualizarDirectos(directosEnVivo)
    }

    LaunchedEffect(estado.directos.isNotEmpty()) {
        withFrameNanos { }
        runCatching { focoInicial.requestFocus() }
    }

    PantallaSeleccionMosaico(
        estado = estado,
        focoInicial = focoInicial,
        onAlternarSeleccion = viewModel::alternarSeleccion,
        onConfirmarMosaico = {
            val canales = estado.canalesSeleccionados()
            if (canales.size >= 2) {
                onConfirmarMosaico(canales)
            }
        },
        modifier = modifier,
    )
}

@Composable
fun PantallaSeleccionMosaico(
    estado: EstadoSeleccionMosaico,
    onAlternarSeleccion: (String) -> Unit,
    onConfirmarMosaico: () -> Unit,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
) {
    val dimensiones = LocalDimensionesPantalla.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FondoOled)
            .padding(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
        verticalArrangement = Arrangement.spacedBy(dimensiones.espaciadoSecciones),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.mosaico_seleccion_titulo),
                    style = MaterialTheme.typography.headlineMedium.escalar(dimensiones.escalaTitulos),
                    color = TextoClaro,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.mosaico_seleccion_subtitulo),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextoSecundario,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (estado.mostrarAvisoCapacidad) {
                    val textoCapacidad = if (estado.superaRecomendacion) {
                        stringResource(
                            R.string.mosaico_aviso_supera_capacidad,
                            estado.maxRecomendado,
                        )
                    } else {
                        stringResource(
                            R.string.mosaico_aviso_capacidad,
                            estado.maxRecomendado,
                        )
                    }
                    Text(
                        text = textoCapacidad,
                        style = MaterialTheme.typography.bodySmall.escalar(dimensiones.escalaTitulos),
                        color = if (estado.superaRecomendacion) ColorAvisoCapacidad else AcentoPurpuraClaro,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.mosaico_contador_seleccion,
                        estado.cantidadSeleccionados,
                        estado.maximoSeleccionable,
                    ),
                    style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                    color = TextoClaro,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(FondoContador, RoundedCornerShape(8.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )

                Button(
                    onClick = onConfirmarMosaico,
                    enabled = estado.puedeVerMosaico,
                    colors = ButtonDefaults.colors(
                        containerColor = AcentoPurpura,
                        contentColor = Color.White,
                        focusedContainerColor = AcentoPurpuraClaro,
                        focusedContentColor = Color.White,
                        disabledContainerColor = SuperficieOscura,
                        disabledContentColor = TextoSecundario,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.mosaico_ver_boton),
                        maxLines = 1,
                    )
                }
            }
        }

        if (estado.directos.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(focoInicial)
                    .focusable(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.mosaico_sin_suficientes_directos),
                    style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
                    color = TextoSecundario,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = dimensiones.anchoTarjeta),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
                verticalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
            ) {
                itemsIndexed(
                    items = estado.directos,
                    key = { _, directo -> directo.login },
                ) { indice, directo ->
                    val posicion = estado.posicionSeleccion(directo.login)
                    TarjetaSeleccionMosaico(
                        directo = directo,
                        posicionSeleccion = posicion,
                        onClick = { onAlternarSeleccion(directo.login) },
                        modifier = if (indice == 0) {
                            Modifier.focusRequester(focoInicial)
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TarjetaSeleccionMosaico(
    directo: Directo,
    posicionSeleccion: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val seleccionado = posicionSeleccion != null
    val esPrincipal = posicionSeleccion == 1
    val forma = RoundedCornerShape(12.dp)
    val espectadoresTexto = formatearEspectadores(directo.espectadores)
    val urlMiniatura = directo.miniaturaUrl?.takeIf { it.isNotBlank() }
    val tamanoIniciales = (dimensiones.anchoTarjeta * 0.26f).coerceIn(36.dp, 56.dp)
    val iniciales = remember(directo.nombreVisible) {
        val palabras = directo.nombreVisible.trim().split(Regex("[\\s_-]+")).filter { it.isNotEmpty() }
        if (palabras.size >= 2) {
            "${palabras[0].first()}${palabras[1].first()}".uppercase()
        } else {
            palabras.firstOrNull().orEmpty().take(2).uppercase()
        }
    }
    val etiquetaPosicion = when {
        esPrincipal -> stringResource(R.string.mosaico_insignia_principal)
        posicionSeleccion != null -> stringResource(R.string.mosaico_insignia_posicion, posicionSeleccion)
        else -> ""
    }
    val descripcion = if (seleccionado) {
        "${directo.nombreVisible}, $etiquetaPosicion"
    } else {
        directo.nombreVisible
    }

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = descripcion },
        shape = CardDefaults.shape(shape = forma),
        colors = CardDefaults.colors(
            containerColor = if (seleccionado) FondoTarjetaMarcada else FondoTarjetaSeleccion,
            focusedContainerColor = if (seleccionado) FondoTarjetaMarcada else SuperficieOscura,
        ),
        scale = CardDefaults.scale(focusedScale = 1.04f),
        border = CardDefaults.border(
            border = if (seleccionado) {
                Border(
                    border = BorderStroke(2.5.dp, AcentoPurpura),
                    shape = forma,
                )
            } else {
                Border.None
            },
            focusedBorder = Border(
                border = BorderStroke(3.dp, if (seleccionado) BordeFoco else AcentoPurpura),
                shape = forma,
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
                        .background(FondoIniciales, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = iniciales,
                        style = MaterialTheme.typography.titleLarge,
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

                if (seleccionado) {
                    Text(
                        text = etiquetaPosicion,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .background(
                                color = if (esPrincipal) AcentoPurpura else FondoContador,
                                shape = RoundedCornerShape(6.dp),
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        color = Color.White,
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                Text(
                    text = espectadoresTexto,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .background(FondoEspectadores, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    color = TextoClaro,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = directo.nombreVisible,
                    color = TextoClaro,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = directo.categoria,
                    color = TextoSecundario,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
