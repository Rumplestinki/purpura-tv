package dev.purpura.tv.datos.portada

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.ResultadoHelix
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal interface ProveedorSesionPortada {
    val estadoActual: EstadoSesion
    suspend fun tokenVigente(): String?
    suspend fun renovarToken(tokenRechazado: String): String?
}

/** Por qué se dejó de pedir a mitad de una carga. */
internal enum class Corte { SESION_CADUCADA, LIMITE, SIN_RESPUESTA }

/**
 * Las peticiones de una carga: renuevan el token una sola vez entre todas y, tras un [corte], ya no
 * sale ninguna más. Se usa desde un solo hilo a la vez.
 */
internal class PeticionesPortada(
    private val sesion: ProveedorSesionPortada,
    tokenInicial: String,
) {
    var token: String = tokenInicial
        private set
    var corte: Corte? = null
        private set

    /** Algo no llegó, así que a la portada le pueden faltar filas. */
    var huboFallos: Boolean = false
        private set

    private var fallosSeguidos = 0
    private var yaRenovado = false
    private val candadoRenovacion = Mutex()

    /** `null` si falló o si la carga ya se cortó. */
    suspend fun <T> pedir(llamada: suspend (token: String) -> ResultadoHelix<T>): T? {
        if (corte != null) return null
        val tokenUsado = token
        var resultado = llamada(tokenUsado)
        if (resultado is ResultadoHelix.NoAutorizado) {
            val tokenNuevo = renovar(tokenUsado) ?: return null
            resultado = llamada(tokenNuevo)
        }
        when (resultado) {
            is ResultadoHelix.Ok -> {
                fallosSeguidos = 0
                return resultado.datos
            }
            ResultadoHelix.NoAutorizado -> cortar(Corte.SESION_CADUCADA)
            is ResultadoHelix.LimiteExcedido -> cortar(Corte.LIMITE)
            is ResultadoHelix.Error -> anotarFallo()
        }
        return null
    }

    fun anotarFallo() {
        huboFallos = true
        fallosSeguidos++
        // Sin internet no tiene caso esperar a que venza cada una de las que faltan.
        if (fallosSeguidos >= MAXIMO_FALLOS_SEGUIDOS) cortar(Corte.SIN_RESPUESTA)
    }

    private suspend fun renovar(tokenRechazado: String): String? = candadoRenovacion.withLock {
        if (corte != null) return null
        if (token != tokenRechazado) return token
        if (yaRenovado) {
            cortar(Corte.SESION_CADUCADA)
            return null
        }
        yaRenovado = true
        val nuevo = sesion.renovarToken(tokenRechazado)
        if (nuevo.isNullOrBlank()) {
            cortar(corteSinToken(sesion))
            return null
        }
        token = nuevo
        nuevo
    }

    private fun cortar(motivo: Corte) {
        huboFallos = true
        if (corte == null) corte = motivo
    }

    private companion object {
        const val MAXIMO_FALLOS_SEGUIDOS = 3
    }
}

/** Sin token pero con la sesión abierta: Twitch no contestó, no es que haya caducado. */
internal fun corteSinToken(sesion: ProveedorSesionPortada): Corte =
    if (sesion.estadoActual is EstadoSesion.Conectado) Corte.SIN_RESPUESTA else Corte.SESION_CADUCADA
