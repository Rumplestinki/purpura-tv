package dev.purpura.tv.datos.auth

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.json.Json
import java.util.Base64

/**
 * Tokens cifrados en preferencias. Tras la primera lectura se sirven de una copia en memoria, y
 * un fallo pasajero del Keystore nunca borra lo guardado.
 */
class AlmacenTokensKeystore internal constructor(
    private val preferencias: SharedPreferences,
    private val cifrador: CifradorTokens,
    private val pausar: (Long) -> Unit = { Thread.sleep(it) },
) : AlmacenTokens {

    constructor(context: Context) : this(
        preferencias = context.applicationContext.getSharedPreferences(
            NOMBRE_PREFERENCIAS,
            Context.MODE_PRIVATE,
        ),
        cifrador = CifradorKeystore(),
    )

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val bloqueo = Any()

    // Bajo bloqueo. Nunca se escribe en registros.
    private var enMemoria: Tokens? = null
    private var faltaEscribir = false

    override fun guardar(tokens: Tokens): Boolean = synchronized(bloqueo) {
        enMemoria = tokens
        escribir(tokens).also { faltaEscribir = !it }
    }

    private fun escribir(tokens: Tokens): Boolean {
        val textoPlano = json.encodeToString(Tokens.serializer(), tokens).toByteArray(Charsets.UTF_8)
        val cifrado = try {
            cifrarConReintentos(textoPlano)
        } catch (_: Exception) {
            return false
        }
        return preferencias.edit()
            .putString(CLAVE_DATOS, Base64.getEncoder().encodeToString(cifrado.datos))
            .putString(CLAVE_IV, Base64.getEncoder().encodeToString(cifrado.iv))
            .commit()
    }

    override fun leer(): Tokens? = synchronized(bloqueo) {
        enMemoria?.let {
            if (faltaEscribir) faltaEscribir = !escribir(it)
            return@synchronized it
        }

        val datos = preferencias.getString(CLAVE_DATOS, null)
        val iv = preferencias.getString(CLAVE_IV, null)
        if (datos == null && iv == null) return@synchronized null

        val textoPlano = try {
            val cifrado = decodificar(datos, iv)
            conReintentos { cifrador.descifrar(cifrado) }
        } catch (_: DatosIrrecuperablesException) {
            borrarInterno()
            return@synchronized null
        } catch (e: Exception) {
            throw AlmacenNoDisponibleException(e)
        }

        try {
            json.decodeFromString(Tokens.serializer(), textoPlano.toString(Charsets.UTF_8))
                .also { enMemoria = it }
        } catch (_: IllegalArgumentException) {
            borrarInterno()
            null
        }
    }

    override fun borrar() {
        synchronized(bloqueo) {
            borrarInterno()
        }
    }

    private fun decodificar(datos: String?, iv: String?): DatosCifrados {
        if (datos.isNullOrBlank() || iv.isNullOrBlank()) throw DatosIrrecuperablesException()
        return try {
            DatosCifrados(datos = Base64.getDecoder().decode(datos), iv = Base64.getDecoder().decode(iv))
        } catch (e: IllegalArgumentException) {
            throw DatosIrrecuperablesException(e)
        }
    }

    // Si la clave no funciona ni reintentando, se cambia por otra: lo guardado se va a sustituir.
    private fun cifrarConReintentos(textoPlano: ByteArray): DatosCifrados = try {
        conReintentos { cifrador.cifrar(textoPlano) }
    } catch (_: Exception) {
        cifrador.eliminarClave()
        cifrador.cifrar(textoPlano)
    }

    private fun <T> conReintentos(operacion: () -> T): T {
        for (pausaMs in PAUSAS_REINTENTO_MS) {
            try {
                return operacion()
            } catch (e: DatosIrrecuperablesException) {
                throw e
            } catch (_: Exception) {
                pausar(pausaMs)
            }
        }
        return operacion()
    }

    private fun borrarInterno() {
        enMemoria = null
        faltaEscribir = false
        preferencias.edit()
            .remove(CLAVE_DATOS)
            .remove(CLAVE_IV)
            .apply()
    }

    companion object {
        const val NOMBRE_PREFERENCIAS = "purpura_sesion"

        internal const val CLAVE_DATOS = "tokens_cifrados"
        internal const val CLAVE_IV = "tokens_iv"
        private val PAUSAS_REINTENTO_MS = longArrayOf(50L, 150L)
    }
}
