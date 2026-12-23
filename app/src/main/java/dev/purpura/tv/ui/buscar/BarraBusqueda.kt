package dev.purpura.tv.ui.buscar

import android.view.InputDevice
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.LocalRestauradorFoco
import dev.purpura.tv.ui.comun.RegistrarFilaFoco
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private const val FILA_CAMPO_BUSQUEDA = "buscar_campo"
private const val CLAVE_CAMPO_BUSQUEDA = "campo"
private val CLAVES_CAMPO_BUSQUEDA = listOf(CLAVE_CAMPO_BUSQUEDA)

private val BordeCampoReposo = Color(0xFF2D2D38)

private val LimiteConsulta = InputTransformation {
    if (length > BuscarViewModel.LONGITUD_MAX_CONSULTA) {
        delete(BuscarViewModel.LONGITUD_MAX_CONSULTA, length)
    }
}

/**
 * Campo de Buscar. El teclado solo se abre con OK o «Limpiar»: `showKeyboardOnFocus` únicamente
 * funciona con [TextFieldState], y sin sesión de escritura `show()` no hace nada. Por eso se abre
 * activando esa opción, que inicia la sesión y muestra el teclado.
 *
 * [onDejarDeEsperar] avisa de que la persona se ha movido o va a escribir.
 */
@Composable
internal fun BarraBusqueda(
    campo: TextFieldState,
    consulta: String,
    focoCampo: FocusRequester,
    focoPrimeraFila: FocusRequester,
    tieneFilaInferior: Boolean,
    onBuscarAhora: () -> Unit,
    onLimpiarConsulta: () -> Unit,
    onDejarDeEsperar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var campoEnfocado by remember { mutableStateOf(false) }
    var escribiendo by remember { mutableStateOf(false) }
    val restaurador = LocalRestauradorFoco.current
    RegistrarFilaFoco(
        fila = FILA_CAMPO_BUSQUEDA,
        orden = 0,
        claves = CLAVES_CAMPO_BUSQUEDA,
        foco = { focoCampo },
    )

    val abrirTeclado: () -> Unit = {
        onDejarDeEsperar()
        if (escribiendo) {
            // Cerrado con Atrás: la sesión sigue viva y basta con volver a mostrarlo.
            keyboardController?.show()
        } else {
            escribiendo = campoEnfocado || runCatching { focoCampo.requestFocus() }.getOrDefault(false)
        }
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            state = campo,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focoCampo)
                .onFocusChanged {
                    val perdido = campoEnfocado && !it.isFocused
                    campoEnfocado = it.isFocused
                    if (it.isFocused) restaurador?.recordar(FILA_CAMPO_BUSQUEDA, CLAVE_CAMPO_BUSQUEDA, 0)
                    if (perdido) {
                        escribiendo = false
                        onDejarDeEsperar()
                    }
                }
                .onPreviewKeyEvent { evento ->
                    if (evento.type != KeyEventType.KeyDown) {
                        return@onPreviewKeyEvent false
                    }
                    when (evento.key) {
                        Key.DirectionDown -> {
                            if (tieneFilaInferior) {
                                bajarAResultados(focoPrimeraFila) {
                                    focusManager.moveFocus(FocusDirection.Down)
                                }
                                true
                            } else {
                                false
                            }
                        }

                        Key.DirectionLeft -> {
                            val alInicio = campo.selection.start == 0 && campo.selection.end == 0
                            if (alInicio || evento.vieneDelMando()) {
                                focusManager.moveFocus(FocusDirection.Left)
                                true
                            } else {
                                false
                            }
                        }

                        Key.DirectionRight -> {
                            val alFinal = campo.selection.end == campo.text.length
                            if (consulta.isNotEmpty() && (alFinal || evento.vieneDelMando())) {
                                focusManager.moveFocus(FocusDirection.Right)
                                true
                            } else {
                                false
                            }
                        }

                        Key.DirectionCenter -> {
                            abrirTeclado()
                            true
                        }

                        // Hay mandos cuyo OK llega como Intro; con el teclado abierto, Intro busca.
                        Key.Enter, Key.NumPadEnter -> when {
                            evento.nativeKeyEvent.repeatCount > 0 -> true
                            escribiendo -> false
                            else -> {
                                abrirTeclado()
                                true
                            }
                        }

                        else -> false
                    }
                }
                .semantics {
                    onClick {
                        abrirTeclado()
                        true
                    }
                },
            inputTransformation = LimiteConsulta,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = TextStyle(
                color = TextoClaro,
                fontSize = (18f * dimensiones.escalaTitulos).sp,
                lineHeight = (24f * dimensiones.escalaTitulos).sp,
                fontWeight = FontWeight.Normal,
            ),
            cursorBrush = SolidColor(AcentoPurpura),
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Search,
                showKeyboardOnFocus = escribiendo,
            ),
            onKeyboardAction = {
                keyboardController?.hide()
                escribiendo = false
                onBuscarAhora()
            },
            decorator = { campoInterior ->
                DecoracionCampo(
                    vacio = campo.text.isEmpty(),
                    enfocado = campoEnfocado,
                    escribiendo = escribiendo,
                    campoInterior = campoInterior,
                )
            },
        )

        if (consulta.isNotEmpty()) {
            Button(
                onClick = {
                    campo.clearText()
                    onLimpiarConsulta()
                    abrirTeclado()
                },
                modifier = Modifier.focusProperties { left = focoCampo },
                colors = ButtonDefaults.colors(
                    containerColor = SuperficieOscura,
                    contentColor = TextoClaro,
                    focusedContainerColor = AcentoPurpura,
                    focusedContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(text = stringResource(R.string.buscar_limpiar))
            }
        }
    }
}

@Composable
private fun DecoracionCampo(
    vacio: Boolean,
    enfocado: Boolean,
    escribiendo: Boolean,
    campoInterior: @Composable () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val formaCampo = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SuperficieOscura, formaCampo)
            .border(
                width = if (enfocado) 3.dp else 1.dp,
                color = if (enfocado) AcentoPurpura else BordeCampoReposo,
                shape = formaCampo,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_nav_buscar),
            contentDescription = null,
            tint = if (enfocado) AcentoPurpura else TextoSecundario,
            modifier = Modifier.size(22.dp),
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (vacio) {
                Text(
                    text = stringResource(
                        if (enfocado && !escribiendo) R.string.buscar_ayuda_ok else R.string.buscar_placeholder,
                    ),
                    color = TextoSecundario,
                    fontSize = (18f * dimensiones.escalaTitulos).sp,
                    lineHeight = (24f * dimensiones.escalaTitulos).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            campoInterior()
        }
    }
}

/** Las flechas del mando cambian de elemento; las de un teclado físico o en pantalla mueven el cursor. */
private fun KeyEvent.vieneDelMando(): Boolean {
    val evento = nativeKeyEvent
    val dispositivo = evento.device ?: return false
    return dispositivo.supportsSource(InputDevice.SOURCE_DPAD) &&
        (!dispositivo.isVirtual || evento.source == InputDevice.SOURCE_HDMI) &&
        evento.source != InputDevice.SOURCE_KEYBOARD
}

/** Con la fila desplazada, la primera tarjeta ya no existe y no admite el foco: se baja a la que toque. */
internal fun bajarAResultados(focoPrimeraFila: FocusRequester, moverAbajo: () -> Unit) {
    if (!runCatching { focoPrimeraFila.requestFocus() }.getOrDefault(false)) moverAbajo()
}
