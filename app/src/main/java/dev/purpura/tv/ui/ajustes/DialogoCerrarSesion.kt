package dev.purpura.tv.ui.ajustes

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.purpura.tv.R
import dev.purpura.tv.ui.comun.DialogoConfirmacion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ControladorCierreSesion(
    private val onCerrarSesionConfirmado: () -> Unit,
) {
    private val _mostrandoDialogo = MutableStateFlow(false)
    val mostrandoDialogo: StateFlow<Boolean> = _mostrandoDialogo.asStateFlow()

    fun solicitarCierre() {
        _mostrandoDialogo.value = true
    }

    fun cancelar() {
        _mostrandoDialogo.value = false
    }

    fun alPulsarAtras(): Boolean {
        if (!_mostrandoDialogo.value) return false
        _mostrandoDialogo.value = false
        return true
    }

    fun confirmar() {
        if (!_mostrandoDialogo.value) return
        _mostrandoDialogo.value = false
        onCerrarSesionConfirmado()
    }
}

@Composable
internal fun DialogoCerrarSesion(
    onCancelar: () -> Unit,
    onConfirmar: () -> Unit,
) {
    DialogoConfirmacion(
        titulo = stringResource(R.string.sesion_confirmar_cerrar_titulo),
        mensaje = stringResource(R.string.sesion_confirmar_cerrar_mensaje),
        textoCancelar = stringResource(R.string.sesion_cancelar),
        textoConfirmar = stringResource(R.string.sesion_cerrar),
        onCancelar = onCancelar,
        onConfirmar = onConfirmar,
        focoInicialEnConfirmar = false,
    )
}
