package dev.purpura.tv.player.mosaico

import kotlin.math.roundToInt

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
        var indiceVentanaActual: Long,
        var cuadrosEnVentana: Double,
        var fps: Float,
        var ventanasMalasConsecutivas: Int,
    )

    private val estadosPorLogin = mutableMapOf<String, EstadoVentanaPlayer>()
    private var ignorarHastaMs: Long = ahoraInicialMs + graciaInicialMs
    private var origenVentanasMs: Long = ignorarHastaMs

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
        elapsedMs: Long = 0L,
        fps: Float? = null,
        ahoraMs: Long,
    ): ResultadoDetectorTirones {
        if (cuadrosPerdidos <= 0 || ahoraMs < ignorarHastaMs) {
            return ResultadoDetectorTirones.IgnoradoEnGracia
        }

        val fpsValido = fps?.takeIf { it.isFinite() && it > 0f }

        if (elapsedMs <= 0L) {
            return registrarEventoPuntual(
                login = login,
                cuadrosPerdidos = cuadrosPerdidos.toDouble(),
                fpsValido = fpsValido,
                ahoraMs = ahoraMs,
            )
        }

        val inicioIntervalo = ahoraMs - elapsedMs
        val inicioEfectivo = maxOf(inicioIntervalo, ignorarHastaMs)
        val finEfectivo = ahoraMs
        if (finEfectivo <= inicioEfectivo) {
            return ResultadoDetectorTirones.IgnoradoEnGracia
        }

        val indiceInicio = ((inicioEfectivo - origenVentanasMs) / ventanaMs).coerceAtLeast(0L)
        val indiceFin = (((finEfectivo - 1L) - origenVentanasMs) / ventanaMs).coerceAtLeast(indiceInicio)

        val estado = estadosPorLogin.getOrPut(login) {
            EstadoVentanaPlayer(
                indiceVentanaActual = indiceInicio,
                cuadrosEnVentana = 0.0,
                fps = fpsValido ?: FPS_POR_DEFECTO,
                ventanasMalasConsecutivas = 0,
            )
        }
        if (fpsValido != null) {
            estado.fps = fpsValido
        }

        avanzarVentanasHasta(estado, indiceInicio)

        val desdeIndice = maxOf(indiceInicio, estado.indiceVentanaActual)
        var ultimoCuadrosVentana = estado.cuadrosEnVentana
        for (indice in desdeIndice..indiceFin) {
            if (indice > estado.indiceVentanaActual) {
                avanzarVentanasHasta(estado, indice)
            }
            val inicioVentana = origenVentanasMs + indice * ventanaMs
            val finVentana = inicioVentana + ventanaMs
            val solapamientoMs = (minOf(finEfectivo, finVentana) - maxOf(inicioEfectivo, inicioVentana))
                .coerceAtLeast(0L)
            if (solapamientoMs <= 0L) continue

            val cuadrosProporcionales = cuadrosPerdidos.toDouble() *
                (solapamientoMs.toDouble() / elapsedMs.toDouble())
            estado.cuadrosEnVentana += cuadrosProporcionales
            ultimoCuadrosVentana = estado.cuadrosEnVentana

            val cuadrosEsperados = calcularCuadrosEsperados(estado.fps)
            val proporcion = (estado.cuadrosEnVentana / cuadrosEsperados.toDouble()).toFloat()

            if (finEfectivo >= finVentana) {
                if (proporcion > umbralPerdida) {
                    estado.ventanasMalasConsecutivas += 1
                } else {
                    estado.ventanasMalasConsecutivas = 0
                }
                if (estado.ventanasMalasConsecutivas >= ventanasConsecutivasParaActuar) {
                    val resultado = ResultadoDetectorTirones.Degradar(
                        loginOrigen = login,
                        cuadrosEnVentana = estado.cuadrosEnVentana.roundToInt(),
                        cuadrosEsperados = cuadrosEsperados,
                        proporcionPerdida = proporcion,
                    )
                    reiniciarConEspera(ahoraMs, cooldownMs)
                    return resultado
                }
                estado.indiceVentanaActual = indice + 1L
                estado.cuadrosEnVentana = 0.0
            } else if (
                estado.ventanasMalasConsecutivas + 1 >= ventanasConsecutivasParaActuar &&
                proporcion > umbralPerdida
            ) {
                val resultado = ResultadoDetectorTirones.Degradar(
                    loginOrigen = login,
                    cuadrosEnVentana = estado.cuadrosEnVentana.roundToInt(),
                    cuadrosEsperados = cuadrosEsperados,
                    proporcionPerdida = proporcion,
                )
                reiniciarConEspera(ahoraMs, cooldownMs)
                return resultado
            }
        }

        val cuadrosEsperados = calcularCuadrosEsperados(estado.fps)
        val proporcionFinal = (ultimoCuadrosVentana / cuadrosEsperados.toDouble()).toFloat()
        return ResultadoDetectorTirones.Acumulado(
            login = login,
            cuadrosEnVentana = ultimoCuadrosVentana.roundToInt(),
            cuadrosEsperados = cuadrosEsperados,
            proporcionPerdida = proporcionFinal,
            ventanasMalasConsecutivas = estado.ventanasMalasConsecutivas,
        )
    }

    private fun registrarEventoPuntual(
        login: String,
        cuadrosPerdidos: Double,
        fpsValido: Float?,
        ahoraMs: Long,
    ): ResultadoDetectorTirones {
        val indice = ((ahoraMs - origenVentanasMs) / ventanaMs).coerceAtLeast(0L)
        val estado = estadosPorLogin.getOrPut(login) {
            EstadoVentanaPlayer(
                indiceVentanaActual = indice,
                cuadrosEnVentana = 0.0,
                fps = fpsValido ?: FPS_POR_DEFECTO,
                ventanasMalasConsecutivas = 0,
            )
        }
        if (indice < estado.indiceVentanaActual) {
            return ResultadoDetectorTirones.IgnoradoEnGracia
        }

        avanzarVentanasHasta(estado, indice)
        if (fpsValido != null) {
            estado.fps = fpsValido
        }
        estado.cuadrosEnVentana += cuadrosPerdidos

        val cuadrosEsperados = calcularCuadrosEsperados(estado.fps)
        val proporcion = (estado.cuadrosEnVentana / cuadrosEsperados.toDouble()).toFloat()
        if (estado.ventanasMalasConsecutivas + 1 >= ventanasConsecutivasParaActuar &&
            proporcion > umbralPerdida
        ) {
            val resultado = ResultadoDetectorTirones.Degradar(
                loginOrigen = login,
                cuadrosEnVentana = estado.cuadrosEnVentana.roundToInt(),
                cuadrosEsperados = cuadrosEsperados,
                proporcionPerdida = proporcion,
            )
            reiniciarConEspera(ahoraMs, cooldownMs)
            return resultado
        }

        return ResultadoDetectorTirones.Acumulado(
            login = login,
            cuadrosEnVentana = estado.cuadrosEnVentana.roundToInt(),
            cuadrosEsperados = cuadrosEsperados,
            proporcionPerdida = proporcion,
            ventanasMalasConsecutivas = estado.ventanasMalasConsecutivas,
        )
    }

    private fun avanzarVentanasHasta(
        estado: EstadoVentanaPlayer,
        indiceObjetivo: Long,
    ) {
        if (indiceObjetivo <= estado.indiceVentanaActual) return

        val proporcionCerrada = (estado.cuadrosEnVentana / calcularCuadrosEsperados(estado.fps).toDouble()).toFloat()
        if (proporcionCerrada > umbralPerdida) {
            estado.ventanasMalasConsecutivas += 1
        } else {
            estado.ventanasMalasConsecutivas = 0
        }

        val ventanasSaltadas = (indiceObjetivo - estado.indiceVentanaActual) - 1L
        if (ventanasSaltadas > 0L) {
            estado.ventanasMalasConsecutivas = 0
        }

        estado.indiceVentanaActual = indiceObjetivo
        estado.cuadrosEnVentana = 0.0
    }

    private fun reiniciarConEspera(ahoraMs: Long, esperaMs: Long) {
        estadosPorLogin.clear()
        ignorarHastaMs = maxOf(ignorarHastaMs, ahoraMs + esperaMs)
        origenVentanasMs = ignorarHastaMs
    }

    private fun calcularCuadrosEsperados(fps: Float): Float =
        fps * (ventanaMs / 1_000f)

    companion object {
        const val VENTANA_MS = 10_000L
        const val UMBRAL_PERDIDA = 0.15f
        const val VENTANAS_CONSECUTIVAS_PARA_ACTUAR = 2
        const val COOLDOWN_MS = 15_000L
        const val GRACIA_INICIAL_MS = 10_000L
        const val FPS_POR_DEFECTO = 30f
    }
}
