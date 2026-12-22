package dev.purpura.tv.ui.comun

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo

enum class TipoEventoTecla {
    DOWN,
    UP,
    OTRO,
}

class GuardiaConfirmacionDialogo {
    private var pulsacionNuevaActiva = false

    fun procesarEvento(
        esTeclaConfirmacion: Boolean,
        tipo: TipoEventoTecla,
        repeatCount: Int = 0,
    ): Boolean {
        if (!esTeclaConfirmacion) {
            return false
        }
        return when (tipo) {
            TipoEventoTecla.DOWN -> {
                if (repeatCount == 0) {
                    pulsacionNuevaActiva = true
                    false
                } else {
                    true
                }
            }

            TipoEventoTecla.UP -> {
                if (pulsacionNuevaActiva) {
                    pulsacionNuevaActiva = false
                    false
                } else {
                    true
                }
            }

            TipoEventoTecla.OTRO -> false
        }
    }
}

fun Modifier.ignorarOkHastaNuevaPulsacion(clave: Any? = Unit): Modifier =
    this then ElementoGuardiaPulsacionLarga(clave)

private data class ElementoGuardiaPulsacionLarga(
    val clave: Any?,
) : ModifierNodeElement<NodoGuardiaPulsacionLarga>() {

    override fun create(): NodoGuardiaPulsacionLarga = NodoGuardiaPulsacionLarga(clave)

    override fun update(node: NodoGuardiaPulsacionLarga) {
        node.actualizarClave(clave)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "ignorarOkHastaNuevaPulsacion"
        properties["clave"] = clave
    }
}

private class NodoGuardiaPulsacionLarga(
    private var claveActual: Any?,
) : Modifier.Node(), KeyInputModifierNode {

    private var guardia = GuardiaConfirmacionDialogo()

    fun actualizarClave(nuevaClave: Any?) {
        if (nuevaClave != claveActual) {
            claveActual = nuevaClave
            guardia = GuardiaConfirmacionDialogo()
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean = false

    override fun onPreKeyEvent(event: KeyEvent): Boolean {
        val tipo = when (event.type) {
            KeyEventType.KeyDown -> TipoEventoTecla.DOWN
            KeyEventType.KeyUp -> TipoEventoTecla.UP
            else -> TipoEventoTecla.OTRO
        }
        val esConfirmacion = event.key == Key.DirectionCenter ||
            event.key == Key.Enter ||
            event.key == Key.NumPadEnter
        return guardia.procesarEvento(
            esTeclaConfirmacion = esConfirmacion,
            tipo = tipo,
            repeatCount = event.nativeKeyEvent.repeatCount,
        )
    }
}
