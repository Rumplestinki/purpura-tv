package dev.purpura.tv.ui.comun

import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.onLongClick
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class DecisionPulsacionOk(
    val consumido: Boolean = false,
    val programarTemporizadorLarga: Boolean = false,
    val cancelarTemporizadorLarga: Boolean = false,
    val ejecutarCorta: Boolean = false,
)

class ControladorPulsacionOk(
    habilitadoInicial: Boolean = true,
) {
    var habilitado: Boolean = habilitadoInicial
        private set

    private var pulsacionActiva: Boolean = false

    val hayPulsacionActiva: Boolean
        get() = pulsacionActiva

    fun actualizarHabilitado(nuevoHabilitado: Boolean): Boolean {
        habilitado = nuevoHabilitado
        return if (!nuevoHabilitado) {
            cancelar()
        } else {
            false
        }
    }

    fun cancelar(): Boolean {
        val estabaActiva = pulsacionActiva
        pulsacionActiva = false
        return estabaActiva
    }

    fun procesarEvento(
        esTeclaConfirmacion: Boolean,
        tipo: TipoEventoTecla,
        repeatCount: Int = 0,
        tieneAccionLarga: Boolean = true,
    ): DecisionPulsacionOk {
        if (!esTeclaConfirmacion || !habilitado) {
            return DecisionPulsacionOk()
        }
        return when (tipo) {
            TipoEventoTecla.DOWN -> {
                if (repeatCount == 0 && !pulsacionActiva) {
                    pulsacionActiva = true
                    DecisionPulsacionOk(
                        consumido = true,
                        programarTemporizadorLarga = tieneAccionLarga,
                    )
                } else {
                    DecisionPulsacionOk(consumido = true)
                }
            }

            TipoEventoTecla.UP -> {
                val eraPulsacionCorta = pulsacionActiva
                pulsacionActiva = false
                DecisionPulsacionOk(
                    consumido = true,
                    cancelarTemporizadorLarga = true,
                    ejecutarCorta = eraPulsacionCorta,
                )
            }

            TipoEventoTecla.OTRO -> DecisionPulsacionOk()
        }
    }

    fun alVencerTemporizadorLarga(): Boolean {
        if (!habilitado || !pulsacionActiva) {
            pulsacionActiva = false
            return false
        }
        pulsacionActiva = false
        return true
    }
}

fun Modifier.pulsacionOk(
    onCorta: () -> Unit,
    onLarga: (() -> Unit)? = null,
    habilitado: Boolean = true,
    etiquetaLarga: String? = null,
): Modifier = this then ElementoPulsacionOk(
    onCorta = onCorta,
    onLarga = onLarga,
    habilitado = habilitado,
    etiquetaLarga = etiquetaLarga,
)

private data class ElementoPulsacionOk(
    val onCorta: () -> Unit,
    val onLarga: (() -> Unit)?,
    val habilitado: Boolean,
    val etiquetaLarga: String?,
) : ModifierNodeElement<NodoPulsacionOk>() {

    override fun create(): NodoPulsacionOk = NodoPulsacionOk(
        onCorta = onCorta,
        onLarga = onLarga,
        habilitado = habilitado,
        etiquetaLarga = etiquetaLarga,
    )

    override fun update(node: NodoPulsacionOk) {
        node.actualizar(
            onCorta = onCorta,
            onLarga = onLarga,
            habilitado = habilitado,
            etiquetaLarga = etiquetaLarga,
        )
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pulsacionOk"
        properties["habilitado"] = habilitado
        properties["etiquetaLarga"] = etiquetaLarga
        properties["tieneAccionLarga"] = onLarga != null
    }
}

private class NodoPulsacionOk(
    private var onCorta: () -> Unit,
    private var onLarga: (() -> Unit)?,
    private var habilitado: Boolean,
    private var etiquetaLarga: String?,
) : Modifier.Node(),
    KeyInputModifierNode,
    FocusEventModifierNode,
    SemanticsModifierNode,
    CompositionLocalConsumerModifierNode {

    private val controlador = ControladorPulsacionOk(habilitadoInicial = habilitado)
    private var trabajoPulsacionLarga: Job? = null

    fun actualizar(
        onCorta: () -> Unit,
        onLarga: (() -> Unit)?,
        habilitado: Boolean,
        etiquetaLarga: String?,
    ) {
        val teniaAccionLarga = this.onLarga != null
        val tieneAccionLarga = onLarga != null
        val cambioSemantica = this.habilitado != habilitado ||
            this.etiquetaLarga != etiquetaLarga ||
            teniaAccionLarga != tieneAccionLarga

        this.onCorta = onCorta
        this.onLarga = onLarga
        this.etiquetaLarga = etiquetaLarga

        if (this.habilitado != habilitado) {
            this.habilitado = habilitado
            if (controlador.actualizarHabilitado(habilitado) || !habilitado) {
                cancelarTemporizador()
            }
        } else if (!tieneAccionLarga) {
            cancelarTemporizador()
        }

        if (cambioSemantica) {
            invalidateSemantics()
        }
    }

    override fun onFocusEvent(focusState: FocusState) {
        if (!focusState.hasFocus) {
            cancelarPulsacion()
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean = false

    override fun onPreKeyEvent(event: KeyEvent): Boolean {
        val tipo = when (event.type) {
            KeyEventType.KeyDown -> TipoEventoTecla.DOWN
            KeyEventType.KeyUp -> TipoEventoTecla.UP
            else -> TipoEventoTecla.OTRO
        }
        val decision = controlador.procesarEvento(
            esTeclaConfirmacion = esTeclaConfirmacionOk(event.key),
            tipo = tipo,
            repeatCount = event.nativeKeyEvent.repeatCount,
            tieneAccionLarga = onLarga != null,
        )
        if (decision.cancelarTemporizadorLarga) {
            cancelarTemporizador()
        }
        if (decision.programarTemporizadorLarga) {
            programarTemporizadorLarga()
        }
        if (decision.ejecutarCorta) {
            onCorta()
        }
        return decision.consumido
    }

    override fun SemanticsPropertyReceiver.applySemantics() {
        if (habilitado && onLarga != null) {
            onLongClick(label = etiquetaLarga) {
                if (!habilitado) return@onLongClick false
                val accion = onLarga ?: return@onLongClick false
                cancelarPulsacion()
                accion()
                true
            }
        }
    }

    override fun onReset() {
        cancelarPulsacion()
    }

    override fun onDetach() {
        cancelarPulsacion()
    }

    private fun programarTemporizadorLarga() {
        if (!isAttached) return
        cancelarTemporizador()
        val tiempoMs = currentValueOf(LocalViewConfiguration).longPressTimeoutMillis
        trabajoPulsacionLarga = coroutineScope.launch {
            delay(tiempoMs)
            if (isAttached && controlador.alVencerTemporizadorLarga()) {
                trabajoPulsacionLarga = null
                onLarga?.invoke()
            }
        }
    }

    private fun cancelarTemporizador() {
        trabajoPulsacionLarga?.cancel()
        trabajoPulsacionLarga = null
    }

    private fun cancelarPulsacion() {
        cancelarTemporizador()
        controlador.cancelar()
    }
}

private fun esTeclaConfirmacionOk(key: Key): Boolean =
    key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter
