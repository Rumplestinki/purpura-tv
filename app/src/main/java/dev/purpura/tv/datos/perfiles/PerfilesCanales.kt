package dev.purpura.tv.datos.perfiles

import dev.purpura.tv.datos.helix.MAXIMO_HELIX
import dev.purpura.tv.datos.helix.PerfilBreve
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.helix.esIdHelix
import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal fun interface FuentePerfiles {
    suspend fun pedir(accessToken: String, ids: List<String>): ResultadoHelix<Map<String, PerfilBreve>>
}

/**
 * Foto y socio de cada canal, guardados en memoria. Es un adorno de las listas: si Twitch falla o
 * tarda, se sigue sin ellos, sin renovar el token ni cerrar la sesión.
 *
 * Las peticiones corren en [alcance], aparte de quien espera: una lenta no retiene la lista y,
 * cuando llega, sirve para la siguiente carga.
 */
internal class PerfilesCanales(
    private val fuente: FuentePerfiles,
    private val alcance: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val ahoraMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val maximo: Int = MAXIMO_GUARDADOS,
) {
    /** [perfil] es `null` si Twitch contestó sin ese canal; así no se vuelve a pedir en cada carga. */
    private class Guardado(val perfil: PerfilBreve?, val caducaEnMs: Long)

    // Los dos mapas se tocan solo con el candado de `guardados`.
    private val guardados = LinkedHashMap<String, Guardado>(16, 0.75f, true)
    private val enCurso = HashMap<String, Job>()

    /** Pide los que falten, espera como mucho [ESPERA_MAXIMA_MS] y devuelve los que haya, por id. */
    suspend fun obtener(accessToken: String, ids: Collection<String>): Map<String, PerfilBreve> {
        pedirFaltantes(accessToken, ids)
        return synchronized(guardados) {
            ids.mapNotNull { id -> vigente(id)?.perfil?.let { id to it } }.toMap()
        }
    }

    /** Deja en memoria los perfiles de [directos] que falten, sin esperar más de [ESPERA_MAXIMA_MS]. */
    suspend fun preparar(accessToken: String, directos: List<Directo>) =
        pedirFaltantes(accessToken, directos.mapNotNull { it.idCanal })

    /** Pone foto y socio con lo que ya hay en memoria. Nunca hace peticiones. */
    fun completar(directos: List<Directo>): List<Directo> = synchronized(guardados) {
        directos.map { directo ->
            val perfil = directo.idCanal?.let(::vigente)?.perfil ?: return@map directo
            directo.copy(avatarUrl = perfil.avatarUrl, esPartner = perfil.esPartner)
        }
    }

    private suspend fun pedirFaltantes(accessToken: String, ids: Collection<String>) {
        val peticiones = synchronized(guardados) {
            val faltan = ids.filter { esIdHelix(it) && vigente(it) == null }.distinct()
            val (yaPedidos, sinPedir) = faltan.partition { it in enCurso }
            val nuevas = sinPedir.chunked(MAXIMO_HELIX).map { lote ->
                val peticion = alcance.launch(start = CoroutineStart.LAZY) { pedirLote(accessToken, lote) }
                lote.forEach { enCurso[it] = peticion }
                peticion
            }
            yaPedidos.mapNotNull { enCurso[it] }.distinct() + nuevas
        }
        if (peticiones.isEmpty()) return
        peticiones.forEach { it.start() }
        withTimeoutOrNull(ESPERA_MAXIMA_MS) { peticiones.joinAll() }
    }

    private suspend fun pedirLote(accessToken: String, lote: List<String>) {
        try {
            val respuesta = fuente.pedir(accessToken, lote)
            if (respuesta is ResultadoHelix.Ok) guardar(lote, respuesta.datos)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sin foto se ve igual la lista, y la próxima carga lo vuelve a intentar.
        } finally {
            synchronized(guardados) { lote.forEach(enCurso::remove) }
        }
    }

    private fun guardar(lote: List<String>, perfiles: Map<String, PerfilBreve>) = synchronized(guardados) {
        val caducaEnMs = ahoraMs() + CADUCIDAD_MS
        for (id in lote) guardados[id] = Guardado(perfiles[id], caducaEnMs)
        val sobran = guardados.size - maximo
        if (sobran > 0) guardados.keys.take(sobran).forEach(guardados::remove)
    }

    private fun vigente(id: String): Guardado? {
        val guardado = guardados[id] ?: return null
        if (ahoraMs() < guardado.caducaEnMs) return guardado
        guardados.remove(id)
        return null
    }

    companion object {
        const val ESPERA_MAXIMA_MS = 1_500L
        const val CADUCIDAD_MS = 6 * 3_600_000L
        const val MAXIMO_GUARDADOS = 1_000
    }
}
