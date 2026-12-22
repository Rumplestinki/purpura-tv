package dev.purpura.tv.ui.navegacion

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.DialogoConfirmacion

/**
 * Lee [visible] dentro de este composable para que abrirlo no recomponga la pantalla entera.
 */
@Composable
fun DialogoSalir(
    visible: () -> Boolean,
    onCancelar: () -> Unit,
    onAtras: () -> Unit,
    onAceptar: () -> Unit,
) {
    if (!visible()) return
    DialogoConfirmacion(
        titulo = stringResource(R.string.salir_titulo),
        textoCancelar = stringResource(R.string.salir_cancelar),
        textoConfirmar = stringResource(R.string.salir_aceptar),
        onCancelar = onCancelar,
        onConfirmar = onAceptar,
        focoInicialEnConfirmar = true,
        onAtras = onAtras,
    )
}
