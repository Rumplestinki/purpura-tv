package dev.purpura.tv.player.mosaico

sealed interface ResultadoDetectorTirones {
    data object IgnoradoEnGracia : ResultadoDetectorTirones

    data class Acumulado(
        val login: String,
        val cuadrosEnVentana: Int,
        val cuadrosEsperados: Float,
        val proporcionPerdida: Float,
        val ventanasMalasConsecutivas: Int,
    ) : ResultadoDetectorTirones

    data class Degradar(
        val loginOrigen: String,
        val cuadrosEnVentana: Int,
        val cuadrosEsperados: Float,
        val proporcionPerdida: Float,
    ) : ResultadoDetectorTirones
}

class DetectorTirones(
    ahoraInicialMs: Long = 0L,
    private val ventanaMs: Long = VENTANA_MS,
    private val umbralPerdida: Float = UMBRAL_PERDIDA,
    private val ventanasConsecutivasParaActuar: Int = VENTANAS_CONSECUTIVAS_PARA_ACTUAR,
    private val cooldownMs: Long = COOLDOWN_MS,
    private val graciaInicialMs: Long = GRACIA_INICIAL_MS,
) {
    private data class EstadoVentanaPlayer(
        var inicioVentanaMs: Long,
        var cuadrosPerdidos: Int,
        var fps: Float,
        var ventanasMalasConsecutivas: Int,
    )

    private val estadosPorLogin = mutableMapOf<String, EstadoVentanaPlayer>()
    private var ignorarHastaMs: Long = ahoraInicialMs + graciaInicialMs

    fun registrarInicio(ahoraMs: Long) {
        reiniciarConEspera(ahoraMs, graciaInicialMs)
    }

    fun registrarIntercambio(ahoraMs: Long) {
        reiniciarConEspera(ahoraMs, graciaInicialMs)
    }

    fun registrarCambioCalidad(ahoraMs: Long) {
        reiniciarConEspera(ahoraMs, graciaInicialMs)
    }

    fun eliminarPlayer(login: String) {
        estadosPorLogin.remove(login)
    }

    fun registrarCuadrosPerdidos(
        login: String,
        cuadrosPerdidos: Int,
        fps: Float? = null,
        ahoraMs: Long,
    ): ResultadoDetectorTirones {
        if (cuadrosPerdidos <= 0 || ahoraMs < ignorarHastaMs) {
            return ResultadoDetectorTirones.IgnoradoEnGracia
        }

        val fpsValido = fps?.takeIf { it.isFinite() && it > 0f }
        val estado = estadosPorLogin.getOrPut(login) {
            EstadoVentanaPlayer(
                inicioVentanaMs = ahoraMs,
                cuadrosPerdidos = 0,
                fps = fpsValido ?: FPS_POR_DEFECTO,
                ventanasMalasConsecutivas = 0,
            )
        }

        if (ahoraMs < estado.inicioVentanaMs) {
            return ResultadoDetectorTirones.IgnoradoEnGracia
        }

        val transcurrido = ahoraMs - estado.inicioVentanaMs
        if (transcurrido >= ventanaMs) {
            val proporcionCerrada = calcularProporcion(estado.cuadrosPerdidos, estado.fps)
            if (proporcionCerrada > umbralPerdida) {
                estado.ventanasMalasConsecutivas += 1
            } else {
                estado.ventanasMalasConsecutivas = 0
            }

            val ventanasSaltadas = (transcurrido / ventanaMs) - 1L
            if (ventanasSaltadas > 0L) {
                estado.ventanasMalasConsecutivas = 0
            }

            estado.inicioVentanaMs = if (estado.ventanasMalasConsecutivas > 0) {
                estado.inicioVentanaMs + ventanaMs
            } else {
                ahoraMs
            }
            estado.cuadrosPerdidos = 0
        }

        if (fpsValido != null) {
            estado.fps = fpsValido
        }
        estado.cuadrosPerdidos += cuadrosPerdidos

        val cuadrosEsperados = calcularCuadrosEsperados(estado.fps)
        val proporcionActual = estado.cuadrosPerdidos / cuadrosEsperados

        if (estado.ventanasMalasConsecutivas + 1 >= ventanasConsecutivasParaActuar &&
            proporcionActual > umbralPerdida
        ) {
            val resultado = ResultadoDetectorTirones.Degradar(
                loginOrigen = login,
                cuadrosEnVentana = estado.cuadrosPerdidos,
                cuadrosEsperados = cuadrosEsperados,
                proporcionPerdida = proporcionActual,
            )
            reiniciarConEspera(ahoraMs, cooldownMs)
            return resultado
        }

        return ResultadoDetectorTirones.Acumulado(
            login = login,
            cuadrosEnVentana = estado.cuadrosPerdidos,
            cuadrosEsperados = cuadrosEsperados,
            proporcionPerdida = proporcionActual,
            ventanasMalasConsecutivas = estado.ventanasMalasConsecutivas,
        )
    }

    private fun reiniciarConEspera(ahoraMs: Long, esperaMs: Long) {
        estadosPorLogin.clear()
        ignorarHastaMs = maxOf(ignorarHastaMs, ahoraMs + esperaMs)
    }

    private fun calcularCuadrosEsperados(fps: Float): Float =
        fps * (ventanaMs / 1_000f)

    private fun calcularProporcion(cuadrosPerdidos: Int, fps: Float): Float =
        cuadrosPerdidos / calcularCuadrosEsperados(fps)

    companion object {
        const val VENTANA_MS = 10_000L
        const val UMBRAL_PERDIDA = 0.15f
        const val VENTANAS_CONSECUTIVAS_PARA_ACTUAR = 2
        const val COOLDOWN_MS = 15_000L
        const val GRACIA_INICIAL_MS = 10_000L
        const val FPS_POR_DEFECTO = 30f
    }
}
