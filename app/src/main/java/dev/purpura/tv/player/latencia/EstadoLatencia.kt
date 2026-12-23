package dev.purpura.tv.player.latencia

/**
 * Lo que se sabe de un directo mientras se ve cerca del borde. Lo comparten los hilos que cargan las
 * listas, los que bajan segmentos y el de reproducción.
 */
internal class EstadoLatencia {

    /** `true` mientras la última lista se esté reproduciendo cerca del borde. */
    @Volatile
    var cerca: Boolean = false
        private set

    /** Segmentos adelantados que aportó la última lista. */
    @Volatile
    var adelantados: Int = 0
        private set

    private var retrasoNormal = false
    private var urlsAdelantadas: List<String> = emptyList()

    /** Devuelve la lista adaptada o `null` si hay que usar la original tal cual. */
    @Synchronized
    fun interpretar(texto: String): String? {
        // La lista maestra pasa por el mismo sitio y no dice nada del retraso.
        if (!texto.contains(MARCA_SEGMENTO)) return null
        val lista = if (retrasoNormal) {
            null
        } else {
            runCatching { InterpreteListaTwitch.interpretar(texto, sostener = cerca) }.getOrNull()
        }
        if (lista == null) {
            descartar()
            return null
        }
        cerca = true
        adelantados = lista.urlsAdelantadas.size
        // Una URL que ya es de un segmento terminado vuelve a servir para medir la red.
        urlsAdelantadas = (urlsAdelantadas - lista.urlsNormales.toSet() - lista.urlsAdelantadas.toSet() +
            lista.urlsAdelantadas).takeLast(MAX_URLS)
        return lista.texto
    }

    /** La lista adaptada no sirvió: se sigue con la original. */
    @Synchronized
    fun descartar() {
        cerca = false
        adelantados = 0
        urlsAdelantadas = emptyList()
    }

    /** Desde la próxima lista, este directo se reproduce con el retraso de siempre. */
    @Synchronized
    fun volverARetrasoNormal() {
        retrasoNormal = true
    }

    /** Un adelantado se baja al ritmo del directo, no al de la red: no debe contar como medición. */
    @Synchronized
    fun esAdelantada(url: String): Boolean = url in urlsAdelantadas

    private companion object {
        const val MARCA_SEGMENTO = "#EXTINF:"

        /** Dos por lista, con margen para varias calidades y recargas. */
        const val MAX_URLS = 16
    }
}
