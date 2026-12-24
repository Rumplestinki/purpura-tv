package dev.purpura.tv.ui.comun

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.purpura.tv.R
import java.time.Duration
import java.time.Instant

private const val DIAS_POR_MES = 30L
private const val DIAS_POR_ANO = 365L
private const val MESES_MAXIMOS = 11L

internal enum class UnidadHace { AHORA_MISMO, MINUTOS, HORAS, AYER, DIAS, MESES, ANOS }

internal data class TiempoHace(val unidad: UnidadHace, val cantidad: Int = 0)

/**
 * Tiempo pasado en su unidad más grande, sin redondear hacia arriba. Cuenta horas transcurridas, no
 * fechas: «ayer» es entre 24 y 48 horas. Un instante futuro (reloj atrasado) es «ahora mismo».
 */
internal fun calcularHace(instante: Instant, ahora: Instant): TiempoHace {
    val pasado = Duration.between(instante, ahora)
    val dias = pasado.toDays()
    return when {
        pasado.isNegative || pasado.toMinutes() < 1 -> TiempoHace(UnidadHace.AHORA_MISMO)
        pasado.toHours() < 1 -> TiempoHace(UnidadHace.MINUTOS, pasado.toMinutes().toInt())
        dias < 1 -> TiempoHace(UnidadHace.HORAS, pasado.toHours().toInt())
        dias < 2 -> TiempoHace(UnidadHace.AYER)
        dias < DIAS_POR_MES -> TiempoHace(UnidadHace.DIAS, dias.toInt())
        dias < DIAS_POR_ANO ->
            TiempoHace(UnidadHace.MESES, (dias / DIAS_POR_MES).coerceAtMost(MESES_MAXIMOS).toInt())
        else -> TiempoHace(UnidadHace.ANOS, (dias / DIAS_POR_ANO).toInt())
    }
}

/** «hace 2 minutos», «ayer», «hace 13 días»… */
@Composable
fun formatearHace(instante: Instant, ahora: Instant): String {
    val hace = calcularHace(instante, ahora)
    val textos = when (hace.unidad) {
        UnidadHace.AHORA_MISMO -> return stringResource(R.string.hace_ahora_mismo)
        UnidadHace.AYER -> return stringResource(R.string.hace_ayer)
        UnidadHace.MINUTOS -> R.plurals.hace_minutos
        UnidadHace.HORAS -> R.plurals.hace_horas
        UnidadHace.DIAS -> R.plurals.hace_dias
        UnidadHace.MESES -> R.plurals.hace_meses
        UnidadHace.ANOS -> R.plurals.hace_anos
    }
    return pluralStringResource(textos, hace.cantidad, hace.cantidad)
}

/** Para la pastilla de la miniatura: «hace 3 h», «hace 13 d», «ayer», «2 meses». */
@Composable
internal fun formatearHaceCorto(instante: Instant, ahora: Instant): String {
    val hace = calcularHace(instante, ahora)
    return when (hace.unidad) {
        UnidadHace.AHORA_MISMO -> stringResource(R.string.hace_ahora_mismo)
        UnidadHace.AYER -> stringResource(R.string.hace_ayer)
        UnidadHace.MINUTOS -> stringResource(R.string.hace_minutos_corto, hace.cantidad)
        UnidadHace.HORAS -> stringResource(R.string.hace_horas_corto, hace.cantidad)
        UnidadHace.DIAS -> stringResource(R.string.hace_dias_corto, hace.cantidad)
        UnidadHace.MESES -> pluralStringResource(R.plurals.hace_meses_corto, hace.cantidad, hace.cantidad)
        UnidadHace.ANOS -> pluralStringResource(R.plurals.hace_anos_corto, hace.cantidad, hace.cantidad)
    }
}
