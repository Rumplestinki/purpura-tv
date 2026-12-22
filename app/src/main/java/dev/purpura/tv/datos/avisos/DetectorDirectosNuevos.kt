package dev.purpura.tv.datos.avisos

import dev.purpura.tv.datos.modelo.Directo

class DetectorDirectosNuevos(
    private val ventanaHuecoMs: Long = VENTANA_HUECO_MS,
    private val ventanaReaparicionMs: Long = VENTANA_REAPARICION_MS,
) {
    private var ultimoUserId: String? = null
    private var ultimaInstantaneaMs: Long? = null
    private val ultimaVezVistoMs: MutableMap<String, Long> = HashMap()

    fun reiniciar() {
        ultimoUserId = null
        ultimaInstantaneaMs = null
        ultimaVezVistoMs.clear()
    }

    fun procesar(instantanea: InstantaneaSeguidos): AvisoDirecto? {
        val ahora = instantanea.tomadaEnMs
        val esPrimera = ultimoUserId == null || ultimaInstantaneaMs == null
        val cambioUsuario = ultimoUserId != null && ultimoUserId != instantanea.userId
        val huecoExcedido = ultimaInstantaneaMs != null && (ahora - ultimaInstantaneaMs!!) > ventanaHuecoMs

        if (cambioUsuario) {
            ultimaVezVistoMs.clear()
        }

        olvidarAntiguos(ahora)

        ultimoUserId = instantanea.userId
        ultimaInstantaneaMs = ahora

        if (esPrimera || cambioUsuario || huecoExcedido) {
            for (directo in instantanea.enVivo) {
                ultimaVezVistoMs[directo.login.lowercase()] = ahora
            }
            return null
        }

        val vistosAntes = HashSet(ultimaVezVistoMs.keys)
        val nuevosPorLogin = LinkedHashMap<String, Directo>()
        for (directo in instantanea.enVivo) {
            val clave = directo.login.lowercase()
            ultimaVezVistoMs[clave] = ahora
            if (clave !in vistosAntes) {
                val previo = nuevosPorLogin[clave]
                if (previo == null || directo.espectadores > previo.espectadores) {
                    nuevosPorLogin[clave] = directo
                }
            }
        }

        val principal = nuevosPorLogin.values.maxByOrNull { it.espectadores } ?: return null
        return AvisoDirecto(
            directo = principal,
            otros = nuevosPorLogin.size - 1,
        )
    }

    internal fun canalesRecordados(): Int = ultimaVezVistoMs.size

    private fun olvidarAntiguos(ahoraMs: Long) {
        val iterador = ultimaVezVistoMs.entries.iterator()
        while (iterador.hasNext()) {
            val entrada = iterador.next()
            if (ahoraMs - entrada.value > ventanaReaparicionMs) {
                iterador.remove()
            }
        }
    }

    companion object {
        const val VENTANA_HUECO_MS: Long = 10L * 60L * 1000L
        const val VENTANA_REAPARICION_MS: Long = 30L * 60L * 1000L
    }
}
