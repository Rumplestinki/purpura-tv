package dev.purpura.tv.ui.canal

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Día y hora de un directo en la zona [zona]: «Hoy, 20:00», «Mañana, 18:30» o «sáb 26 dic, 21:00». */
internal fun formatearFechaDirecto(
    inicio: Instant,
    ahora: Instant,
    zona: ZoneId,
    idioma: Locale,
    usar24Horas: Boolean,
    textoHoy: String,
    textoManana: String,
): String {
    val fechaHora = inicio.atZone(zona)
    val fecha = fechaHora.toLocalDate()
    val hoy = ahora.atZone(zona).toLocalDate()
    val dia = when (fecha) {
        hoy -> textoHoy
        hoy.plusDays(1) -> textoManana
        // Según la versión de Android, las abreviaturas llevan punto («sáb.») o no.
        else -> fecha.format(DateTimeFormatter.ofPattern("EEE d MMM", idioma)).replace(".", "")
    }
    val hora = fechaHora.format(DateTimeFormatter.ofPattern(if (usar24Horas) "HH:mm" else "h:mm a", idioma))
    return "$dia, $hora"
}
