package dev.purpura.tv.player.latencia

import java.util.Locale

/** Listas inventadas con la misma forma que las de Twitch. */
internal object ListasDePrueba {

    fun url(numero: Int) = "https://ejemplo.invalid/segmento-$numero.ts"

    fun lista(
        primero: Int = 100,
        segmentos: Int = 14,
        duracion: Double = 2.0,
        adelantados: Int = 2,
        objetivo: Int = 6,
        titulo: (Int) -> String = { "live" },
        antesDe: (Int) -> String? = { null },
        etiquetaExtra: String? = null,
    ): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#EXT-X-VERSION:3")
        appendLine("#EXT-X-TARGETDURATION:$objetivo")
        appendLine("#EXT-X-MEDIA-SEQUENCE:$primero")
        appendLine("#EXT-X-TWITCH-LIVE-SEQUENCE:$primero")
        appendLine("#EXT-X-DATERANGE:ID=\"a\",CLASS=\"twitch-session\",END-ON-NEXT=YES")
        etiquetaExtra?.let(::appendLine)
        for (numero in primero until primero + segmentos) {
            antesDe(numero)?.let(::appendLine)
            appendLine("#EXT-X-PROGRAM-DATE-TIME:2026-12-23T15:00:00.000Z")
            appendLine("#EXTINF:${String.format(Locale.ROOT, "%.3f", duracion)},${titulo(numero)}")
            appendLine(url(numero))
        }
        for (numero in primero + segmentos until primero + segmentos + adelantados) {
            antesDe(numero)?.let(::appendLine)
            appendLine("#EXT-X-TWITCH-PREFETCH:${url(numero)}")
        }
    }

    fun urls(texto: String): List<String> =
        texto.lines().filter { it.isNotEmpty() && !it.startsWith("#") }

    fun valor(texto: String, etiqueta: String): String? =
        texto.lines().firstOrNull { it.startsWith(etiqueta) }?.removePrefix(etiqueta)
}
