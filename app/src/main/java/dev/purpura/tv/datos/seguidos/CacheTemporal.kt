package dev.purpura.tv.datos.seguidos

/** Caché en memoria con caducidad y tamaño máximo; al llenarse sale lo menos usado. */
internal class CacheTemporal<K : Any, V : Any>(
    private val duracionMs: Long,
    private val maximo: Int,
    private val ahoraMs: () -> Long,
) {
    private class Guardado<V>(val valor: V, val caducaEnMs: Long)

    private val mapa = object : LinkedHashMap<K, Guardado<V>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Guardado<V>>?): Boolean =
            size > maximo
    }

    fun obtener(clave: K): V? = synchronized(mapa) {
        val guardado = mapa[clave] ?: return null
        if (ahoraMs() < guardado.caducaEnMs) return guardado.valor
        mapa.remove(clave)
        null
    }

    fun guardar(clave: K, valor: V) {
        synchronized(mapa) { mapa[clave] = Guardado(valor, ahoraMs() + duracionMs) }
    }

    fun vaciar() {
        synchronized(mapa) { mapa.clear() }
    }
}
