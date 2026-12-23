package dev.purpura.tv.ui.reproductor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.DenseListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.RadioButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.chat.EsquinaChat
import dev.purpura.tv.player.OpcionCalidad
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar

private val FondoPanelLista = Color(0xEB121212)

internal enum class AjusteChat {
    MODO,
    POSICION,
    ANCHO,
    LETRA,
}

/** «Posición» solo sale con el chat superpuesto: los demás modos no se pueden mover. */
internal fun construirAjustesChat(modoChat: ModoChat): List<AjusteChat> = when (modoChat) {
    ModoChat.OCULTO -> listOf(AjusteChat.MODO)
    ModoChat.LADO_A_LADO -> listOf(AjusteChat.MODO, AjusteChat.ANCHO, AjusteChat.LETRA)
    ModoChat.SUPERPUESTO ->
        listOf(AjusteChat.MODO, AjusteChat.POSICION, AjusteChat.ANCHO, AjusteChat.LETRA)
}

@Composable
internal fun ListaOpcionesCalidad(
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
        colors = SurfaceDefaults.colors(containerColor = FondoPanelLista),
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
                            up = if (indice == 0) FocusRequester.Cancel else FocusRequester.Default
                            down = if (indice == opciones.lastIndex) {
                                FocusRequester.Cancel
                            } else {
                                FocusRequester.Default
                            }
                        },
                    headlineContent = {
                        Text(
                            text = etiquetaOpcionCalidad(opcion),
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
internal fun ListaAjustesChat(
    modoChat: ModoChat,
    anchoChat: AnchoChat,
    letraChat: LetraChat,
    focoAjusteModo: FocusRequester,
    onCiclarModoChat: () -> Unit,
    onCiclarAnchoChat: () -> Unit,
    onCiclarLetraChat: () -> Unit,
    modifier: Modifier = Modifier,
    esquinaChat: EsquinaChat = EsquinaChat.PREDETERMINADA,
    onCiclarEsquinaChat: () -> Unit = {},
) {
    val dimensiones = LocalDimensionesPantalla.current
    val ajustes = construirAjustesChat(modoChat)
    Surface(
        modifier = modifier
            .widthIn(
                min = dimensiones.anchoMinSelectorCalidad,
                max = dimensiones.anchoMaxSelectorCalidad,
            )
            .heightIn(max = dimensiones.altoMaxSelectorCalidad),
        shape = RoundedCornerShape(12.dp),
        colors = SurfaceDefaults.colors(containerColor = FondoPanelLista),
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = 12.dp, horizontal = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.chat_titulo_lista),
                style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )

            ajustes.forEachIndexed { indice, ajuste ->
                val titulo = when (ajuste) {
                    AjusteChat.MODO -> stringResource(R.string.chat_ajuste_modo)
                    AjusteChat.POSICION -> stringResource(R.string.chat_ajuste_posicion)
                    AjusteChat.ANCHO -> stringResource(R.string.chat_ajuste_ancho)
                    AjusteChat.LETRA -> stringResource(R.string.chat_ajuste_letra)
                }
                val valor = when (ajuste) {
                    AjusteChat.MODO -> etiquetaModoChat(modoChat)
                    AjusteChat.POSICION -> etiquetaEsquinaChat(esquinaChat)
                    AjusteChat.ANCHO -> etiquetaAnchoChat(anchoChat)
                    AjusteChat.LETRA -> etiquetaLetraChat(letraChat)
                }
                val accion = when (ajuste) {
                    AjusteChat.MODO -> onCiclarModoChat
                    AjusteChat.POSICION -> onCiclarEsquinaChat
                    AjusteChat.ANCHO -> onCiclarAnchoChat
                    AjusteChat.LETRA -> onCiclarLetraChat
                }

                DenseListItem(
                    selected = false,
                    onClick = accion,
                    modifier = Modifier
                        .then(
                            if (ajuste == AjusteChat.MODO) {
                                Modifier.focusRequester(focoAjusteModo)
                            } else {
                                Modifier
                            },
                        )
                        .focusProperties {
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                            up = if (indice == 0) FocusRequester.Cancel else FocusRequester.Default
                            down = if (indice == ajustes.lastIndex) {
                                FocusRequester.Cancel
                            } else {
                                FocusRequester.Default
                            }
                        },
                    headlineContent = {
                        Text(
                            text = titulo,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        Text(
                            text = valor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
    }
}

@Composable
internal fun etiquetaOpcionCalidad(opcion: OpcionCalidad): String = when (opcion) {
    OpcionCalidad.Auto -> stringResource(R.string.calidad_auto)
    is OpcionCalidad.Fija -> opcion.etiqueta
    is OpcionCalidad.Directa -> opcion.etiqueta
    OpcionCalidad.SoloAudio -> stringResource(R.string.calidad_solo_audio)
}

@Composable
private fun etiquetaModoChat(modo: ModoChat): String = when (modo) {
    ModoChat.LADO_A_LADO -> stringResource(R.string.chat_modo_lado_a_lado)
    ModoChat.SUPERPUESTO -> stringResource(R.string.chat_modo_superpuesto)
    ModoChat.OCULTO -> stringResource(R.string.chat_modo_oculto)
}

@Composable
private fun etiquetaEsquinaChat(esquina: EsquinaChat): String = when (esquina) {
    EsquinaChat.ABAJO_DERECHA -> stringResource(R.string.chat_esquina_abajo_derecha)
    EsquinaChat.ABAJO_IZQUIERDA -> stringResource(R.string.chat_esquina_abajo_izquierda)
    EsquinaChat.ARRIBA_IZQUIERDA -> stringResource(R.string.chat_esquina_arriba_izquierda)
    EsquinaChat.ARRIBA_DERECHA -> stringResource(R.string.chat_esquina_arriba_derecha)
}

@Composable
private fun etiquetaAnchoChat(ancho: AnchoChat): String = when (ancho) {
    AnchoChat.CHICO -> stringResource(R.string.chat_ancho_chico)
    AnchoChat.MEDIANO -> stringResource(R.string.chat_ancho_mediano)
    AnchoChat.GRANDE -> stringResource(R.string.chat_ancho_grande)
}

@Composable
private fun etiquetaLetraChat(letra: LetraChat): String = when (letra) {
    LetraChat.CHICA -> stringResource(R.string.chat_letra_chica)
    LetraChat.MEDIANA -> stringResource(R.string.chat_letra_mediana)
    LetraChat.GRANDE -> stringResource(R.string.chat_letra_grande)
}
