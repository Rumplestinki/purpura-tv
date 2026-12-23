package dev.purpura.tv.ui.reproductor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.auth.EstadoAmpliacion
import dev.purpura.tv.ui.ajustes.CodigoQr
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val TAMANO_QR_PANEL = 132.dp
private const val MAX_LINEAS_CAMPO = 3

internal enum class TeclaPanelEscribir { ARRIBA, ABAJO, IZQUIERDA, DERECHA, OTRA }

internal enum class AccionTeclaCampo { IR_A_ENVIAR, CONSUMIR, DEJAR_PASAR }

/**
 * Flechas con el foco en el campo y el teclado cerrado. BasicTextField se queda con Abajo para
 * mover el cursor, así que se atiende a mano: va a «Enviar» si se puede, y si no se consume para
 * que el foco no salga del panel. Izquierda, derecha y arriba las resuelve el campo (cursor) y
 * focusProperties impide que el foco salga.
 */
internal fun decidirTeclaCampo(tecla: TeclaPanelEscribir, puedeEnviar: Boolean): AccionTeclaCampo =
    when (tecla) {
        TeclaPanelEscribir.ABAJO ->
            if (puedeEnviar) AccionTeclaCampo.IR_A_ENVIAR else AccionTeclaCampo.CONSUMIR

        else -> AccionTeclaCampo.DEJAR_PASAR
    }

/**
 * Panel superior para escribir en el chat: campo + contador + «Enviar», o el QR para conceder
 * el permiso de escritura. No dibuja el mensaje enviado: llega solo por el chat.
 */
@Composable
fun PanelEscribirChat(
    estado: EstadoPanelEscribir,
    onCambioTexto: (String) -> Unit,
    onEnviar: () -> Unit,
    onCancelarPermiso: () -> Unit,
    onReintentarPermiso: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val forma = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SuperficieOscura, forma)
            .border(1.5.dp, AcentoPurpura, forma)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (estado.requierePermiso) {
            ContenidoPermiso(
                ampliacion = estado.ampliacion,
                onCancelar = onCancelarPermiso,
                onReintentar = onReintentarPermiso,
            )
        } else {
            ContenidoTexto(
                estado = estado,
                onCambioTexto = onCambioTexto,
                onEnviar = onEnviar,
            )
        }
    }
}

@Composable
private fun ContenidoTexto(
    estado: EstadoPanelEscribir,
    onCambioTexto: (String) -> Unit,
    onEnviar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val teclado = LocalSoftwareKeyboardController.current
    val focoCampo = remember { FocusRequester() }
    val focoEnviar = remember { FocusRequester() }
    var campoEnfocado by remember { mutableStateOf(false) }
    val estiloTexto = TextStyle(
        color = TextoClaro,
        fontSize = (18f * dimensiones.escalaTitulos).sp,
        lineHeight = (24f * dimensiones.escalaTitulos).sp,
    )

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focoCampo.requestFocus() }
        teclado?.show()
    }

    val enviar = {
        teclado?.hide()
        onEnviar()
    }
    // El botón sigue habilitado mientras se envía (el ViewModel ignora la segunda pulsación):
    // deshabilitarlo le quitaría el foco al mando.
    val puedeEnviar = estado.texto.isNotBlank()

    // Al terminar un envío sin éxito el foco vuelve al campo, sin abrir el teclado.
    var estabaEnviando by remember { mutableStateOf(false) }
    LaunchedEffect(estado.enviando) {
        if (!estado.enviando && estabaEnviando) {
            withFrameNanos { }
            runCatching { focoCampo.requestFocus() }
            teclado?.hide()
        }
        estabaEnviando = estado.enviando
    }

    BasicTextField(
        value = estado.texto,
        onValueChange = onCambioTexto,
        readOnly = estado.enviando,
        maxLines = MAX_LINEAS_CAMPO,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focoCampo)
            .focusProperties {
                up = FocusRequester.Cancel
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
                down = if (puedeEnviar) focoEnviar else FocusRequester.Cancel
            }
            .onFocusChanged { campoEnfocado = it.isFocused }
            .onPreviewKeyEvent { evento ->
                if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val accionFlecha = decidirTeclaCampo(
                    tecla = when (evento.key) {
                        Key.DirectionDown -> TeclaPanelEscribir.ABAJO
                        Key.DirectionUp -> TeclaPanelEscribir.ARRIBA
                        Key.DirectionLeft -> TeclaPanelEscribir.IZQUIERDA
                        Key.DirectionRight -> TeclaPanelEscribir.DERECHA
                        else -> TeclaPanelEscribir.OTRA
                    },
                    puedeEnviar = puedeEnviar,
                )
                when (accionFlecha) {
                    AccionTeclaCampo.IR_A_ENVIAR -> {
                        runCatching { focoEnviar.requestFocus() }
                        return@onPreviewKeyEvent true
                    }

                    AccionTeclaCampo.CONSUMIR -> return@onPreviewKeyEvent true
                    AccionTeclaCampo.DEJAR_PASAR -> Unit
                }
                when (evento.key) {
                    Key.DirectionCenter -> {
                        teclado?.show()
                        true
                    }

                    // Un Enter físico enviaría un salto de línea que no sirve de nada.
                    Key.Enter, Key.NumPadEnter -> {
                        enviar()
                        true
                    }

                    else -> false
                }
            },
        textStyle = estiloTexto,
        cursorBrush = SolidColor(AcentoPurpura),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { enviar() }),
        decorationBox = { campo ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (campoEnfocado) 3.dp else 1.dp,
                        color = if (campoEnfocado) AcentoPurpura else TextoSecundario,
                        shape = RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                if (estado.texto.isEmpty()) {
                    Text(
                        text = stringResource(R.string.enviar_chat_placeholder),
                        style = estiloTexto,
                        color = TextoSecundario,
                        maxLines = 1,
                    )
                }
                campo()
            }
        },
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            AvisoDelPanel(estado)
        }
        Text(
            text = stringResource(
                R.string.enviar_chat_contador,
                estado.texto.codePointCount(0, estado.texto.length),
                ViewModelEscribirChat.MAX_CARACTERES,
            ),
            style = MaterialTheme.typography.bodySmall.escalar(dimensiones.escalaTitulos),
            color = TextoSecundario,
        )
        Button(
            onClick = enviar,
            enabled = puedeEnviar,
            modifier = Modifier
                .focusRequester(focoEnviar)
                .focusProperties {
                    up = focoCampo
                    down = FocusRequester.Cancel
                    left = FocusRequester.Cancel
                    right = FocusRequester.Cancel
                },
        ) {
            Text(
                text = stringResource(
                    if (estado.enviando) R.string.enviar_chat_enviando else R.string.enviar_chat_enviar,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AvisoDelPanel(estado: EstadoPanelEscribir) {
    val dimensiones = LocalDimensionesPantalla.current
    val texto = when (val aviso = estado.aviso) {
        is AvisoEscribirChat.Motivo -> aviso.texto
        AvisoEscribirChat.SinSesion -> stringResource(R.string.enviar_chat_aviso_sin_sesion)
        AvisoEscribirChat.DemasiadosMensajes -> stringResource(R.string.enviar_chat_aviso_demasiados)
        AvisoEscribirChat.ErrorInesperado -> stringResource(R.string.enviar_chat_aviso_inesperado)
        AvisoEscribirChat.EnvioAnteriorEnCurso ->
            stringResource(R.string.enviar_chat_aviso_envio_anterior)
        null -> return
    }
    Text(
        text = texto,
        style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
        color = MaterialTheme.colorScheme.error,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ContenidoPermiso(
    ampliacion: EstadoAmpliacion,
    onCancelar: () -> Unit,
    onReintentar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focoCancelar = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focoCancelar.requestFocus() }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ampliacion is EstadoAmpliacion.EsperandoAprobacion) {
            CodigoQr(
                contenido = ampliacion.urlVerificacion,
                tamano = TAMANO_QR_PANEL,
                descripcion = stringResource(R.string.enviar_chat_permiso_descripcion_qr),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.enviar_chat_permiso_titulo),
                style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                color = TextoClaro,
            )
            when (ampliacion) {
                is EstadoAmpliacion.EsperandoAprobacion -> Text(
                    text = stringResource(R.string.enviar_chat_permiso_codigo, ampliacion.codigoUsuario),
                    style = MaterialTheme.typography.headlineSmall.escalar(dimensiones.escalaTitulos),
                    color = AcentoPurpura,
                )

                is EstadoAmpliacion.Error -> Text(
                    text = ampliacion.mensaje,
                    style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                    color = MaterialTheme.colorScheme.error,
                )

                else -> Text(
                    text = stringResource(R.string.enviar_chat_permiso_preparando),
                    style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                    color = TextoSecundario,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onCancelar,
                    modifier = Modifier
                        .focusRequester(focoCancelar)
                        .focusProperties { up = FocusRequester.Cancel; down = FocusRequester.Cancel },
                ) {
                    Text(text = stringResource(R.string.sesion_cancelar), maxLines = 1)
                }
                if (ampliacion is EstadoAmpliacion.Error) {
                    Button(onClick = onReintentar) {
                        Text(text = stringResource(R.string.sesion_reintentar), maxLines = 1)
                    }
                }
            }
        }
    }
}
