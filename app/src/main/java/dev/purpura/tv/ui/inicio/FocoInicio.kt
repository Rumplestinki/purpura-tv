package dev.purpura.tv.ui.inicio

sealed interface DestinoFocoTrasQuitar {
    data class Tarjeta(val idVod: String) : DestinoFocoTrasQuitar
    data object EstadoVacio : DestinoFocoTrasQuitar
}

fun calcularFocoTrasQuitar(
    idsActuales: List<String>,
    idEliminado: String,
): DestinoFocoTrasQuitar {
    val indice = idsActuales.indexOf(idEliminado)
    if (indice < 0) {
        val primero = idsActuales.firstOrNull()
        return if (primero != null) {
            DestinoFocoTrasQuitar.Tarjeta(primero)
        } else {
            DestinoFocoTrasQuitar.EstadoVacio
        }
    }
    val restantes = idsActuales.filterIndexed { i, _ -> i != indice }
    if (restantes.isEmpty()) {
        return DestinoFocoTrasQuitar.EstadoVacio
    }
    val indiceDestino = indice.coerceAtMost(restantes.lastIndex)
    return DestinoFocoTrasQuitar.Tarjeta(restantes[indiceDestino])
}

fun calcularIdFocoAlVolver(
    idsActuales: List<String>,
    idVodAbierto: String?,
    ultimoIdEnfocado: String?,
): String? {
    if (idsActuales.isEmpty()) return null
    if (idVodAbierto != null && idVodAbierto in idsActuales) {
        return idVodAbierto
    }
    if (ultimoIdEnfocado != null && ultimoIdEnfocado in idsActuales) {
        return ultimoIdEnfocado
    }
    return idsActuales.first()
}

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
