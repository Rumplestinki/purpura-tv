package dev.purpura.tv.ui.reproductor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.DenseListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.RadioButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.player.OpcionCalidad
import dev.purpura.tv.player.VelocidadVideo
import dev.purpura.tv.player.formatearTiempoReproductor
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura

private val ScrimSuperior = Brush.verticalGradient(
    colors = listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent),
)

private val ScrimInferior = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
)

private val FondoPanelCalidad = Color(0xEB121212)
private val FondoBotonInactivo = Color(0xCC1E1E1E)
private val FondoBarraProgreso = Color(0xCC16161E)
private val FondoPistaProgreso = Color(0x55FFFFFF)
internal val UMBRAL_FILA_COMPACTA_DP = 800.dp

internal fun calcularAnchoDisponibleControles(
    anchoPantalla: Dp,
    anchoReservadoFin: Dp,
    margenHorizontal: Dp,
): Dp {
    val reserva = anchoReservadoFin.coerceAtLeast(0.dp)
    val margenes = margenHorizontal.coerceAtLeast(0.dp) * 2
    return (anchoPantalla - reserva - margenes).coerceAtLeast(0.dp)
}

internal fun decidirFilaCompacta(
    anchoPantalla: Dp,
    anchoReservadoFin: Dp,
    margenHorizontal: Dp,
): Boolean = calcularAnchoDisponibleControles(
    anchoPantalla = anchoPantalla,
    anchoReservadoFin = anchoReservadoFin,
    margenHorizontal = margenHorizontal,
) < UMBRAL_FILA_COMPACTA_DP

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CapaControles(
    canal: String,
    opciones: List<OpcionCalidad>,
    calidadSeleccionada: OpcionCalidad,
    listaCalidadAbierta: Boolean,
    onAbrirListaCalidad: () -> Unit,
    onSeleccionarCalidad: (OpcionCalidad) -> Unit,
    modifier: Modifier = Modifier,
    mostrarChat: Boolean = true,
    permiteControlTiempo: Boolean = false,
    posicionMs: Long = 0L,
    duracionMs: Long = 0L,
    reproduciendo: Boolean = true,
    onAlternarPausa: () -> Unit = {},
    onAvanzar: () -> Unit = {},
    onRetroceder: () -> Unit = {},
    modoChat: ModoChat = ModoChat.LADO_A_LADO,
    onCiclarModoChat: () -> Unit = {},
    anchoChat: AnchoChat = AnchoChat.MEDIANO,
    onCiclarAnchoChat: () -> Unit = {},
    letraChat: LetraChat = LetraChat.MEDIANA,
    onCiclarLetraChat: () -> Unit = {},
    mostrarEscribir: Boolean = false,
    onEscribir: () -> Unit = {},
    velocidad: VelocidadVideo = VelocidadVideo.X1,
    onCiclarVelocidad: () -> Unit = {},
    anchoReservadoFin: Dp = 0.dp,
) {
    val focoBarraProgreso = remember { FocusRequester() }
    val focoBotonCalidad = remember { FocusRequester() }
    val focoBotonVelocidad = remember { FocusRequester() }
    val focoBotonChat = remember { FocusRequester() }
    val focoBotonEscribir = remember { FocusRequester() }
    val focoBotonAncho = remember { FocusRequester() }
    val focoBotonLetra = remember { FocusRequester() }
    val focoOpcionActual = remember { FocusRequester() }
    var listaEstabaAbierta by remember { mutableStateOf(false) }
    var focoEnTamanoChat by remember { mutableStateOf(false) }
    val mostrarTamanoChat = mostrarChat && modoChat != ModoChat.OCULTO
    val indiceSeleccionado = remember(opciones, calidadSeleccionada) {
        opciones.indexOf(calidadSeleccionada).takeIf { it >= 0 } ?: 0
    }

    LaunchedEffect(listaCalidadAbierta) {
        withFrameNanos { }
        if (listaCalidadAbierta) {
            listaEstabaAbierta = true
            focoEnTamanoChat = false
            if (opciones.isNotEmpty()) {
                runCatching { focoOpcionActual.requestFocus() }
            }
        } else {
            val destino = when {
                listaEstabaAbierta && opciones.isNotEmpty() -> focoBotonCalidad
                permiteControlTiempo -> focoBarraProgreso
                opciones.isNotEmpty() -> focoBotonCalidad
                mostrarChat -> focoBotonChat
                else -> focoBarraProgreso
            }
            listaEstabaAbierta = false
            runCatching { destino.requestFocus() }
        }
    }

    LaunchedEffect(mostrarTamanoChat) {
        if (!mostrarTamanoChat && focoEnTamanoChat && !listaCalidadAbierta) {
            focoEnTamanoChat = false
            withFrameNanos { }
            val destino = when {
                mostrarChat -> focoBotonChat
                opciones.isNotEmpty() -> focoBotonCalidad
                else -> focoBarraProgreso
            }
            runCatching { destino.requestFocus() }
        }
    }

    val dimensiones = LocalDimensionesPantalla.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(end = anchoReservadoFin.coerceAtLeast(0.dp)),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(dimensiones.altoScrimSuperior)
                .background(ScrimSuperior),
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(
                    if (permiteControlTiempo) {
                        dimensiones.altoScrimInferior + 72.dp
                    } else {
                        dimensiones.altoScrimInferior
                    },
                )
                .background(ScrimInferior),
        )

        Text(
            text = canal,
            style = MaterialTheme.typography.headlineMedium.escalar(dimensiones.escalaTitulos),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(
                    horizontal = dimensiones.margenHorizontal,
                    vertical = dimensiones.margenVertical,
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .then(if (permiteControlTiempo) Modifier.fillMaxWidth() else Modifier)
                .padding(
                    horizontal = dimensiones.margenHorizontal,
                    vertical = dimensiones.margenVertical,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (listaCalidadAbierta) {
                ListaOpcionesCalidad(
                    opciones = opciones,
                    calidadSeleccionada = calidadSeleccionada,
                    indiceSeleccionado = indiceSeleccionado,
                    focoOpcionActual = focoOpcionActual,
                    onSeleccionarCalidad = onSeleccionarCalidad,
                )
            }

            if (permiteControlTiempo) {
                BarraProgresoVod(
                    posicionMs = posicionMs,
                    duracionMs = duracionMs,
                    reproduciendo = reproduciendo,
                    habilitadoFoco = !listaCalidadAbierta,
                    focoBarra = focoBarraProgreso,
                    focoAbajo = if (opciones.isNotEmpty()) focoBotonCalidad else focoBotonVelocidad,
                    onAlternarPausa = onAlternarPausa,
                    onAvanzar = onAvanzar,
                    onRetroceder = onRetroceder,
                )
            }

            val filaCompacta = decidirFilaCompacta(
                anchoPantalla = dimensiones.anchoPantalla,
                anchoReservadoFin = anchoReservadoFin,
                margenHorizontal = dimensiones.margenHorizontal,
            )
            val espaciadoBotones = if (filaCompacta) 8.dp else 12.dp
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(espaciadoBotones),
                verticalArrangement = Arrangement.spacedBy(espaciadoBotones),
            ) {
                if (opciones.isNotEmpty()) {
                    BotonControlReproductor(
                        texto = stringResource(
                            R.string.calidad_boton,
                            etiquetaOpcion(calidadSeleccionada),
                        ),
                        compacto = filaCompacta,
                        habilitadoFoco = !listaCalidadAbierta,
                        focusRequester = focoBotonCalidad,
                        focoIzquierda = FocusRequester.Cancel,
                        focoDerecha = when {
                            permiteControlTiempo -> focoBotonVelocidad
                            mostrarChat -> focoBotonChat
                            else -> FocusRequester.Cancel
                        },
                        focoArriba = if (permiteControlTiempo) focoBarraProgreso else FocusRequester.Cancel,
                        onEnfocado = { focoEnTamanoChat = false },
                        onClick = onAbrirListaCalidad,
                    )
                }

                if (permiteControlTiempo) {
                    BotonControlReproductor(
                        texto = stringResource(
                            R.string.velocidad_boton,
                            stringResource(velocidad.etiquetaRes),
                        ),
                        compacto = filaCompacta,
                        habilitadoFoco = !listaCalidadAbierta,
                        focusRequester = focoBotonVelocidad,
                        focoIzquierda = if (opciones.isNotEmpty()) focoBotonCalidad else FocusRequester.Cancel,
                        focoDerecha = if (mostrarChat) focoBotonChat else FocusRequester.Cancel,
                        focoArriba = focoBarraProgreso,
                        onEnfocado = { focoEnTamanoChat = false },
                        onClick = onCiclarVelocidad,
                    )
                }

                if (mostrarChat) {
                    BotonControlReproductor(
                        texto = stringResource(
                            R.string.chat_boton,
                            etiquetaModoChat(modoChat, compacto = filaCompacta),
                        ),
                        compacto = filaCompacta,
                        habilitadoFoco = !listaCalidadAbierta,
                        focusRequester = focoBotonChat,
                        focoIzquierda = when {
                            permiteControlTiempo -> focoBotonVelocidad
                            opciones.isNotEmpty() -> focoBotonCalidad
                            else -> FocusRequester.Cancel
                        },
                        focoDerecha = when {
                            mostrarEscribir -> focoBotonEscribir
                            mostrarTamanoChat -> focoBotonAncho
                            else -> FocusRequester.Cancel
                        },
                        focoArriba = if (permiteControlTiempo) focoBarraProgreso else FocusRequester.Cancel,
                        onEnfocado = { focoEnTamanoChat = false },
                        onClick = onCiclarModoChat,
                    )
                }

                if (mostrarChat && mostrarEscribir) {
                    BotonControlReproductor(
                        texto = stringResource(R.string.enviar_chat_boton),
                        compacto = filaCompacta,
                        habilitadoFoco = !listaCalidadAbierta,
                        focusRequester = focoBotonEscribir,
                        focoIzquierda = focoBotonChat,
                        focoDerecha = if (mostrarTamanoChat) focoBotonAncho else FocusRequester.Cancel,
                        focoArriba = if (permiteControlTiempo) focoBarraProgreso else FocusRequester.Cancel,
                        onEnfocado = { focoEnTamanoChat = false },
                        onClick = onEscribir,
                    )
                }

                if (mostrarTamanoChat) {
                    BotonControlReproductor(
                        texto = stringResource(
                            R.string.chat_ancho_boton,
                            etiquetaAnchoChat(anchoChat, compacto = filaCompacta),
                        ),
                        compacto = filaCompacta,
                        habilitadoFoco = !listaCalidadAbierta,
                        focusRequester = focoBotonAncho,
                        focoIzquierda = if (mostrarEscribir) focoBotonEscribir else focoBotonChat,
                        focoDerecha = focoBotonLetra,
                        focoArriba = if (permiteControlTiempo) focoBarraProgreso else FocusRequester.Cancel,
                        onEnfocado = { focoEnTamanoChat = true },
                        onClick = onCiclarAnchoChat,
                    )

                    BotonControlReproductor(
                        texto = stringResource(
                            R.string.chat_letra_boton,
                            etiquetaLetraChat(letraChat, compacto = filaCompacta),
                        ),
                        compacto = filaCompacta,
                        habilitadoFoco = !listaCalidadAbierta,
                        focusRequester = focoBotonLetra,
                        focoIzquierda = focoBotonAncho,
                        focoDerecha = FocusRequester.Cancel,
                        focoArriba = if (permiteControlTiempo) focoBarraProgreso else FocusRequester.Cancel,
                        onEnfocado = { focoEnTamanoChat = true },
                        onClick = onCiclarLetraChat,
                    )
                }
            }
        }
    }
}

@Composable
private fun BarraProgresoVod(
    posicionMs: Long,
    duracionMs: Long,
    reproduciendo: Boolean,
    habilitadoFoco: Boolean,
    focoBarra: FocusRequester,
    focoAbajo: FocusRequester,
    onAlternarPausa: () -> Unit,
    onAvanzar: () -> Unit,
    onRetroceder: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val formaBarra = RoundedCornerShape(12.dp)
    val textoActual = formatearTiempoReproductor(posicionMs)
    val textoDuracion = formatearTiempoReproductor(duracionMs)
    val fraccion = if (duracionMs > 0L) {
        (posicionMs.toFloat() / duracionMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val textoEstado = if (reproduciendo) {
        "▶ ${stringResource(R.string.reproductor_estado_reproduciendo)}"
    } else {
        "⏸ ${stringResource(R.string.reproductor_estado_pausado)}"
    }
    val descripcion = stringResource(
        R.string.reproductor_barra_progreso_descripcion,
        textoActual,
        textoDuracion,
    )

    Surface(
        onClick = onAlternarPausa,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focoBarra)
            .focusProperties {
                canFocus = habilitadoFoco
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
                up = FocusRequester.Cancel
                down = focoAbajo
            }
            .onPreviewKeyEvent { evento ->
                when (evento.key) {
                    Key.DirectionLeft -> {
                        if (evento.type == KeyEventType.KeyDown) {
                            onRetroceder()
                        }
                        true
                    }

                    Key.DirectionRight -> {
                        if (evento.type == KeyEventType.KeyDown) {
                            onAvanzar()
                        }
                        true
                    }

                    else -> false
                }
            }
            .semantics(mergeDescendants = true) { contentDescription = descripcion },
        shape = ClickableSurfaceDefaults.shape(shape = formaBarra),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = FondoBarraProgreso,
            contentColor = Color.White,
            focusedContainerColor = FondoBarraProgreso,
            focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, AcentoPurpura),
                shape = formaBarra,
            ),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = textoEstado,
                    style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.reproductor_ayuda_controles_vod),
                    style = MaterialTheme.typography.bodySmall.escalar(dimensiones.escalaTitulos),
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$textoActual / $textoDuracion",
                    style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(FondoPistaProgreso),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = fraccion)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(AcentoPurpura),
                )
            }
        }
    }
}

@Composable
private fun ListaOpcionesCalidad(
    opciones: List<OpcionCalidad>,
    calidadSeleccionada: OpcionCalidad,
    indiceSeleccionado: Int,
    focoOpcionActual: FocusRequester,
    onSeleccionarCalidad: (OpcionCalidad) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    Surface(
        modifier = modifier
            .widthIn(
                min = dimensiones.anchoMinSelectorCalidad,
                max = dimensiones.anchoMaxSelectorCalidad,
            )
            .heightIn(max = dimensiones.altoMaxSelectorCalidad),
        shape = RoundedCornerShape(12.dp),
        colors = SurfaceDefaults.colors(containerColor = FondoPanelCalidad),
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = 12.dp, horizontal = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.calidad_titulo_lista),
                style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )

            opciones.forEachIndexed { indice, opcion ->
                val esActual = opcion == calidadSeleccionada
                val esObjetivoFoco = indice == indiceSeleccionado
                DenseListItem(
                    selected = esActual,
                    onClick = { onSeleccionarCalidad(opcion) },
                    modifier = Modifier
                        .then(
                            if (esObjetivoFoco) {
                                Modifier.focusRequester(focoOpcionActual)
                            } else {
                                Modifier
                            },
                        )
                        .focusProperties {
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                            if (indice == 0) up = FocusRequester.Cancel
                            if (indice == opciones.lastIndex) down = FocusRequester.Cancel
                        },
                    headlineContent = {
                        Text(
                            text = etiquetaOpcion(opcion),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        RadioButton(
                            selected = esActual,
                            onClick = null,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun etiquetaOpcion(opcion: OpcionCalidad): String = when (opcion) {
    OpcionCalidad.Auto -> stringResource(R.string.calidad_auto)
    is OpcionCalidad.Fija -> opcion.etiqueta
    is OpcionCalidad.Directa -> opcion.etiqueta
    OpcionCalidad.SoloAudio -> stringResource(R.string.calidad_solo_audio)
}

@Composable
private fun BotonControlReproductor(
    texto: String,
    compacto: Boolean,
    habilitadoFoco: Boolean,
    focusRequester: FocusRequester,
    focoIzquierda: FocusRequester,
    focoDerecha: FocusRequester,
    focoArriba: FocusRequester,
    onEnfocado: () -> Unit,
    onClick: () -> Unit,
) {
    val colorFoco = MaterialTheme.colorScheme.primary
    val colorTextoFoco = MaterialTheme.colorScheme.onPrimary
    var enfocado by remember { mutableStateOf(false) }
    val relleno = if (compacto) {
        PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    } else {
        ButtonDefaults.ContentPadding
    }
    val estiloTexto = if (compacto) {
        MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp)
    } else {
        MaterialTheme.typography.labelLarge
    }

    Button(
        onClick = onClick,
        contentPadding = relleno,
        colors = ButtonDefaults.colors(
            containerColor = if (enfocado) colorFoco else FondoBotonInactivo,
            contentColor = if (enfocado) colorTextoFoco else Color.White,
            focusedContainerColor = colorFoco,
            focusedContentColor = colorTextoFoco,
        ),
        modifier = Modifier
            .focusRequester(focusRequester)
            .focusProperties {
                canFocus = habilitadoFoco
                left = focoIzquierda
                right = focoDerecha
                up = focoArriba
                down = FocusRequester.Cancel
            }
            .onFocusChanged { estado ->
                enfocado = estado.isFocused
                if (estado.isFocused) {
                    onEnfocado()
                }
            },
    ) {
        Text(
            text = texto,
            style = estiloTexto,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun etiquetaModoChat(modo: ModoChat, compacto: Boolean): String = when (modo) {
    ModoChat.LADO_A_LADO -> stringResource(
        if (compacto) R.string.chat_modo_lado_a_lado_corto else R.string.chat_modo_lado_a_lado,
    )
    ModoChat.SUPERPUESTO -> stringResource(
        if (compacto) R.string.chat_modo_superpuesto_corto else R.string.chat_modo_superpuesto,
    )
    ModoChat.OCULTO -> stringResource(R.string.chat_modo_oculto)
}

@Composable
private fun etiquetaAnchoChat(ancho: AnchoChat, compacto: Boolean): String = when (ancho) {
    AnchoChat.CHICO -> stringResource(R.string.chat_ancho_chico)
    AnchoChat.MEDIANO -> stringResource(
        if (compacto) R.string.chat_ancho_mediano_corto else R.string.chat_ancho_mediano,
    )
    AnchoChat.GRANDE -> stringResource(R.string.chat_ancho_grande)
}

@Composable
private fun etiquetaLetraChat(letra: LetraChat, compacto: Boolean): String = when (letra) {
    LetraChat.CHICA -> stringResource(R.string.chat_letra_chica)
    LetraChat.MEDIANA -> stringResource(
        if (compacto) R.string.chat_letra_mediana_corto else R.string.chat_letra_mediana,
    )
    LetraChat.GRANDE -> stringResource(R.string.chat_letra_grande)
}
