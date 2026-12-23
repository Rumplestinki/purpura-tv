package dev.purpura.tv.player

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Hasta aquí (tiempo pulsado) se avanza a [VELOCIDAD_LENTA_MS_POR_S]. */
internal const val FIN_TRAMO_LENTO_MS = 1_500L

/** Hasta aquí se avanza a [VELOCIDAD_MEDIA_MS_POR_S]; después, a [VELOCIDAD_RAPIDA_MS_POR_S]. */
internal const val FIN_TRAMO_MEDIO_MS = 4_000L

/** Milisegundos de video que se recorren por cada segundo con la flecha pulsada. */
internal const val VELOCIDAD_LENTA_MS_POR_S = 60_000L
internal const val VELOCIDAD_MEDIA_MS_POR_S = 300_000L
internal const val VELOCIDAD_RAPIDA_MS_POR_S = 1_200_000L

/** Nunca menos de esto por segundo, para que un clip corto no se acabe de golpe. */
internal const val VELOCIDAD_MINIMA_MS_POR_S = 10_000L

/** La duración entera se recorre, como pronto, en estos segundos. */
internal const val SEGUNDOS_MINIMOS_DURACION_ENTERA = 15L

/** Al mantener la flecha no se llega a los últimos milisegundos del video. */
internal const val MARGEN_FINAL_MANTENIDO_MS = 5_000L

/** Sin eventos de la tecla durante este tiempo se da por soltada. */
internal const val CADUCIDAD_TECLA_MS = 2_000L

internal const val SENTIDO_ADELANTE = 1
internal const val SENTIDO_ATRAS = -1

/** Velocidad (ms de video por segundo) de un tramo, con el tope que impone la duración. */
internal fun limitarVelocidadMantenida(velocidadMsPorS: Long, duracionMs: Long): Long {
    val topeDuracion = if (duracionMs > 0L) {
        duracionMs / SEGUNDOS_MINIMOS_DURACION_ENTERA
    } else {
        VELOCIDAD_MINIMA_MS_POR_S
    }
    return minOf(velocidadMsPorS, topeDuracion).coerceAtLeast(VELOCIDAD_MINIMA_MS_POR_S)
}

/** Cuánto video se ha recorrido tras [tiempoPulsadoMs] con la flecha mantenida (sin márgenes). */
internal fun desplazamientoMantenidoMs(tiempoPulsadoMs: Long, duracionMs: Long): Long {
    val tramos = listOf(
        FIN_TRAMO_LENTO_MS to VELOCIDAD_LENTA_MS_POR_S,
        FIN_TRAMO_MEDIO_MS to VELOCIDAD_MEDIA_MS_POR_S,
        Long.MAX_VALUE to VELOCIDAD_RAPIDA_MS_POR_S,
    )
    var acumuladoMs = 0L
    var inicioTramoMs = 0L
    for ((finTramoMs, velocidad) in tramos) {
        if (tiempoPulsadoMs <= inicioTramoMs) break
        val duracionTramoMs = minOf(tiempoPulsadoMs, finTramoMs) - inicioTramoMs
        acumuladoMs += limitarVelocidadMantenida(velocidad, duracionMs) * duracionTramoMs / 1_000L
        inicioTramoMs = finTramoMs
    }
    return acumuladoMs
}

/**
 * Posición que enseña la barra tras [tiempoPulsadoMs] con la flecha mantenida desde [baseMs].
 * Siempre al menos un salto normal; un toque suelto se queda en ese salto de 10 s (hasta el
 * final si hace falta) y solo al mantener rige el margen de [MARGEN_FINAL_MANTENIDO_MS].
 * Con duración desconocida (<= 0) no hay límite por arriba.
 */
internal fun calcularPosicionMantenida(
    baseMs: Long,
    sentido: Int,
    tiempoPulsadoMs: Long,
    duracionMs: Long,
): Long {
    val base = baseMs.coerceAtLeast(0L)
    val desplazamiento = maxOf(SALTO_TIEMPO_MS, desplazamientoMantenidoMs(tiempoPulsadoMs, duracionMs))
    if (sentido == SENTIDO_ATRAS) return (base - desplazamiento).coerceAtLeast(0L)
    val objetivo = base + desplazamiento
    if (duracionMs <= 0L) return objetivo
    val saltoSuelto = minOf(base + SALTO_TIEMPO_MS, duracionMs)
    val tope = maxOf(duracionMs - MARGEN_FINAL_MANTENIDO_MS, saltoSuelto)
    return minOf(objetivo, tope)
}

/**
 * Flecha izquierda o derecha mantenida sobre una grabación: la barra se mueve enseguida y cada
 * vez más rápido, pero el video salta una sola vez, al soltar ([alConfirmar]). Un toque suelto
 * es el mismo caso con un salto de 10 s. El reloj entra por parámetro para probarlo sin Android.
 *
 * Si la tecla no se suelta de forma normal: la pérdida de foco, [caducado] sin eventos y
 * [confirmarSiActivo] saltan a la posición mostrada; [cancelar] (Atrás, salir de la pantalla)
 * no salta.
 */
internal class SaltoMantenido(
    private val leerPosicionMs: () -> Long,
    private val alConfirmar: (Long) -> Unit,
    private val ahoraMs: () -> Long = SystemClock::elapsedRealtime,
) {
    /** Posición que enseña la barra mientras la flecha está pulsada; null si no lo está. */
    var posicionVista: Long? by mutableStateOf(null)
        private set

    val activo: Boolean
        get() = posicionVista != null

    private var sentido = SENTIDO_ADELANTE
    private var baseMs = 0L
    private var duracionMs = 0L
    private var inicioMs = 0L
    private var ultimoEventoMs = 0L

    /** Flecha pulsada o repetida. Se consume siempre: la otra flecha, mientras tanto, no hace nada. */
    fun alBajar(sentidoTecla: Int, duracionActualMs: Long) {
        if (!activo) {
            sentido = sentidoTecla
            baseMs = leerPosicionMs()
            duracionMs = duracionActualMs
            inicioMs = ahoraMs()
            ultimoEventoMs = inicioMs
            posicionVista = calcularPosicion()
        } else if (sentidoTecla == sentido) {
            ultimoEventoMs = ahoraMs()
        }
    }

    /** Flecha soltada: salta una sola vez. @return si la tecla era la de este salto. */
    fun alSoltar(sentidoTecla: Int): Boolean {
        if (!activo || sentidoTecla != sentido) return false
        confirmarSiActivo()
        return true
    }

    /** Un cuadro de pantalla: mueve la barra o, si la tecla caducó, salta. */
    fun refrescar() {
        if (!activo) return
        if (caducado()) {
            confirmarSiActivo()
        } else {
            posicionVista = calcularPosicion()
        }
    }

    fun caducado(): Boolean = activo && ahoraMs() - ultimoEventoMs > CADUCIDAD_TECLA_MS

    fun confirmarSiActivo() {
        if (!activo) return
        val destino = calcularPosicion()
        posicionVista = null
        alConfirmar(destino)
    }

    fun cancelar() {
        posicionVista = null
    }

    private fun calcularPosicion(): Long =
        calcularPosicionMantenida(baseMs, sentido, ahoraMs() - inicioMs, duracionMs)
}
