package dev.purpura.tv.ui.reproductor

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.painterResource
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
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.chat.EsquinaChat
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

private val ScrimInferiorConInfo = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.42f to Color.Black.copy(alpha = 0.62f),
    1.0f to Color.Black.copy(alpha = 0.90f),
)

private val FondoBotonInactivo = Color(0xCC1E1E1E)
private val FondoBarraProgreso = Color(0xCC16161E)
private val FondoPistaProgreso = Color(0x55FFFFFF)
internal val UMBRAL_FILA_COMPACTA_DP = 800.dp

internal enum class BotonControlId {
    PAUSA,
    SILENCIAR,
    CALIDAD,
    VELOCIDAD,
    CHAT,
    ESCRIBIR,
}

internal enum class ListaControlesAbierta {
    NINGUNA,
    CALIDAD,
    CHAT,
}

internal enum class DestinoFocoControles {
    BARRA_PROGRESO,
    BOTON_PAUSA,
    BOTON_CALIDAD,
    BOTON_CHAT,
    LISTA_CALIDAD,
    LISTA_CHAT,
}

internal fun calcularAnchoDisponibleControles(
    anchoPantalla: Dp,
    anchoReservadoFin: Dp,
    margenHorizontal: Dp,
    anchoReservadoInicio: Dp = 0.dp,
): Dp {
    val reserva = anchoReservadoFin.coerceAtLeast(0.dp) + anchoReservadoInicio.coerceAtLeast(0.dp)
    val margenes = margenHorizontal.coerceAtLeast(0.dp) * 2
    return (anchoPantalla - reserva - margenes).coerceAtLeast(0.dp)
}

/**
 * Ancho de los degradados: con el chat superpuesto cubren toda la pantalla (quedan bajo las letras
 * del chat); en lado a lado terminan donde empieza el panel.
 */
internal fun calcularAnchoScrimControles(
    anchoPantalla: Dp,
    anchoReservadoFin: Dp,
    scrimAnchoCompleto: Boolean,
): Dp = if (scrimAnchoCompleto) {
    anchoPantalla.coerceAtLeast(0.dp)
} else {
    (anchoPantalla - anchoReservadoFin.coerceAtLeast(0.dp)).coerceAtLeast(0.dp)
}

internal fun decidirFilaCompacta(
    anchoPantalla: Dp,
    anchoReservadoFin: Dp,
    margenHorizontal: Dp,
    anchoReservadoInicio: Dp = 0.dp,
): Boolean = calcularAnchoDisponibleControles(
    anchoPantalla = anchoPantalla,
    anchoReservadoFin = anchoReservadoFin,
    margenHorizontal = margenHorizontal,
    anchoReservadoInicio = anchoReservadoInicio,
) < UMBRAL_FILA_COMPACTA_DP

internal fun construirBotonesControl(
    tieneOpcionesCalidad: Boolean,
    permiteControlTiempo: Boolean,
    mostrarChat: Boolean,
    mostrarEscribir: Boolean,
): List<BotonControlId> = buildList {
    add(BotonControlId.PAUSA)
    add(BotonControlId.SILENCIAR)
    if (tieneOpcionesCalidad) add(BotonControlId.CALIDAD)
    if (permiteControlTiempo) add(BotonControlId.VELOCIDAD)
    if (mostrarChat) {
        add(BotonControlId.CHAT)
        if (mostrarEscribir) add(BotonControlId.ESCRIBIR)
    }
}

internal fun mostrarSoloIcono(id: BotonControlId, filaCompacta: Boolean): Boolean =
    filaCompacta && (id == BotonControlId.PAUSA || id == BotonControlId.SILENCIAR)

internal fun debeMostrarBloqueInfoDirecto(
    tieneInfoDirecto: Boolean,
    listaAbierta: ListaControlesAbierta,
): Boolean = tieneInfoDirecto && listaAbierta == ListaControlesAbierta.NINGUNA

internal fun debeMostrarNombreSuperior(
    tieneInfoDirecto: Boolean,
): Boolean = !tieneInfoDirecto

internal fun calcularAltoScrimInferiorControles(
    altoScrimBase: Dp,
    altoPantalla: Dp,
    permiteControlTiempo: Boolean,
    mostrarBloqueInfoDirecto: Boolean,
): Dp = when {
    permiteControlTiempo -> altoScrimBase + 72.dp
    mostrarBloqueInfoDirecto -> (altoScrimBase + 80.dp).coerceAtMost(altoPantalla * 0.56f)
    else -> altoScrimBase
}

internal fun decidirDestinoFocoControles(
    listaAbierta: ListaControlesAbierta,
    listaAnterior: ListaControlesAbierta,
    permiteControlTiempo: Boolean,
    tieneOpcionesCalidad: Boolean,
    mostrarChat: Boolean,
): DestinoFocoControles = when (listaAbierta) {
    ListaControlesAbierta.CALIDAD -> if (tieneOpcionesCalidad) {
        DestinoFocoControles.LISTA_CALIDAD
    } else {
        DestinoFocoControles.BOTON_PAUSA
    }

    ListaControlesAbierta.CHAT -> if (mostrarChat) {
        DestinoFocoControles.LISTA_CHAT
    } else {
        DestinoFocoControles.BOTON_PAUSA
    }

    ListaControlesAbierta.NINGUNA -> when {
        listaAnterior == ListaControlesAbierta.CALIDAD && tieneOpcionesCalidad ->
            DestinoFocoControles.BOTON_CALIDAD

        listaAnterior == ListaControlesAbierta.CHAT && mostrarChat ->
            DestinoFocoControles.BOTON_CHAT

        permiteControlTiempo -> DestinoFocoControles.BARRA_PROGRESO
        else -> DestinoFocoControles.BOTON_PAUSA
    }
}

@StringRes
internal fun etiquetaResBotonPausa(reproduciendo: Boolean): Int =
    if (reproduciendo) R.string.reproductor_boton_pausa else R.string.reproductor_boton_reanudar

@DrawableRes
internal fun iconoResBotonPausa(reproduciendo: Boolean): Int =
    if (reproduciendo) R.drawable.ic_control_pausa else R.drawable.ic_control_reanudar

@StringRes
internal fun etiquetaResBotonSilenciar(silenciado: Boolean): Int =
    if (silenciado) {
        R.string.reproductor_boton_activar_sonido
    } else {
        R.string.reproductor_boton_silenciar
    }

@DrawableRes
internal fun iconoResBotonSilenciar(silenciado: Boolean): Int =
    if (silenciado) R.drawable.ic_control_silenciado else R.drawable.ic_control_volumen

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
    silenciado: Boolean = false,
    onAlternarSilencio: () -> Unit = {},
    listaChatAbierta: Boolean = false,
    onAbrirListaChat: () -> Unit = {},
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
    esquinaChat: EsquinaChat = EsquinaChat.PREDETERMINADA,
    onCiclarEsquinaChat: () -> Unit = {},
    anchoReservadoInicio: Dp = 0.dp,
    anchoReservadoFin: Dp = 0.dp,
    scrimAnchoCompleto: Boolean = false,
    infoDirecto: EstadoInfoDirecto? = null,
) {
    val focoBarraProgreso = remember { FocusRequester() }
    val focoBotonPausa = remember { FocusRequester() }
    val focoBotonSilenciar = remember { FocusRequester() }
    val focoBotonCalidad = remember { FocusRequester() }
    val focoBotonVelocidad = remember { FocusRequester() }
    val focoBotonChat = remember { FocusRequester() }
    val focoBotonEscribir = remember { FocusRequester() }
    val focoOpcionCalidadActual = remember { FocusRequester() }
    val focoAjusteChatModo = remember { FocusRequester() }

    val listaAbierta = when {
        listaCalidadAbierta && opciones.isNotEmpty() -> ListaControlesAbierta.CALIDAD
        listaChatAbierta && mostrarChat -> ListaControlesAbierta.CHAT
        else -> ListaControlesAbierta.NINGUNA
    }
    val hayListaAbierta = listaAbierta != ListaControlesAbierta.NINGUNA
    var listaAnterior by remember { mutableStateOf(ListaControlesAbierta.NINGUNA) }
    var focoEnEscribir by remember { mutableStateOf(false) }

    val indiceSeleccionado = remember(opciones, calidadSeleccionada) {
        opciones.indexOf(calidadSeleccionada).takeIf { it >= 0 } ?: 0
    }

    LaunchedEffect(listaAbierta) {
        withFrameNanos { }
        val destino = decidirDestinoFocoControles(
            listaAbierta = listaAbierta,
            listaAnterior = listaAnterior,
            permiteControlTiempo = permiteControlTiempo,
            tieneOpcionesCalidad = opciones.isNotEmpty(),
            mostrarChat = mostrarChat,
        )
        listaAnterior = listaAbierta
        if (hayListaAbierta) {
            focoEnEscribir = false
        }
        val requester = when (destino) {
            DestinoFocoControles.BARRA_PROGRESO -> focoBarraProgreso
            DestinoFocoControles.BOTON_PAUSA -> focoBotonPausa
            DestinoFocoControles.BOTON_CALIDAD -> focoBotonCalidad
            DestinoFocoControles.BOTON_CHAT -> focoBotonChat
            DestinoFocoControles.LISTA_CALIDAD -> focoOpcionCalidadActual
            DestinoFocoControles.LISTA_CHAT -> focoAjusteChatModo
        }
        runCatching { requester.requestFocus() }
    }

    LaunchedEffect(listaAbierta, modoChat) {
        if (listaAbierta == ListaControlesAbierta.CHAT && modoChat == ModoChat.OCULTO) {
            withFrameNanos { }
            runCatching { focoAjusteChatModo.requestFocus() }
        }
    }

    LaunchedEffect(mostrarEscribir) {
        if (!mostrarEscribir && focoEnEscribir && !hayListaAbierta) {
            focoEnEscribir = false
            withFrameNanos { }
            val destino = if (mostrarChat) focoBotonChat else focoBotonPausa
            runCatching { destino.requestFocus() }
        }
    }

    val dimensiones = LocalDimensionesPantalla.current

    val reservaFin = anchoReservadoFin.coerceAtLeast(0.dp)
    val reservaInicio = anchoReservadoInicio.coerceAtLeast(0.dp)
    val anchoScrim = calcularAnchoScrimControles(
        anchoPantalla = dimensiones.anchoPantalla,
        anchoReservadoFin = anchoReservadoFin,
        scrimAnchoCompleto = scrimAnchoCompleto,
    )
    val mostrarNombreSuperior = debeMostrarNombreSuperior(tieneInfoDirecto = infoDirecto != null)
    val mostrarBloqueInfoDirecto = debeMostrarBloqueInfoDirecto(
        tieneInfoDirecto = infoDirecto != null,
        listaAbierta = listaAbierta,
    )
    val altoScrimInferior = calcularAltoScrimInferiorControles(
        altoScrimBase = dimensiones.altoScrimInferior,
        altoPantalla = dimensiones.altoPantalla,
        permiteControlTiempo = permiteControlTiempo,
        mostrarBloqueInfoDirecto = mostrarBloqueInfoDirecto,
    )

    Box(modifier = modifier.fillMaxSize()) {
        if (mostrarNombreSuperior) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .width(anchoScrim)
                    .height(dimensiones.altoScrimSuperior)
                    .background(ScrimSuperior),
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .width(anchoScrim)
                .height(altoScrimInferior)
                .background(if (mostrarBloqueInfoDirecto) ScrimInferiorConInfo else ScrimInferior),
        )

        if (mostrarNombreSuperior) {
            Text(
                text = canal,
                style = MaterialTheme.typography.headlineMedium.escalar(dimensiones.escalaTitulos),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = reservaInicio, end = reservaFin)
                    .padding(
                        horizontal = dimensiones.margenHorizontal,
                        vertical = dimensiones.margenVertical,
                    ),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = reservaInicio, end = reservaFin)
                .then(
                    if (permiteControlTiempo || mostrarBloqueInfoDirecto) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier
                    },
                )
                .padding(
                    horizontal = dimensiones.margenHorizontal,
                    vertical = dimensiones.margenVertical,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (listaAbierta) {
                ListaControlesAbierta.CALIDAD -> ListaOpcionesCalidad(
                    opciones = opciones,
                    calidadSeleccionada = calidadSeleccionada,
                    indiceSeleccionado = indiceSeleccionado,
                    focoOpcionActual = focoOpcionCalidadActual,
                    onSeleccionarCalidad = onSeleccionarCalidad,
                )

                ListaControlesAbierta.CHAT -> ListaAjustesChat(
                    modoChat = modoChat,
                    esquinaChat = esquinaChat,
                    anchoChat = anchoChat,
                    letraChat = letraChat,
                    focoAjusteModo = focoAjusteChatModo,
                    onCiclarModoChat = onCiclarModoChat,
                    onCiclarEsquinaChat = onCiclarEsquinaChat,
                    onCiclarAnchoChat = onCiclarAnchoChat,
                    onCiclarLetraChat = onCiclarLetraChat,
                )

                ListaControlesAbierta.NINGUNA -> Unit
            }

            if (mostrarBloqueInfoDirecto && infoDirecto != null) {
                BloqueInfoDirecto(
                    info = infoDirecto,
                    nombreFallback = canal,
                )
            }

            if (permiteControlTiempo) {
                BarraProgresoVod(
                    posicionMs = posicionMs,
                    duracionMs = duracionMs,
                    reproduciendo = reproduciendo,
                    habilitadoFoco = !hayListaAbierta,
                    focoBarra = focoBarraProgreso,
                    focoAbajo = focoBotonPausa,
                    onAlternarPausa = onAlternarPausa,
                    onAvanzar = onAvanzar,
                    onRetroceder = onRetroceder,
                )
            }

            val filaCompacta = decidirFilaCompacta(
                anchoPantalla = dimensiones.anchoPantalla,
                anchoReservadoFin = anchoReservadoFin,
                margenHorizontal = dimensiones.margenHorizontal,
                anchoReservadoInicio = anchoReservadoInicio,
            )
            val espaciadoBotones = if (filaCompacta) 8.dp else 12.dp
            val botonesVisibles = construirBotonesControl(
                tieneOpcionesCalidad = opciones.isNotEmpty(),
                permiteControlTiempo = permiteControlTiempo,
                mostrarChat = mostrarChat,
                mostrarEscribir = mostrarEscribir,
            )

            fun requesterDe(id: BotonControlId): FocusRequester = when (id) {
                BotonControlId.PAUSA -> focoBotonPausa
                BotonControlId.SILENCIAR -> focoBotonSilenciar
                BotonControlId.CALIDAD -> focoBotonCalidad
                BotonControlId.VELOCIDAD -> focoBotonVelocidad
                BotonControlId.CHAT -> focoBotonChat
                BotonControlId.ESCRIBIR -> focoBotonEscribir
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(espaciadoBotones),
                verticalArrangement = Arrangement.spacedBy(espaciadoBotones),
            ) {
                botonesVisibles.forEachIndexed { indice, id ->
                    val focoIzquierda = if (indice > 0) {
                        requesterDe(botonesVisibles[indice - 1])
                    } else {
                        FocusRequester.Cancel
                    }
                    val focoDerecha = if (indice < botonesVisibles.lastIndex) {
                        requesterDe(botonesVisibles[indice + 1])
                    } else {
                        FocusRequester.Cancel
                    }
                    val focoArriba = if (permiteControlTiempo) {
                        focoBarraProgreso
                    } else {
                        FocusRequester.Cancel
                    }
                    val soloIcono = mostrarSoloIcono(id, filaCompacta)

                    when (id) {
                        BotonControlId.PAUSA -> BotonControlReproductor(
                            texto = stringResource(etiquetaResBotonPausa(reproduciendo)),
                            iconoRes = iconoResBotonPausa(reproduciendo),
                            soloIcono = soloIcono,
                            compacto = filaCompacta,
                            habilitadoFoco = !hayListaAbierta,
                            focusRequester = focoBotonPausa,
                            focoIzquierda = focoIzquierda,
                            focoDerecha = focoDerecha,
                            focoArriba = focoArriba,
                            onEnfocado = { focoEnEscribir = false },
                            onClick = onAlternarPausa,
                        )

                        BotonControlId.SILENCIAR -> BotonControlReproductor(
                            texto = stringResource(etiquetaResBotonSilenciar(silenciado)),
                            iconoRes = iconoResBotonSilenciar(silenciado),
                            soloIcono = soloIcono,
                            compacto = filaCompacta,
                            habilitadoFoco = !hayListaAbierta,
                            focusRequester = focoBotonSilenciar,
                            focoIzquierda = focoIzquierda,
                            focoDerecha = focoDerecha,
                            focoArriba = focoArriba,
                            onEnfocado = { focoEnEscribir = false },
                            onClick = onAlternarSilencio,
                        )

                        BotonControlId.CALIDAD -> BotonControlReproductor(
                            texto = stringResource(
                                R.string.calidad_boton,
                                etiquetaOpcionCalidad(calidadSeleccionada),
                            ),
                            iconoRes = R.drawable.ic_control_calidad,
                            soloIcono = soloIcono,
                            compacto = filaCompacta,
                            habilitadoFoco = !hayListaAbierta,
                            focusRequester = focoBotonCalidad,
                            focoIzquierda = focoIzquierda,
                            focoDerecha = focoDerecha,
                            focoArriba = focoArriba,
                            onEnfocado = { focoEnEscribir = false },
                            onClick = onAbrirListaCalidad,
                        )

                        BotonControlId.VELOCIDAD -> BotonControlReproductor(
                            texto = stringResource(
                                R.string.velocidad_boton,
                                stringResource(velocidad.etiquetaRes),
                            ),
                            iconoRes = R.drawable.ic_control_velocidad,
                            soloIcono = soloIcono,
                            compacto = filaCompacta,
                            habilitadoFoco = !hayListaAbierta,
                            focusRequester = focoBotonVelocidad,
                            focoIzquierda = focoIzquierda,
                            focoDerecha = focoDerecha,
                            focoArriba = focoArriba,
                            onEnfocado = { focoEnEscribir = false },
                            onClick = onCiclarVelocidad,
                        )

                        BotonControlId.CHAT -> BotonControlReproductor(
                            texto = stringResource(R.string.chat_titulo),
                            iconoRes = R.drawable.ic_control_chat,
                            soloIcono = soloIcono,
                            compacto = filaCompacta,
                            habilitadoFoco = !hayListaAbierta,
                            focusRequester = focoBotonChat,
                            focoIzquierda = focoIzquierda,
                            focoDerecha = focoDerecha,
                            focoArriba = focoArriba,
                            onEnfocado = { focoEnEscribir = false },
                            onClick = onAbrirListaChat,
                        )

                        BotonControlId.ESCRIBIR -> BotonControlReproductor(
                            texto = stringResource(R.string.enviar_chat_boton),
                            iconoRes = R.drawable.ic_control_escribir,
                            soloIcono = soloIcono,
                            compacto = filaCompacta,
                            habilitadoFoco = !hayListaAbierta,
                            focusRequester = focoBotonEscribir,
                            focoIzquierda = focoIzquierda,
                            focoDerecha = focoDerecha,
                            focoArriba = focoArriba,
                            onEnfocado = { focoEnEscribir = true },
                            onClick = onEscribir,
                        )
                    }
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
private fun BotonControlReproductor(
    texto: String,
    @DrawableRes iconoRes: Int,
    soloIcono: Boolean,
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
    val relleno = when {
        soloIcono -> PaddingValues(horizontal = 10.dp, vertical = 8.dp)
        compacto -> PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        else -> ButtonDefaults.ContentPadding
    }
    val estiloTexto = if (compacto) {
        MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp)
    } else {
        MaterialTheme.typography.labelLarge
    }
    val tamanoIcono = if (compacto) 18.dp else 20.dp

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
        Icon(
            painter = painterResource(iconoRes),
            contentDescription = if (soloIcono) texto else null,
            modifier = Modifier.size(tamanoIcono),
        )
        if (!soloIcono) {
            Spacer(modifier = Modifier.width(if (compacto) 6.dp else 8.dp))
            Text(
                text = texto,
                style = estiloTexto,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
