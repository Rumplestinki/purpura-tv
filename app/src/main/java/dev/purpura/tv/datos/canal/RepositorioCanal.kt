package dev.purpura.tv.datos.canal

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.helix.DirectoProgramado
import dev.purpura.tv.datos.helix.PaginaClips
import dev.purpura.tv.datos.helix.PaginaVods
import dev.purpura.tv.datos.helix.PerfilCanal
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.helix.Vod
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

internal interface ProveedorSesionCanal {
    val estadoActual: EstadoSesion
    suspend fun tokenVigente(): String?
    suspend fun renovarToken(tokenRechazado: String): String?
}

internal interface FuenteCanalHelix {
    suspend fun obtenerCanal(
        accessToken: String,
        idCanal: String,
    ): ResultadoHelix<PerfilCanal>

    suspend fun listarVods(
        accessToken: String,
        idCanal: String,
        cursor: String? = null,
    ): ResultadoHelix<PaginaVods>

    suspend fun listarClips(
        accessToken: String,
        idCanal: String,
        cursor: String? = null,
    ): ResultadoHelix<PaginaClips>

    suspend fun listarProximos(
        accessToken: String,
        idCanal: String,
    ): ResultadoHelix<List<DirectoProgramado>>
}

class RepositorioCanal internal constructor(
    private val proveedorSesion: ProveedorSesionCanal,
    private val fuenteHelix: FuenteCanalHelix,
    private val mensajeErrorPerfil: String = MENSAJE_ERROR_PERFIL,
    private val mensajeErrorVods: String = MENSAJE_ERROR_VODS,
    private val mensajeErrorClips: String = MENSAJE_ERROR_CLIPS,
    private val mensajeLimiteExcedido: String = MENSAJE_LIMITE_EXCEDIDO,
) {

    constructor(
        gestorSesion: GestorSesion,
        clienteHelix: ClienteHelix,
        mensajeErrorPerfil: String = MENSAJE_ERROR_PERFIL,
        mensajeErrorVods: String = MENSAJE_ERROR_VODS,
        mensajeErrorClips: String = MENSAJE_ERROR_CLIPS,
        mensajeLimiteExcedido: String = MENSAJE_LIMITE_EXCEDIDO,
    ) : this(
        proveedorSesion = object : ProveedorSesionCanal {
            override val estadoActual: EstadoSesion
                get() = gestorSesion.estado.value

            override suspend fun tokenVigente(): String? = gestorSesion.tokenVigente()

            override suspend fun renovarToken(tokenRechazado: String): String? =
                gestorSesion.renovarToken(tokenRechazado)
        },
        fuenteHelix = object : FuenteCanalHelix {
            override suspend fun obtenerCanal(
                accessToken: String,
                idCanal: String,
            ): ResultadoHelix<PerfilCanal> = clienteHelix.obtenerCanal(
                accessToken = accessToken,
                idCanal = idCanal,
            )

            override suspend fun listarVods(
                accessToken: String,
                idCanal: String,
                cursor: String?,
            ): ResultadoHelix<PaginaVods> = clienteHelix.listarVods(
                accessToken = accessToken,
                idCanal = idCanal,
                cursor = cursor,
            )

            override suspend fun listarClips(
                accessToken: String,
                idCanal: String,
                cursor: String?,
            ): ResultadoHelix<PaginaClips> = clienteHelix.listarClips(
                accessToken = accessToken,
                idCanal = idCanal,
                cursor = cursor,
            )

            override suspend fun listarProximos(
                accessToken: String,
                idCanal: String,
            ): ResultadoHelix<List<DirectoProgramado>> = clienteHelix.listarProximos(
                accessToken = accessToken,
                idCanal = idCanal,
            )
        },
        mensajeErrorPerfil = mensajeErrorPerfil,
        mensajeErrorVods = mensajeErrorVods,
        mensajeErrorClips = mensajeErrorClips,
        mensajeLimiteExcedido = mensajeLimiteExcedido,
    )

    suspend fun cargarCanal(idCanal: String): ResultadoCanal {
        if (proveedorSesion.estadoActual !is EstadoSesion.Conectado) {
            return ResultadoCanal.SinSesion
        }

        val tokenInicial = proveedorSesion.tokenVigente()
        if (tokenInicial.isNullOrBlank()) {
            return sinToken()
        }

        var resPerfil: ResultadoHelix<PerfilCanal>
        var resVods: ResultadoHelix<PaginaVods>
        var resClips: ResultadoHelix<PaginaClips>

        coroutineScope {
            val perfilDeferred = async { fuenteHelix.obtenerCanal(tokenInicial, idCanal) }
            val vodsDeferred = async { fuenteHelix.listarVods(tokenInicial, idCanal, cursor = null) }
            val clipsDeferred = async { fuenteHelix.listarClips(tokenInicial, idCanal, cursor = null) }
            resPerfil = perfilDeferred.await()
            resVods = vodsDeferred.await()
            resClips = clipsDeferred.await()
        }

        if (
            resPerfil is ResultadoHelix.NoAutorizado ||
            resVods is ResultadoHelix.NoAutorizado ||
            resClips is ResultadoHelix.NoAutorizado
        ) {
            val tokenRenovado = proveedorSesion.renovarToken(tokenInicial)
            if (tokenRenovado.isNullOrBlank()) {
                return sinToken()
            }

            coroutineScope {
                val perfilDeferred = if (resPerfil is ResultadoHelix.NoAutorizado) {
                    async { fuenteHelix.obtenerCanal(tokenRenovado, idCanal) }
                } else {
                    null
                }
                val vodsDeferred = if (resVods is ResultadoHelix.NoAutorizado) {
                    async { fuenteHelix.listarVods(tokenRenovado, idCanal, cursor = null) }
                } else {
                    null
                }
                val clipsDeferred = if (resClips is ResultadoHelix.NoAutorizado) {
                    async { fuenteHelix.listarClips(tokenRenovado, idCanal, cursor = null) }
                } else {
                    null
                }
                if (perfilDeferred != null) resPerfil = perfilDeferred.await()
                if (vodsDeferred != null) resVods = vodsDeferred.await()
                if (clipsDeferred != null) resClips = clipsDeferred.await()
            }
        }

        val perfil = when (val p = resPerfil) {
            is ResultadoHelix.Ok -> p.datos
            ResultadoHelix.NoAutorizado -> return ResultadoCanal.SesionCaducada
            is ResultadoHelix.LimiteExcedido -> return ResultadoCanal.Error(mensajeLimiteExcedido)
            is ResultadoHelix.Error -> return ResultadoCanal.Error(mensajeErrorPerfil)
        }

        val resultadoVods = mapearListaVods(resVods)
        val resultadoClips = mapearListaClips(resClips)

        return ResultadoCanal.Ok(
            perfil = perfil,
            vods = resultadoVods,
            clips = resultadoClips,
        )
    }

    suspend fun listarVods(
        idCanal: String,
        cursor: String? = null,
    ): ResultadoListaCanal<Vod> = ejecutarListaConReintento(
        peticion = { token -> fuenteHelix.listarVods(token, idCanal, cursor) },
        mapearOk = { pagina -> ResultadoListaCanal.Ok(pagina.vods, pagina.cursorSiguiente) },
        mensajeError = mensajeErrorVods,
    )

    suspend fun listarClips(
        idCanal: String,
        cursor: String? = null,
    ): ResultadoListaCanal<Clip> = ejecutarListaConReintento(
        peticion = { token -> fuenteHelix.listarClips(token, idCanal, cursor) },
        mapearOk = { pagina -> ResultadoListaCanal.Ok(pagina.clips, pagina.cursorSiguiente) },
        mensajeError = mensajeErrorClips,
    )

    suspend fun listarProximos(idCanal: String): ResultadoListaCanal<DirectoProgramado> =
        ejecutarListaConReintento(
            peticion = { token -> fuenteHelix.listarProximos(token, idCanal) },
            mapearOk = { proximos -> ResultadoListaCanal.Ok(proximos, cursorSiguiente = null) },
            mensajeError = MENSAJE_ERROR_PROXIMOS,
        )

    private suspend fun <P, T> ejecutarListaConReintento(
        peticion: suspend (token: String) -> ResultadoHelix<P>,
        mapearOk: (P) -> ResultadoListaCanal.Ok<T>,
        mensajeError: String,
    ): ResultadoListaCanal<T> {
        if (proveedorSesion.estadoActual !is EstadoSesion.Conectado) {
            return ResultadoListaCanal.SinSesion
        }

        val tokenInicial = proveedorSesion.tokenVigente()
        if (tokenInicial.isNullOrBlank()) {
            return sinTokenEnLista(mensajeError)
        }

        var resultado = peticion(tokenInicial)
        if (resultado is ResultadoHelix.NoAutorizado) {
            val tokenRenovado = proveedorSesion.renovarToken(tokenInicial)
            if (tokenRenovado.isNullOrBlank()) {
                return sinTokenEnLista(mensajeError)
            }
            resultado = peticion(tokenRenovado)
        }

        return when (resultado) {
            is ResultadoHelix.Ok -> mapearOk(resultado.datos)
            ResultadoHelix.NoAutorizado -> ResultadoListaCanal.SesionCaducada
            is ResultadoHelix.LimiteExcedido -> ResultadoListaCanal.Error(mensajeLimiteExcedido)
            is ResultadoHelix.Error -> ResultadoListaCanal.Error(mensajeError)
        }
    }

    // Sin token pero con la sesión abierta: Twitch no contestó, no es que haya caducado.
    private fun sigueConectado(): Boolean = proveedorSesion.estadoActual is EstadoSesion.Conectado

    private fun sinToken(): ResultadoCanal =
        if (sigueConectado()) ResultadoCanal.Error(mensajeErrorPerfil) else ResultadoCanal.SesionCaducada

    private fun sinTokenEnLista(mensajeError: String): ResultadoListaCanal<Nothing> =
        if (sigueConectado()) ResultadoListaCanal.Error(mensajeError) else ResultadoListaCanal.SesionCaducada

    private fun mapearListaVods(resultado: ResultadoHelix<PaginaVods>): ResultadoListaCanal<Vod> =
        when (resultado) {
            is ResultadoHelix.Ok -> ResultadoListaCanal.Ok(
                elementos = resultado.datos.vods,
                cursorSiguiente = resultado.datos.cursorSiguiente,
            )
            ResultadoHelix.NoAutorizado -> ResultadoListaCanal.Error(mensajeErrorVods)
            is ResultadoHelix.LimiteExcedido -> ResultadoListaCanal.Error(mensajeLimiteExcedido)
            is ResultadoHelix.Error -> ResultadoListaCanal.Error(mensajeErrorVods)
        }

    private fun mapearListaClips(resultado: ResultadoHelix<PaginaClips>): ResultadoListaCanal<Clip> =
        when (resultado) {
            is ResultadoHelix.Ok -> ResultadoListaCanal.Ok(
                elementos = resultado.datos.clips,
                cursorSiguiente = resultado.datos.cursorSiguiente,
            )
            ResultadoHelix.NoAutorizado -> ResultadoListaCanal.Error(mensajeErrorClips)
            is ResultadoHelix.LimiteExcedido -> ResultadoListaCanal.Error(mensajeLimiteExcedido)
            is ResultadoHelix.Error -> ResultadoListaCanal.Error(mensajeErrorClips)
        }

    companion object {
        const val MENSAJE_ERROR_PERFIL = "No se pudo cargar el canal. Inténtalo de nuevo."
        const val MENSAJE_ERROR_VODS = "No se pudieron cargar los videos. Inténtalo de nuevo."
        const val MENSAJE_ERROR_CLIPS = "No se pudieron cargar los clips. Inténtalo de nuevo."
        const val MENSAJE_ERROR_PROXIMOS = "No se pudieron cargar los próximos directos. Inténtalo de nuevo."
        const val MENSAJE_LIMITE_EXCEDIDO =
            "Twitch está limitando las peticiones. Inténtalo en unos momentos."
    }
}
