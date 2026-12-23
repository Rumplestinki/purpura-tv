package dev.purpura.tv.datos.chat

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.ResultadoHelix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class InsigniasChat(
    val urls: Map<String, String> = emptyMap(),
)

open class ProveedorInsignias(
    private val clienteHelix: ClienteHelix,
    private val estadoSesion: () -> EstadoSesion,
    private val tokenVigente: suspend () -> String?,
    private val renovarToken: suspend (String) -> String? = { tokenVigente() },
    private val dispatcherIo: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _insignias = MutableStateFlow(InsigniasChat())
    open val insignias: StateFlow<InsigniasChat> = _insignias.asStateFlow()

    private val bloqueo = Any()
    private val mutexGlobales = Mutex()

    private var globalesCargadas = false
    private var globales: Map<String, String> = emptyMap()
    private var idCanalActual: String? = null
    private var canalCargado = false
    private var canal: Map<String, String> = emptyMap()

    private sealed interface Consulta {
        data class Cargadas(val urls: Map<String, String>) : Consulta
        data object FalloPasajero : Consulta
        data object SinDatos : Consulta
    }

    /** Devuelve `true` si hubo un fallo pasajero y merece la pena repetir. */
    open suspend fun cargarGlobales(): Boolean {
        if (synchronized(bloqueo) { globalesCargadas }) return false
        return mutexGlobales.withLock {
            if (synchronized(bloqueo) { globalesCargadas }) return@withLock false
            val consulta = consultarSeguro { token -> clienteHelix.insigniasGlobales(token) }
            if (consulta is Consulta.Cargadas) {
                synchronized(bloqueo) {
                    globales = consulta.urls
                    globalesCargadas = true
                    publicarLocked()
                }
            }
            consulta is Consulta.FalloPasajero
        }
    }

    /** Devuelve `true` si hubo un fallo pasajero y merece la pena repetir. */
    open suspend fun cargarCanal(idCanal: String): Boolean {
        val idLimpio = idCanal.trim()
        if (idLimpio.isEmpty()) return false

        val yaCargado = synchronized(bloqueo) {
            if (idCanalActual != idLimpio) {
                idCanalActual = idLimpio
                canalCargado = false
                canal = emptyMap()
                publicarLocked()
                false
            } else {
                canalCargado
            }
        }
        if (yaCargado) return false

        val consulta = consultarSeguro { token -> clienteHelix.insigniasCanal(token, idLimpio) }
        if (consulta is Consulta.Cargadas) {
            synchronized(bloqueo) {
                if (idCanalActual == idLimpio) {
                    canal = consulta.urls
                    canalCargado = true
                    publicarLocked()
                }
            }
        }
        return consulta is Consulta.FalloPasajero
    }

    open fun limpiarCanal() {
        synchronized(bloqueo) {
            if (idCanalActual == null && canal.isEmpty() && !canalCargado) return
            idCanalActual = null
            canalCargado = false
            canal = emptyMap()
            publicarLocked()
        }
    }

    private suspend fun consultarSeguro(
        consulta: suspend (String) -> ResultadoHelix<Map<String, String>>,
    ): Consulta = withContext(dispatcherIo) {
        try {
            when (estadoSesion()) {
                is EstadoSesion.Conectado -> Unit
                // Hay sesión guardada, pero todavía no se puede usar.
                EstadoSesion.Restaurando,
                EstadoSesion.SinConexion,
                -> return@withContext Consulta.FalloPasajero
                else -> return@withContext Consulta.SinDatos
            }
            val tokenInicial = tokenVigente()?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@withContext Consulta.FalloPasajero

            val resultado = when (val primero = consulta(tokenInicial)) {
                ResultadoHelix.NoAutorizado -> {
                    val tokenNuevo = renovarToken(tokenInicial)?.trim()?.takeIf { it.isNotEmpty() }
                        ?: return@withContext Consulta.FalloPasajero
                    consulta(tokenNuevo)
                }
                else -> primero
            }

            when (resultado) {
                is ResultadoHelix.Ok -> Consulta.Cargadas(filtrarUrlsSeguras(resultado.datos))
                ResultadoHelix.NoAutorizado -> Consulta.SinDatos
                is ResultadoHelix.LimiteExcedido,
                is ResultadoHelix.Error,
                -> Consulta.FalloPasajero
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Consulta.FalloPasajero
        }
    }

    private fun publicarLocked() {
        val combinadas = when {
            canal.isEmpty() -> globales
            globales.isEmpty() -> canal
            else -> LinkedHashMap<String, String>(globales.size + canal.size).apply {
                putAll(globales)
                putAll(canal)
            }
        }
        _insignias.value = InsigniasChat(combinadas)
    }

    companion object {
        private const val HOST_TWITCH_CDN = "static-cdn.jtvnw.net"

        internal fun esUrlInsigniaValida(url: String): Boolean {
            val limpia = url.trim()
            if (limpia.isEmpty()) return false
            val parsed = limpia.toHttpUrlOrNull() ?: return false
            return parsed.scheme == "https" &&
                parsed.host.equals(HOST_TWITCH_CDN, ignoreCase = true) &&
                parsed.username.isEmpty() &&
                parsed.password.isEmpty()
        }

        internal fun filtrarUrlsSeguras(mapa: Map<String, String>): Map<String, String> {
            if (mapa.isEmpty()) return emptyMap()
            val seguro = LinkedHashMap<String, String>(mapa.size)
            for ((clave, url) in mapa) {
                val claveLimpia = clave.trim()
                val urlLimpia = url.trim()
                if (claveLimpia.isNotEmpty() && esUrlInsigniaValida(urlLimpia)) {
                    seguro[claveLimpia] = urlLimpia
                }
            }
            return seguro
        }
    }
}
