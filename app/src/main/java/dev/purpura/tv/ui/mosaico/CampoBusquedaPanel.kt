package dev.purpura.tv.ui.mosaico

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

private val BordeCampoReposo = Color(0xFF2D2D38)

/** Pide al teclado flotante de Google que se quede en el centro de la pantalla. */
private const val IME_TECLADO_CENTRADO = "horizontalAlignment=center"

@Composable
internal fun CampoBusquedaPanel(
    consulta: String,
    editando: Boolean,
    focoCampo: FocusRequester,
    puedeBajar: Boolean,
    onFocoCambiado: (Boolean) -> Unit,
    onActivarEdicion: () -> Unit,
    onCambioConsulta: (String) -> Unit,
    onConfirmarTeclado: () -> Unit,
    onBajar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val formaCampo = RoundedCornerShape(10.dp)
    var enfocado by remember { mutableStateOf(false) }
    var valorTexto by remember {
        mutableStateOf(TextFieldValue(text = consulta, selection = TextRange(consulta.length)))
    }

    if (valorTexto.text != consulta) {
        valorTexto = TextFieldValue(text = consulta, selection = TextRange(consulta.length))
    }

    val tamanoLetra = (15f * dimensiones.escalaTitulos).sp
    val altoLinea = (20f * dimensiones.escalaTitulos).sp

    if (!editando) {
        Box(
            modifier = modifier.onFocusChanged { estadoFoco ->
                enfocado = estadoFoco.hasFocus
                onFocoCambiado(estadoFoco.hasFocus)
            },
        ) {
            Surface(
                onClick = onActivarEdicion,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focoCampo)
                    .focusProperties {
                        up = FocusRequester.Cancel
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                        if (!puedeBajar) {
                            down = FocusRequester.Cancel
                        }
                    }
                    .onPreviewKeyEvent { evento ->
                        if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (evento.key) {
                            Key.DirectionDown -> {
                                if (puedeBajar) {
                                    onBajar()
                                }
                                true
                            }
                            Key.DirectionLeft,
                            Key.DirectionRight,
                            Key.DirectionUp,
                            -> true
                            else -> false
                        }
                    },
                shape = ClickableSurfaceDefaults.shape(shape = formaCampo),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = SuperficieOscura,
                    contentColor = TextoClaro,
                    focusedContainerColor = SuperficieOscura,
                    focusedContentColor = TextoClaro,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                border = ClickableSurfaceDefaults.border(
                    border = Border(
                        border = BorderStroke(1.dp, BordeCampoReposo),
                        shape = formaCampo,
                    ),
                    focusedBorder = Border(
                        border = BorderStroke(2.5.dp, AcentoPurpura),
                        shape = formaCampo,
                    ),
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_nav_buscar),
                        contentDescription = null,
                        tint = if (enfocado) AcentoPurpura else TextoSecundario,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = consulta.ifEmpty {
                            stringResource(R.string.mosaico_agregar_buscar_placeholder)
                        },
                        color = if (consulta.isEmpty()) TextoSecundario else TextoClaro,
                        fontSize = tamanoLetra,
                        lineHeight = altoLinea,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    } else {
        BasicTextField(
            value = valorTexto,
            onValueChange = { nuevo ->
                val acotado = nuevo.text.take(AgregarMosaicoViewModel.LONGITUD_MAX_CONSULTA)
                valorTexto = if (acotado.length == nuevo.text.length) {
                    nuevo
                } else {
                    nuevo.copy(
                        text = acotado,
                        selection = TextRange(acotado.length),
                    )
                }
                if (acotado != consulta) {
                    onCambioConsulta(acotado)
                }
            },
            modifier = modifier
                .focusRequester(focoCampo)
                .focusProperties {
                    up = FocusRequester.Cancel
                    left = FocusRequester.Cancel
                    right = FocusRequester.Cancel
                    if (!puedeBajar) {
                        down = FocusRequester.Cancel
                    }
                }
                .onFocusChanged { estadoFoco ->
                    enfocado = estadoFoco.isFocused
                    onFocoCambiado(estadoFoco.isFocused)
                }
                .onPreviewKeyEvent { evento ->
                    if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (evento.key) {
                        Key.DirectionUp -> true
                        Key.DirectionDown -> {
                            if (puedeBajar) {
                                onBajar()
                            }
                            true
                        }
                        Key.DirectionLeft -> {
                            valorTexto.selection.start == 0 && valorTexto.selection.end == 0
                        }
                        Key.DirectionRight -> {
                            val fin = valorTexto.text.length
                            valorTexto.selection.start == fin && valorTexto.selection.end == fin
                        }
                        Key.DirectionCenter -> {
                            keyboardController?.show()
                            true
                        }
                        else -> false
                    }
                },
            singleLine = true,
            textStyle = TextStyle(
                color = TextoClaro,
                fontSize = tamanoLetra,
                lineHeight = altoLinea,
                fontWeight = FontWeight.Normal,
            ),
            cursorBrush = SolidColor(AcentoPurpura),
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Search,
                platformImeOptions = PlatformImeOptions(privateImeOptions = IME_TECLADO_CENTRADO),
            ),
            keyboardActions = KeyboardActions(onSearch = { onConfirmarTeclado() }),
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SuperficieOscura, formaCampo)
                        .border(
                            width = 2.5.dp,
                            color = AcentoPurpura,
                            shape = formaCampo,
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_nav_buscar),
                        contentDescription = null,
                        tint = AcentoPurpura,
                        modifier = Modifier.size(18.dp),
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (valorTexto.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.mosaico_agregar_buscar_placeholder),
                                color = TextoSecundario,
                                fontSize = tamanoLetra,
                                lineHeight = altoLinea,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                }
            },
        )
    }
}
