package dev.purpura.tv.ui.mosaico

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.DenseListItem
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.formatearEspectadores
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

@Composable
internal fun ContenidoListaAgregarMosaico(
    estado: EstadoAgregarMosaico,
    estadoLista: LazyListState,
    focoCampo: FocusRequester,
    focoReintentar: FocusRequester,
    focosPorLogin: MutableMap<String, FocusRequester>,
    onFilaEnfocada: (claveLogin: String, indice: Int) -> Unit,
    onSeleccionarCanal: (CanalCandidatoMosaico) -> Unit,
    onReintentar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Box(modifier = modifier) {
        when (estado) {
            EstadoAgregarMosaico.Cargando -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IndicadorCargaPanel(
                        descripcion = stringResource(R.string.mosaico_agregar_cargando),
                    )
                    Text(
                        text = stringResource(R.string.mosaico_agregar_cargando),
                        style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                        color = TextoSecundario,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            is EstadoAgregarMosaico.Lista -> ListaCanalesAgregar(
                canales = estado.canales,
                estadoLista = estadoLista,
                focoCampo = focoCampo,
                focosPorLogin = focosPorLogin,
                onFilaEnfocada = onFilaEnfocada,
                onSeleccionarCanal = onSeleccionarCanal,
            )

            EstadoAgregarMosaico.NadieEnVivo -> EstadoMensajePanel(
                mensaje = stringResource(R.string.mosaico_agregar_nadie_en_vivo),
            )

            EstadoAgregarMosaico.SinResultados -> EstadoMensajePanel(
                mensaje = stringResource(R.string.mosaico_agregar_sin_resultados),
            )

            EstadoAgregarMosaico.YaEnMosaico -> EstadoMensajePanel(
                mensaje = stringResource(R.string.mosaico_agregar_ya_en_mosaico),
            )

            EstadoAgregarMosaico.SinSesion -> EstadoMensajePanel(
                mensaje = stringResource(R.string.mosaico_agregar_sin_sesion),
            )

            EstadoAgregarMosaico.SesionCaducada -> EstadoMensajePanel(
                mensaje = stringResource(R.string.mosaico_agregar_sesion_caducada),
            )

            is EstadoAgregarMosaico.Error -> EstadoErrorPanel(
                mensaje = estado.mensaje,
                focoReintentar = focoReintentar,
                focoCampo = focoCampo,
                onReintentar = onReintentar,
            )
        }
    }
}

@Composable
private fun ListaCanalesAgregar(
    canales: List<CanalCandidatoMosaico>,
    estadoLista: LazyListState,
    focoCampo: FocusRequester,
    focosPorLogin: MutableMap<String, FocusRequester>,
    onFilaEnfocada: (claveLogin: String, indice: Int) -> Unit,
    onSeleccionarCanal: (CanalCandidatoMosaico) -> Unit,
) {
    LazyColumn(
        state = estadoLista,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(
            items = canales,
            key = { _, canal -> canal.login.trim().lowercase() },
        ) { indice, canal ->
            val claveLogin = canal.login.trim().lowercase()
            val focoFila = remember(claveLogin) { FocusRequester() }

            DisposableEffect(claveLogin, focoFila) {
                focosPorLogin[claveLogin] = focoFila
                onDispose {
                    if (focosPorLogin[claveLogin] === focoFila) {
                        focosPorLogin.remove(claveLogin)
                    }
                }
            }

            Box(
                modifier = Modifier.onFocusChanged { estadoFoco ->
                    if (estadoFoco.hasFocus) {
                        onFilaEnfocada(claveLogin, indice)
                    }
                },
            ) {
                FilaCanalAgregar(
                    canal = canal,
                    esPrimera = indice == 0,
                    esUltima = indice == canales.lastIndex,
                    focoCampo = focoCampo,
                    onClick = { onSeleccionarCanal(canal) },
                    modifier = Modifier.focusRequester(focoFila),
                )
            }
        }
    }
}

@Composable
private fun FilaCanalAgregar(
    canal: CanalCandidatoMosaico,
    esPrimera: Boolean,
    esUltima: Boolean,
    focoCampo: FocusRequester,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subtitulo = construirSubtituloCanal(
        categoria = canal.categoria,
        espectadores = canal.espectadores,
        formatoEspectadores = { cantidad ->
            stringResource(R.string.mosaico_agregar_espectadores, cantidad)
        },
    )

    DenseListItem(
        selected = false,
        onClick = onClick,
        modifier = modifier.focusProperties {
            left = FocusRequester.Cancel
            right = FocusRequester.Cancel
            if (esPrimera) up = focoCampo
            if (esUltima) down = FocusRequester.Cancel
        },
        leadingContent = {
            ImagenCanalAgregar(
                imagenUrl = canal.imagenUrl,
                esAvatar = canal.esAvatar,
            )
        },
        headlineContent = {
            Text(
                text = canal.nombreVisible,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = subtitulo?.let { texto ->
            {
                Text(
                    text = texto,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    )
}

@Composable
private fun ImagenCanalAgregar(
    imagenUrl: String?,
    esAvatar: Boolean,
) {
    Box(
        modifier = Modifier.size(width = 52.dp, height = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (esAvatar) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(SuperficieOscura),
            ) {
                if (!imagenUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = imagenUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(4.dp))
                    .background(SuperficieOscura),
            ) {
                if (!imagenUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = imagenUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun construirSubtituloCanal(
    categoria: String,
    espectadores: Int?,
    formatoEspectadores: @Composable (String) -> String,
): String? {
    val categoriaLimpia = categoria.trim()
    val espectadoresTexto = espectadores?.let { formatearEspectadores(it) }
    return when {
        categoriaLimpia.isNotEmpty() && espectadoresTexto != null ->
            "$categoriaLimpia · $espectadoresTexto"
        categoriaLimpia.isNotEmpty() -> categoriaLimpia
        espectadoresTexto != null -> formatoEspectadores(espectadoresTexto)
        else -> null
    }
}

@Composable
private fun EstadoMensajePanel(
    mensaje: String,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = mensaje,
            style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
            color = TextoSecundario,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EstadoErrorPanel(
    mensaje: String,
    focoReintentar: FocusRequester,
    focoCampo: FocusRequester,
    onReintentar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_estado_aviso),
            contentDescription = null,
            tint = TextoSecundario,
            modifier = Modifier.size(28.dp),
        )
        Text(
            text = mensaje,
            style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
            color = TextoSecundario,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onReintentar,
            modifier = Modifier
                .focusRequester(focoReintentar)
                .focusProperties {
                    up = focoCampo
                    down = FocusRequester.Cancel
                    left = FocusRequester.Cancel
                    right = FocusRequester.Cancel
                },
            colors = ButtonDefaults.colors(
                containerColor = SuperficieOscura,
                contentColor = TextoClaro,
                focusedContainerColor = AcentoPurpura,
                focusedContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text(text = stringResource(R.string.mosaico_agregar_reintentar))
        }
    }
}

@Composable
private fun IndicadorCargaPanel(
    descripcion: String,
    modifier: Modifier = Modifier,
    tamano: Dp = 36.dp,
) {
    val transicion = rememberInfiniteTransition(label = "carga_agregar_mosaico")
    val angulo by transicion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_000, easing = LinearEasing),
        ),
        label = "angulo_carga_agregar_mosaico",
    )
    val colorPista = SuperficieOscura
    val colorAcento = AcentoPurpura
    Canvas(
        modifier = modifier
            .size(tamano)
            .semantics { contentDescription = descripcion },
    ) {
        val grosor = 3.5.dp.toPx()
        drawArc(
            color = colorPista,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
        drawArc(
            color = colorAcento,
            startAngle = angulo,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
    }
}
