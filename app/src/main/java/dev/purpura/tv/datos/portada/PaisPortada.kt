package dev.purpura.tv.datos.portada

import android.icu.util.TimeZone
import java.text.Normalizer
import java.util.Locale

private val CODIGO_PAIS = Regex("[A-Z]{2}")
private val MARCAS = Regex("\\p{Mn}+")
private val SEPARADORES = Regex("[^\\p{L}\\p{N}]+")

/** Códigos que Android da distintos de los que usa Twitch. */
private val IDIOMAS_TWITCH = mapOf("in" to "id", "iw" to "he", "nb" to "no", "nn" to "no", "fil" to "tl")
private const val IDIOMA_POR_DEFECTO = "en"

/**
 * Etiquetas habituales de cada país de habla hispana, ya normalizadas. De los códigos de dos letras
 * solo están los que no se confunden: «ES» suele ser español y «CR», Clash Royale.
 */
private val ETIQUETAS_POR_PAIS: Map<String, Set<String>> = mapOf(
    "AR" to setOf("argentina", "argentino", "argentinos", "arg"),
    "BO" to setOf("bolivia", "boliviano", "boliviana", "bolivianos"),
    "CL" to setOf("chile", "chileno", "chilena", "chilenos", "cl"),
    "CO" to setOf("colombia", "colombiano", "colombiana", "colombianos"),
    "CR" to setOf("costarica", "costarricense", "tico", "tica", "ticos"),
    "CU" to setOf("cuba", "cubano", "cubana", "cubanos"),
    "DO" to setOf("republicadominicana", "dominicana", "dominicano", "dominicanos", "rd"),
    "EC" to setOf("ecuador", "ecuatoriano", "ecuatoriana", "ecuatorianos"),
    "ES" to setOf("espana", "spain", "espanola"),
    "GQ" to setOf("guineaecuatorial", "ecuatoguineano", "ecuatoguineana"),
    "GT" to setOf("guatemala", "guatemalteco", "guatemalteca", "chapin"),
    "HN" to setOf("honduras", "hondureno", "hondurena", "catracho"),
    "MX" to setOf("mexico", "mexicano", "mexicana", "mexicanos", "mexican", "mexa", "mexas", "mx"),
    "NI" to setOf("nicaragua", "nicaraguense", "nica"),
    "PA" to setOf("panama", "panameno", "panamena"),
    "PE" to setOf("peru", "peruano", "peruana", "peruanos"),
    "PR" to setOf("puertorico", "puertorriqueno", "puertorriquena", "boricua"),
    "PY" to setOf("paraguay", "paraguayo", "paraguaya", "paraguayos"),
    "SV" to setOf("elsalvador", "salvadoreno", "salvadorena"),
    "UY" to setOf("uruguay", "uruguayo", "uruguaya", "uruguayos"),
    "VE" to setOf("venezuela", "venezolano", "venezolana", "venezolanos", "vzla"),
)

/** País de la zona horaria del aparato, o `null` si la zona no es de ninguno. */
internal fun regionDeZonaHoraria(): String? = try {
    TimeZone.getRegion(TimeZone.getDefault().id)
} catch (_: IllegalArgumentException) {
    null
}

/** La zona horaria manda; el país del idioma solo sirve si la zona no es de ninguno (UTC da `001`). */
internal fun elegirPais(regionZona: String?, regionIdioma: String?): String? =
    sequenceOf(regionZona, regionIdioma)
        .mapNotNull { it?.trim()?.uppercase(Locale.ROOT) }
        .firstOrNull(CODIGO_PAIS::matches)

/** Vacío si el país no está en la tabla. */
internal fun etiquetasDePais(pais: String?): Set<String> = ETIQUETAS_POR_PAIS[pais].orEmpty()

internal fun idiomaTwitch(locale: Locale): String {
    val idioma = locale.language.lowercase(Locale.ROOT)
    return IDIOMAS_TWITCH[idioma] ?: idioma.ifEmpty { IDIOMA_POR_DEFECTO }
}

/** «México», «MEXICO» y «Mèxico» quedan en `mexico`. */
internal fun normalizarEtiqueta(etiqueta: String): String =
    Normalizer.normalize(etiqueta, Normalizer.Form.NFD)
        .replace(MARCAS, "")
        .replace(SEPARADORES, "")
        .lowercase(Locale.ROOT)
