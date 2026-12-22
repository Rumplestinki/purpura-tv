package dev.purpura.tv.ui.mosaico

import dev.purpura.tv.player.mosaico.PosicionSecundarios
import kotlin.math.roundToInt

internal const val RELACION_VIDEO_16_9 = 16f / 9f
internal const val FRACCION_ANCHO_SECUNDARIOS = 0.30f
internal const val FRACCION_ALTO_SECUNDARIOS = 0.28f

data class RectanguloMosaico(
    val x: Int,
    val y: Int,
    val ancho: Int,
    val alto: Int,
) {
    val derecha: Int
        get() = x + ancho

    val abajo: Int
        get() = y + alto
}

data class DisposicionMosaico(
    val principal: RectanguloMosaico,
    val secundarios: List<RectanguloMosaico>,
)

fun calcularDisposicionMosaico(
    anchoTotal: Int,
    altoTotal: Int,
    espaciado: Int,
    cantidadSecundarios: Int,
    posicion: PosicionSecundarios,
): DisposicionMosaico {
    val anchoSeguro = anchoTotal.coerceAtLeast(0)
    val altoSeguro = altoTotal.coerceAtLeast(0)
    val separacion = espaciado.coerceAtLeast(0)
    val cantidad = cantidadSecundarios.coerceAtLeast(0)

    if (cantidad == 0) {
        return DisposicionMosaico(
            principal = ajustar16a9Centrado(0, 0, anchoSeguro, altoSeguro),
            secundarios = emptyList(),
        )
    }

    return when (posicion) {
        PosicionSecundarios.Derecha,
        PosicionSecundarios.Izquierda,
        -> calcularDisposicionLateral(
            anchoTotal = anchoSeguro,
            altoTotal = altoSeguro,
            espaciado = separacion,
            cantidadSecundarios = cantidad,
            secundariosALaIzquierda = posicion == PosicionSecundarios.Izquierda,
        )

        PosicionSecundarios.Abajo,
        PosicionSecundarios.Arriba,
        -> calcularDisposicionVertical(
            anchoTotal = anchoSeguro,
            altoTotal = altoSeguro,
            espaciado = separacion,
            cantidadSecundarios = cantidad,
            secundariosArriba = posicion == PosicionSecundarios.Arriba,
        )
    }
}

private fun calcularDisposicionLateral(
    anchoTotal: Int,
    altoTotal: Int,
    espaciado: Int,
    cantidadSecundarios: Int,
    secundariosALaIzquierda: Boolean,
): DisposicionMosaico {
    val anchoUtil = (anchoTotal - espaciado).coerceAtLeast(0)
    val anchoZonaSecundarios = (anchoUtil * FRACCION_ANCHO_SECUNDARIOS).roundToInt()
    val anchoZonaPrincipal = (anchoUtil - anchoZonaSecundarios).coerceAtLeast(0)

    val xZonaSecundarios: Int
    val xZonaPrincipal: Int
    if (secundariosALaIzquierda) {
        xZonaSecundarios = 0
        xZonaPrincipal = anchoZonaSecundarios + espaciado
    } else {
        xZonaPrincipal = 0
        xZonaSecundarios = anchoZonaPrincipal + espaciado
    }

    val principal = ajustar16a9Centrado(
        areaX = xZonaPrincipal,
        areaY = 0,
        areaAncho = anchoZonaPrincipal,
        areaAlto = altoTotal,
    )

    val altoMaximoCelda = ((altoTotal - espaciado * (cantidadSecundarios - 1)).coerceAtLeast(0)) /
        cantidadSecundarios
    val (anchoSec, altoSec) = dimensiones16a9(anchoZonaSecundarios, altoMaximoCelda)
    val altoGrupo = altoSec * cantidadSecundarios + espaciado * (cantidadSecundarios - 1)
    val yInicio = (altoTotal - altoGrupo) / 2
    val xSec = xZonaSecundarios + (anchoZonaSecundarios - anchoSec) / 2

    val secundarios = List(cantidadSecundarios) { indice ->
        RectanguloMosaico(
            x = xSec,
            y = yInicio + indice * (altoSec + espaciado),
            ancho = anchoSec,
            alto = altoSec,
        )
    }

    return DisposicionMosaico(
        principal = principal,
        secundarios = secundarios,
    )
}

private fun calcularDisposicionVertical(
    anchoTotal: Int,
    altoTotal: Int,
    espaciado: Int,
    cantidadSecundarios: Int,
    secundariosArriba: Boolean,
): DisposicionMosaico {
    val altoUtil = (altoTotal - espaciado).coerceAtLeast(0)
    val altoZonaSecundarios = (altoUtil * FRACCION_ALTO_SECUNDARIOS).roundToInt()
    val altoZonaPrincipal = (altoUtil - altoZonaSecundarios).coerceAtLeast(0)

    val yZonaSecundarios: Int
    val yZonaPrincipal: Int
    if (secundariosArriba) {
        yZonaSecundarios = 0
        yZonaPrincipal = altoZonaSecundarios + espaciado
    } else {
        yZonaPrincipal = 0
        yZonaSecundarios = altoZonaPrincipal + espaciado
    }

    val principal = ajustar16a9Centrado(
        areaX = 0,
        areaY = yZonaPrincipal,
        areaAncho = anchoTotal,
        areaAlto = altoZonaPrincipal,
    )

    val anchoMaximoCelda = ((anchoTotal - espaciado * (cantidadSecundarios - 1)).coerceAtLeast(0)) /
        cantidadSecundarios
    val (anchoSec, altoSec) = dimensiones16a9(anchoMaximoCelda, altoZonaSecundarios)
    val anchoGrupo = anchoSec * cantidadSecundarios + espaciado * (cantidadSecundarios - 1)
    val xInicio = (anchoTotal - anchoGrupo) / 2
    val ySec = yZonaSecundarios + (altoZonaSecundarios - altoSec) / 2

    val secundarios = List(cantidadSecundarios) { indice ->
        RectanguloMosaico(
            x = xInicio + indice * (anchoSec + espaciado),
            y = ySec,
            ancho = anchoSec,
            alto = altoSec,
        )
    }

    return DisposicionMosaico(
        principal = principal,
        secundarios = secundarios,
    )
}

private fun ajustar16a9Centrado(
    areaX: Int,
    areaY: Int,
    areaAncho: Int,
    areaAlto: Int,
): RectanguloMosaico {
    val (ancho, alto) = dimensiones16a9(areaAncho, areaAlto)
    return RectanguloMosaico(
        x = areaX + (areaAncho - ancho) / 2,
        y = areaY + (areaAlto - alto) / 2,
        ancho = ancho,
        alto = alto,
    )
}

private fun dimensiones16a9(
    maxAncho: Int,
    maxAlto: Int,
): Pair<Int, Int> {
    if (maxAncho <= 0 || maxAlto <= 0) return 0 to 0
    return if (maxAncho.toLong() * 9L > maxAlto.toLong() * 16L) {
        val alto = maxAlto
        val ancho = (alto * RELACION_VIDEO_16_9).roundToInt().coerceIn(1, maxAncho)
        ancho to alto
    } else {
        val ancho = maxAncho
        val alto = (ancho / RELACION_VIDEO_16_9).roundToInt().coerceIn(1, maxAlto)
        ancho to alto
    }
}
