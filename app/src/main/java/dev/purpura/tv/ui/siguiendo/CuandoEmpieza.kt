package dev.purpura.tv.ui.siguiendo

import dev.purpura.tv.ui.canal.formatearFechaDirecto
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil

/** Cuándo empieza un directo programado, dicho como lo diría una persona. */
sealed interface CuandoEmpieza {
    /** Ya es la hora (o poco falta). */
    data object Ahora : CuandoEmpieza

    /** Falta menos de una hora. */
    data class EnMinutos(val minutos: Int) : CuandoEmpieza

    data class Hoy(val hora: String) : CuandoEmpieza

    data class Manana(val hora: String) : CuandoEmpieza

    /** Dentro de la semana: «viernes», «19:00». */
    data class DiaDeSemana(val dia: String, val hora: String) : CuandoEmpieza

    /** Más lejos de una semana: el texto ya viene escrito (de `formatearFechaDirecto`). */
    data class Fecha(val texto: String) : CuandoEmpieza
}

private const val MINUTOS_POR_HORA = 60
private const val DIAS_CON_NOMBRE = 6L

/**
 * [inicio] visto desde [ahora] en la zona [zona]. Menos de una hora: minutos; después, «hoy»,
 * «mañana», el día de la semana hasta una semana vista y, más lejos, la fecha completa.
 */
fun cuandoEmpieza(
    inicio: Instant,
    ahora: Instant,
    zona: ZoneId,
    idioma: Locale,
    usar24Horas: Boolean,
): CuandoEmpieza {
    val segundos = Duration.between(ahora, inicio).seconds
    if (segundos <= 0L) return CuandoEmpieza.Ahora
    if (segundos < MINUTOS_POR_HORA * 60L) {
        return CuandoEmpieza.EnMinutos(ceil(segundos / 60.0).toInt().coerceIn(1, MINUTOS_POR_HORA))
    }

    val fechaHora = inicio.atZone(zona)
    val hora = fechaHora.format(DateTimeFormatter.ofPattern(if (usar24Horas) "HH:mm" else "h:mm a", idioma))
    val dias = ChronoUnit.DAYS.between(ahora.atZone(zona).toLocalDate(), fechaHora.toLocalDate())
    return when {
        dias <= 0L -> CuandoEmpieza.Hoy(hora)
        dias == 1L -> CuandoEmpieza.Manana(hora)
        dias <= DIAS_CON_NOMBRE ->
            CuandoEmpieza.DiaDeSemana(fechaHora.dayOfWeek.getDisplayName(TextStyle.FULL, idioma), hora)
        else -> CuandoEmpieza.Fecha(
            // «Hoy» y «mañana» no pueden salir aquí: estamos a más de una semana.
            formatearFechaDirecto(inicio, ahora, zona, idioma, usar24Horas, textoHoy = "", textoManana = ""),
        )
    }
}
