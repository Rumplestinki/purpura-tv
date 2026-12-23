package dev.purpura.tv.player.latencia

import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Lista de un directo lista para reproducirse cerca del borde.
 *
 * @property texto lista en HLS estándar, con los segmentos adelantados ya como segmentos normales.
 * @property urlsNormales segmentos terminados.
 * @property urlsAdelantadas segmentos que Twitch aún está generando.
 */
internal data class ListaCercana(
    val texto: String,
    val urlsNormales: List<String>,
    val urlsAdelantadas: List<String>,
)

/**
 * Convierte los `#EXT-X-TWITCH-PREFETCH` de Twitch en algo que Media3 entiende.
 *
 * Medido el 2026-12-23 en 30 directos: siempre llegan 2 adelantados, que después aparecen en la misma
 * posición de la lista y con el mismo contenido (a veces con otra URL firmada). Todas las listas
 * declaran `TARGETDURATION:6` aunque los segmentos duren 2 s: con ese valor Media3 se colocaría a
 * 18 s y solo recargaría cada 6 s, así que también se ajusta.
 *
 * Es una función pura: ante cualquier duda devuelve `null` y se usa la lista original sin tocar.
 */
internal object InterpreteListaTwitch {

    /** Distancia mínima al último segmento terminado: el colchón ante baches de wifi. */
    const val MARGEN_MINIMO_S = 6.0

    /** Con segmentos largos el margen crece para cubrir al menos estos segmentos. */
    private const val SEGMENTOS_MINIMOS_MARGEN = 2

    /** Cada cuánto se recarga la lista como mucho, en segundos enteros. */
    private const val RECARGA_MINIMA_S = 3

    /** Deja el arranque justo dentro del segmento elegido pese a los redondeos. */
    private const val HOLGURA_ARRANQUE_S = 0.05

    private const val TOLERANCIA_MARGEN_S = 0.2
    private const val SEGMENTOS_MINIMOS_LISTA = 3
    private const val DURACION_MAXIMA_S = 10.0

    private const val CABECERA = "#EXTM3U"
    private const val DURACION = "#EXTINF:"
    private const val OBJETIVO = "#EXT-X-TARGETDURATION:"
    private const val SECUENCIA = "#EXT-X-MEDIA-SEQUENCE:"
    private const val ADELANTADO = "#EXT-X-TWITCH-PREFETCH:"
    private const val TITULO_DIRECTO = "live"

    private val DISCONTINUIDADES = listOf("#EXT-X-DISCONTINUITY", "#EXT-X-TWITCH-PREFETCH-DISCONTINUITY")

    /** Etiquetas que Twitch no usa en estas listas: si aparecen, no se toca nada. */
    private val ETIQUETAS_RARAS = listOf(
        "#EXT-X-ENDLIST",
        "#EXT-X-SERVER-CONTROL",
        "#EXT-X-PART",
        "#EXT-X-PRELOAD-HINT",
        "#EXT-X-SKIP",
        "#EXT-X-BYTERANGE",
        "#EXT-X-GAP",
        "#EXT-X-PLAYLIST-TYPE",
        "#EXT-X-START",
    )

    /**
     * @param sostener `true` si el directo ya se estaba viendo cerca del borde. En ese caso, una lista
     * sin adelantados o con anuncio conserva el retraso y la recarga rápida, pero sin adelantar nada:
     * si no, el reproductor seguiría cerca del borde recargando cada 6 s y se cortaría.
     */
    fun interpretar(texto: String, sostener: Boolean): ListaCercana? {
        val lectura = leer(texto) ?: return null
        val adelantar = lectura.adelantadas.isNotEmpty() && !lectura.tieneAnuncioODiscontinuidad
        if (!adelantar && !sostener) return null

        val adelantadas = if (adelantar) lectura.adelantadas else emptyList()
        val duracionMedia = lectura.duraciones.average()
        val distanciaAlFinal = margen(lectura.duraciones) + adelantadas.size * duracionMedia
        val recarga = min(lectura.objetivo, max(RECARGA_MINIMA_S, duracionMedia.roundToInt()))

        val salida = lectura.lineas.flatMap { linea ->
            when {
                linea.startsWith(OBJETIVO) -> listOf(
                    "$OBJETIVO$recarga",
                    "#EXT-X-SERVER-CONTROL:HOLD-BACK=${segundos(distanciaAlFinal - HOLGURA_ARRANQUE_S)}",
                )

                linea.startsWith(ADELANTADO) && adelantar -> listOf(
                    "$DURACION${segundos(duracionMedia)},$TITULO_DIRECTO",
                    linea.removePrefix(ADELANTADO),
                )

                else -> listOf(linea)
            }
        }
        return ListaCercana(
            texto = salida.joinToString(separator = "\n", postfix = "\n"),
            urlsNormales = lectura.urls,
            urlsAdelantadas = adelantadas,
        )
    }

    private class Lectura(
        val lineas: List<String>,
        val objetivo: Int,
        val duraciones: List<Double>,
        val urls: List<String>,
        val adelantadas: List<String>,
        val tieneAnuncioODiscontinuidad: Boolean,
    )

    private fun leer(texto: String): Lectura? {
        // Twitch siempre cierra la lista con un salto de línea: sin él, llegó cortada.
        if (!texto.endsWith("\n")) return null
        val lineas = texto.lines().map(String::trim).filter(String::isNotEmpty)
        if (lineas.firstOrNull() != CABECERA) return null
        if (lineas.any { linea -> ETIQUETAS_RARAS.any(linea::startsWith) }) return null
        if (lineas.count { it.startsWith(SECUENCIA) } != 1) return null
        val objetivo = lineas.singleOrNull { it.startsWith(OBJETIVO) }
            ?.removePrefix(OBJETIVO)?.toIntOrNull()?.takeIf { it > 0 } ?: return null

        val infos = lineas.filter { it.startsWith(DURACION) }.map { it.removePrefix(DURACION) }
        val duraciones = infos.map { it.substringBefore(',').toDoubleOrNull() ?: return null }
        val urls = lineas.filterNot { it.startsWith("#") }
        val adelantadas = lineas.filter { it.startsWith(ADELANTADO) }.map { it.removePrefix(ADELANTADO) }
        if (urls.size < SEGMENTOS_MINIMOS_LISTA || urls.size != duraciones.size) return null
        if (duraciones.any { it <= 0.0 || it > DURACION_MAXIMA_S }) return null
        if (!adelantadas.all { it.startsWith("https://") }) return null
        if (hayAlgoTrasLosAdelantados(lineas)) return null

        val anuncio = infos.any { !it.substringAfter(',', "").startsWith(TITULO_DIRECTO) } ||
            lineas.any { it.startsWith("#EXT-X-DATERANGE:") && it.contains("stitched-ad") }
        return Lectura(
            lineas = lineas,
            objetivo = objetivo,
            duraciones = duraciones,
            urls = urls,
            adelantadas = adelantadas,
            tieneAnuncioODiscontinuidad = anuncio || lineas.any { it in DISCONTINUIDADES },
        )
    }

    /** Un segmento normal después de uno adelantado cambiaría la numeración de los segmentos. */
    private fun hayAlgoTrasLosAdelantados(lineas: List<String>): Boolean {
        val primero = lineas.indexOfFirst { it.startsWith(ADELANTADO) }
        return primero >= 0 && lineas.drop(primero).any { !it.startsWith("#") || it.startsWith(DURACION) }
    }

    /** Suma segmentos enteros desde el final, para que el arranque caiga justo al inicio de uno. */
    private fun margen(duraciones: List<Double>): Double {
        val acumuladas = duraciones.asReversed().runningReduce { suma, duracion -> suma + duracion }
        return acumuladas
            .drop(SEGMENTOS_MINIMOS_MARGEN - 1)
            .firstOrNull { it >= MARGEN_MINIMO_S - TOLERANCIA_MARGEN_S }
            ?: acumuladas.last()
    }

    private fun segundos(valor: Double): String = String.format(Locale.ROOT, "%.3f", valor)
}
