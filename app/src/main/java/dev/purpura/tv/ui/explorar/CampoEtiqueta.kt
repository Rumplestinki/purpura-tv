package dev.purpura.tv.ui.explorar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val FormaCampo = RoundedCornerShape(10.dp)
private val BordeCampoReposo = Color(0xFF2D2D38)

/** Pide al teclado flotante de Google que se quede en el centro y no tape el panel. */
private const val IME_TECLADO_CENTRADO = "horizontalAlignment=center"

/**
 * Para escribir una etiqueta que no está en la lista. Como en Buscar, el teclado solo se abre con OK:
 * hace falta activar `showKeyboardOnFocus`, porque sin sesión de escritura `show()` no hace nada.
 */
@Composable
internal fun CampoEtiqueta(
    foco: FocusRequester,
    onConfirmar: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val escala = LocalDimensionesPantalla.current.escalaTitulos
    val campo = rememberTextFieldState()
    val teclado = LocalSoftwareKeyboardController.current
    val gestorFoco = LocalFocusManager.current
    var enfocado by remember { mutableStateOf(false) }
    var escribiendo by remember { mutableStateOf(false) }
    val abrirTeclado: () -> Unit = {
        // Cerrado con Atrás, la sesión de escritura sigue viva y basta con volver a mostrarlo.
        if (escribiendo) teclado?.show()
        escribiendo = true
    }
    val estilo = TextStyle(
        color = TextoClaro,
        fontSize = (15f * escala).sp,
        lineHeight = (20f * escala).sp,
    )

    BasicTextField(
        state = campo,
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(foco)
            .onFocusChanged {
                enfocado = it.isFocused
                if (!it.isFocused) escribiendo = false
            }
            .onPreviewKeyEvent { evento ->
                if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (evento.key) {
                    Key.DirectionDown -> {
                        gestorFoco.moveFocus(FocusDirection.Down)
                        true
                    }

                    // Encima no hay nada, y a los lados tampoco: solo mueven el cursor por el texto.
                    Key.DirectionUp -> true
                    Key.DirectionLeft -> campo.selection.start == 0 && campo.selection.end == 0
                    Key.DirectionRight -> campo.selection.end == campo.text.length

                    Key.DirectionCenter -> {
                        abrirTeclado()
                        true
                    }

                    // Hay mandos cuyo OK llega como Intro; con el teclado abierto, Intro confirma.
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
        inputTransformation = InputTransformation.maxLength(LONGITUD_MAX_ETIQUETA),
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = estilo,
        cursorBrush = SolidColor(AcentoPurpura),
        keyboardOptions = KeyboardOptions(
            imeAction = ImeAction.Done,
            platformImeOptions = PlatformImeOptions(privateImeOptions = IME_TECLADO_CENTRADO),
            showKeyboardOnFocus = escribiendo,
        ),
        onKeyboardAction = {
            teclado?.hide()
            escribiendo = false
            limpiarEtiquetaEscrita(campo.text.toString())?.let(onConfirmar)
        },
        decorator = { campoInterior ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SuperficieOscura, FormaCampo)
                    .border(
                        width = if (enfocado) 2.5.dp else 1.dp,
                        color = if (enfocado) AcentoPurpura else BordeCampoReposo,
                        shape = FormaCampo,
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (campo.text.isEmpty()) {
                    Text(
                        text = stringResource(R.string.explorar_panel_escribir_etiqueta),
                        style = estilo,
                        color = TextoSecundario,
                        maxLines = 1,
                    )
                }
                campoInterior()
            }
        },
    )
}
