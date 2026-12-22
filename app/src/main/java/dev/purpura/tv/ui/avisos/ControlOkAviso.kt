package dev.purpura.tv.ui.avisos

enum class TipoEventoTeclaAviso {
    DOWN,
    UP,
    OTRO,
}

enum class AccionOkAviso {
    PASAR,
    CONSUMIR,
    ENTREGAR_CORTA,
    ABRIR,
}

class ControlOkAviso(
    private val umbralLargaMs: Long = UMBRAL_PULSACION_LARGA_MS,
) {
    private var inicioPulsacionMs: Long? = null
    private var yaAbrio: Boolean = false
    private var tarjetaDesaparecioDurantePulsacion: Boolean = false

    val hayPulsacionRetenida: Boolean
        get() = inicioPulsacionMs != null && !yaAbrio

    fun alDesaparecerTarjeta() {
        if (inicioPulsacionMs != null && !yaAbrio) {
            tarjetaDesaparecioDurantePulsacion = true
        }
    }

    fun cancelar() {
        inicioPulsacionMs = null
        yaAbrio = false
        tarjetaDesaparecioDurantePulsacion = false
    }

    fun alComprobarTiempo(
        tarjetaVisible: Boolean,
        ahoraMs: Long,
    ): AccionOkAviso {
        if (yaAbrio) return AccionOkAviso.CONSUMIR
        val inicio = inicioPulsacionMs ?: return AccionOkAviso.PASAR

        if (!tarjetaVisible) {
            tarjetaDesaparecioDurantePulsacion = true
            return AccionOkAviso.CONSUMIR
        }

        if (!tarjetaDesaparecioDurantePulsacion && (ahoraMs - inicio) >= umbralLargaMs) {
            yaAbrio = true
            inicioPulsacionMs = null
            return AccionOkAviso.ABRIR
        }

        return AccionOkAviso.CONSUMIR
    }

    fun procesarEvento(
        esTeclaOk: Boolean,
        tipo: TipoEventoTeclaAviso,
        repeatCount: Int = 0,
        tarjetaVisible: Boolean,
        ahoraMs: Long,
    ): AccionOkAviso {
        if (!esTeclaOk || tipo == TipoEventoTeclaAviso.OTRO) {
            return AccionOkAviso.PASAR
        }

        return when (tipo) {
            TipoEventoTeclaAviso.DOWN -> procesarDown(
                repeatCount = repeatCount,
                tarjetaVisible = tarjetaVisible,
                ahoraMs = ahoraMs,
            )

            TipoEventoTeclaAviso.UP -> procesarUp(
                tarjetaVisible = tarjetaVisible,
                ahoraMs = ahoraMs,
            )

            TipoEventoTeclaAviso.OTRO -> AccionOkAviso.PASAR
        }
    }

    private fun procesarDown(
        repeatCount: Int,
        tarjetaVisible: Boolean,
        ahoraMs: Long,
    ): AccionOkAviso {
        if (repeatCount == 0) {
            if (!tarjetaVisible && inicioPulsacionMs == null && !yaAbrio) {
                return AccionOkAviso.PASAR
            }
            if (inicioPulsacionMs == null && !yaAbrio) {
                inicioPulsacionMs = ahoraMs
                tarjetaDesaparecioDurantePulsacion = false
            }
            return AccionOkAviso.CONSUMIR
        }

        if (yaAbrio) {
            return AccionOkAviso.CONSUMIR
        }

        val inicio = inicioPulsacionMs ?: return AccionOkAviso.PASAR

        if (!tarjetaVisible) {
            tarjetaDesaparecioDurantePulsacion = true
            return AccionOkAviso.CONSUMIR
        }

        if (!tarjetaDesaparecioDurantePulsacion && (ahoraMs - inicio) >= umbralLargaMs) {
            yaAbrio = true
            inicioPulsacionMs = null
            return AccionOkAviso.ABRIR
        }

        return AccionOkAviso.CONSUMIR
    }

    private fun procesarUp(
        tarjetaVisible: Boolean,
        ahoraMs: Long,
    ): AccionOkAviso {
        if (yaAbrio) {
            cancelar()
            return AccionOkAviso.CONSUMIR
        }

        val inicio = inicioPulsacionMs ?: return AccionOkAviso.PASAR
        val desaparecio = tarjetaDesaparecioDurantePulsacion || !tarjetaVisible
        cancelar()

        return when {
            desaparecio -> AccionOkAviso.ENTREGAR_CORTA
            (ahoraMs - inicio) >= umbralLargaMs -> AccionOkAviso.ABRIR
            else -> AccionOkAviso.ENTREGAR_CORTA
        }
    }

    companion object {
        const val UMBRAL_PULSACION_LARGA_MS: Long = 600L
    }
}
