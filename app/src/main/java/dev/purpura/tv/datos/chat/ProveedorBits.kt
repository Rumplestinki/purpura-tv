package dev.purpura.tv.datos.chat

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.CheermotesHelix
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.ResultadoHelix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Cheermotes del canal (Helix `bits/cheermotes`). Se piden una vez por canal; si fallan,
 * [buscar] devuelve `null` y el texto queda como llegó, hasta el siguiente intento.
 */
open class ProveedorBits(
    private val clienteHelix: ClienteHelix,
    private val estadoSesion: () -> EstadoSesion,
    private val tokenVigente: suspend () -> String?,
    private val renovarToken: suspend (String) -> String? = { tokenVigente() },
    private val dispatcherIo: CoroutineDispatcher = Dispatchers.IO,
) {
    private class Estado(val idCanal: String?, val cargado: Boolean, val cheermotes: CheermotesHelix)

    @Volatile
    private var estado = Estado(idCanal = null, cargado = false, cheermotes = emptyMap())
    private val bloqueo = Any()

    open suspend fun cargarCanal(idCanal: String) {
        val idLimpio = idCanal.trim()
        if (idLimpio.isEmpty()) return

        val yaCargado = synchronized(bloqueo) {
            if (estado.idCanal != idLimpio) {
                estado = Estado(idLimpio, cargado = false, cheermotes = emptyMap())
                false
            } else {
                estado.cargado
            }
        }
        if (yaCargado) return

        val cargados = consultarSeguro(idLimpio) ?: return
        synchronized(bloqueo) {
            if (estado.idCanal == idLimpio) {
                estado = Estado(idLimpio, cargado = true, cheermotes = cargados)
            }
        }
    }

    open fun limpiarCanal() {
        synchronized(bloqueo) {
            estado = Estado(idCanal = null, cargado = false, cheermotes = emptyMap())
        }
    }

    /** `Cheer200` → el nivel de 100 con la cantidad 200; `null` si no es un cheer conocido. */
    open fun buscar(palabra: String): Segmento.Bits? {
        val (prefijo, cantidad) = separarCheer(palabra) ?: return null
        val niveles = estado.cheermotes[prefijo.lowercase(Locale.ROOT)] ?: return null
        val nivel = niveles.lastOrNull { it.minBits <= cantidad } ?: return null
        return Segmento.Bits(cantidad = cantidad, url = nivel.url, color = nivel.color)
    }

    private suspend fun consultarSeguro(idCanal: String): CheermotesHelix? =
        withContext(dispatcherIo) {
            try {
                if (estadoSesion() !is EstadoSesion.Conectado) return@withContext null
                val tokenInicial = tokenVigente()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@withContext null

                val resultado = when (val primero = clienteHelix.cheermotes(tokenInicial, idCanal)) {
                    ResultadoHelix.NoAutorizado -> {
                        val tokenNuevo = renovarToken(tokenInicial)?.trim()?.takeIf { it.isNotEmpty() }
                            ?: return@withContext null
                        clienteHelix.cheermotes(tokenNuevo, idCanal)
                    }
                    else -> primero
                }

                when (resultado) {
                    is ResultadoHelix.Ok -> resultado.datos.takeIf { it.isNotEmpty() }
                    ResultadoHelix.NoAutorizado,
                    is ResultadoHelix.LimiteExcedido,
                    is ResultadoHelix.Error,
                    -> null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }

    companion object {
        private const val MAX_DIGITOS = 9

        /** Separa `prefijo+número` (letras seguidas de dígitos); `null` si la palabra no tiene esa forma. */
        internal fun separarCheer(palabra: String): Pair<String, Int>? {
            val inicioDigitos = palabra.indexOfFirst { it in '0'..'9' }
            if (inicioDigitos <= 0) return null
            val prefijo = palabra.substring(0, inicioDigitos)
            val digitos = palabra.substring(inicioDigitos)
            if (!prefijo.all { it in 'a'..'z' || it in 'A'..'Z' }) return null
            if (digitos.length > MAX_DIGITOS || !digitos.all { it in '0'..'9' }) return null
            val cantidad = digitos.toInt()
            return if (cantidad > 0) prefijo to cantidad else null
        }
    }
}
