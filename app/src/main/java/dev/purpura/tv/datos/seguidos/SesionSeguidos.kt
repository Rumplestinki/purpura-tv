package dev.purpura.tv.datos.seguidos

import dev.purpura.tv.datos.explorar.ProveedorSesionExplorar
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.DirectoProgramado
import dev.purpura.tv.datos.helix.PaginaCanalesSeguidos
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.helix.VideoDeCanal
import dev.purpura.tv.datos.helix.canalesSeguidos
import dev.purpura.tv.datos.helix.videosDeCanal
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lo que Siguiendo pide a Helix, tal como lo necesitan las listas. */
internal interface FuenteSeguidosHelix {
    suspend fun canalesSeguidos(
        accessToken: String,
        userId: String,
        cursor: String?,
    ): ResultadoHelix<PaginaCanalesSeguidos>

    suspend fun videosDeCanal(
        accessToken: String,
        idCanal: String,
        limite: Int,
    ): ResultadoHelix<List<VideoDeCanal>>

    suspend fun proximos(accessToken: String, idCanal: String): ResultadoHelix<List<DirectoProgramado>>
}

internal fun fuenteSeguidosDe(clienteHelix: ClienteHelix): FuenteSeguidosHelix = object : FuenteSeguidosHelix {
    override suspend fun canalesSeguidos(accessToken: String, userId: String, cursor: String?) =
        clienteHelix.canalesSeguidos(accessToken, userId, cursor)

    override suspend fun videosDeCanal(
        accessToken: String,
        idCanal: String,
        limite: Int,
    ): ResultadoHelix<List<VideoDeCanal>> =
        when (val pagina = clienteHelix.videosDeCanal(accessToken, idCanal, limite = limite)) {
            is ResultadoHelix.Ok -> ResultadoHelix.Ok(pagina.datos.videos)
            ResultadoHelix.NoAutorizado -> ResultadoHelix.NoAutorizado
            is ResultadoHelix.LimiteExcedido -> pagina
            is ResultadoHelix.Error -> pagina
        }

    override suspend fun proximos(accessToken: String, idCanal: String) =
        clienteHelix.listarProximos(accessToken, idCanal)
}

/** Por qué se detuvo una carga. */
internal enum class Parada { SESION_CADUCADA, LIMITE, ERROR }

/**
 * Token de una carga. Un 401 renueva el token una sola vez en toda la carga, aunque lleguen
 * varios a la vez; si aun así Twitch lo rechaza, la sesión se da por caducada.
 */
internal class SesionSeguidos(
    val userId: String,
    tokenInicial: String,
    private val proveedor: ProveedorSesionExplorar,
) {
    @Volatile
    var token: String = tokenInicial
        private set

    private val cerrojo = Mutex()
    private var renovado = false

    suspend fun <T> pedir(llamada: suspend (token: String) -> ResultadoHelix<T>): ResultadoHelix<T> {
        val usado = token
        val resultado = llamada(usado)
        if (resultado !is ResultadoHelix.NoAutorizado) return resultado

        val nuevo = cerrojo.withLock {
            when {
                token != usado -> token
                renovado -> null
                else -> {
                    renovado = true
                    proveedor.renovarToken(usado)?.takeIf { it.isNotBlank() }?.also { token = it }
                }
            }
        } ?: return ResultadoHelix.NoAutorizado
        return llamada(nuevo)
    }
}
