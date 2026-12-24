package dev.purpura.tv.datos.explorar

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.FiltrosDirectos
import dev.purpura.tv.datos.helix.PaginaCategorias
import dev.purpura.tv.datos.helix.PaginaDirectos
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.helix.directosFiltrados
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.perfiles.PerfilesCanales

sealed interface ResultadoExplorar<out T> {
    data class Ok<T>(val datos: T) : ResultadoExplorar<T>
    data object SinSesion : ResultadoExplorar<Nothing>
    data object SesionCaducada : ResultadoExplorar<Nothing>
    data class Error(val mensaje: String) : ResultadoExplorar<Nothing>
}

internal interface ProveedorSesionExplorar {
    val estadoActual: EstadoSesion
    suspend fun tokenVigente(): String?
    suspend fun renovarToken(tokenRechazado: String): String?
}

internal interface FuenteExplorarHelix {
    suspend fun categoriasTop(accessToken: String, cursor: String? = null): ResultadoHelix<PaginaCategorias>
    suspend fun directosPorCategoria(
        accessToken: String,
        idCategoria: String,
        cursor: String? = null,
    ): ResultadoHelix<PaginaDirectos>
    suspend fun directosFiltrados(
        accessToken: String,
        filtros: FiltrosDirectos,
        cursor: String? = null,
    ): ResultadoHelix<PaginaDirectos>
}

class RepositorioExplorar internal constructor(
    private val proveedorSesion: ProveedorSesionExplorar,
    private val fuenteHelix: FuenteExplorarHelix,
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
    private val mensajeErrorCategorias: String = MENSAJE_ERROR_CATEGORIAS,
    private val mensajeErrorDirectos: String = MENSAJE_ERROR_DIRECTOS,
    private val mensajeLimiteExcedido: String = MENSAJE_LIMITE_EXCEDIDO,
    private val perfiles: PerfilesCanales? = null,
) {

    constructor(
        gestorSesion: GestorSesion,
        clienteHelix: ClienteHelix,
        mensajeErrorCategorias: String = MENSAJE_ERROR_CATEGORIAS,
        mensajeErrorDirectos: String = MENSAJE_ERROR_DIRECTOS,
        mensajeLimiteExcedido: String = MENSAJE_LIMITE_EXCEDIDO,
    ) : this(
        proveedorSesion = object : ProveedorSesionExplorar {
            override val estadoActual: EstadoSesion
                get() = gestorSesion.estado.value

            override suspend fun tokenVigente(): String? = gestorSesion.tokenVigente()

            override suspend fun renovarToken(tokenRechazado: String): String? =
                gestorSesion.renovarToken(tokenRechazado)
        },
        fuenteHelix = object : FuenteExplorarHelix {
            override suspend fun categoriasTop(
                accessToken: String,
                cursor: String?,
            ): ResultadoHelix<PaginaCategorias> = clienteHelix.categoriasTop(
                accessToken = accessToken,
                cursor = cursor,
            )

            override suspend fun directosPorCategoria(
                accessToken: String,
                idCategoria: String,
                cursor: String?,
            ): ResultadoHelix<PaginaDirectos> = clienteHelix.directosPopulares(
                accessToken = accessToken,
                cursor = cursor,
                idCategoria = idCategoria,
            )

            override suspend fun directosFiltrados(
                accessToken: String,
                filtros: FiltrosDirectos,
                cursor: String?,
            ): ResultadoHelix<PaginaDirectos> = clienteHelix.directosFiltrados(
                accessToken = accessToken,
                filtros = filtros,
                cursor = cursor,
            )
        },
        mensajeErrorCategorias = mensajeErrorCategorias,
        mensajeErrorDirectos = mensajeErrorDirectos,
        mensajeLimiteExcedido = mensajeLimiteExcedido,
        perfiles = clienteHelix.perfiles,
    )

    suspend fun categoriasTop(cursor: String? = null): ResultadoExplorar<PaginaCategorias> =
        ejecutarConToken(mensajeError = mensajeErrorCategorias) { token ->
            fuenteHelix.categoriasTop(accessToken = token, cursor = cursor)
        }.mapearOk { pagina ->
            pagina.copy(categorias = pagina.categorias.distinctBy { it.id })
        }

    suspend fun directosPorCategoria(
        idCategoria: String,
        cursor: String? = null,
    ): ResultadoExplorar<PaginaDirectos> =
        ejecutarConToken(mensajeError = mensajeErrorDirectos) { token ->
            fuenteHelix.directosPorCategoria(
                accessToken = token,
                idCategoria = idCategoria,
                cursor = cursor,
            ).also { resultado ->
                if (resultado is ResultadoHelix.Ok) perfiles?.preparar(token, resultado.datos.directos)
            }
        }.mapearOk { pagina ->
            val bloqueCache = calcularBloqueCacheMiniatura(ahoraMs())
            val directos = pagina.directos
                .distinctBy { it.login.lowercase() }
                .map { it.conCacheMiniatura(bloqueCache) }
            pagina.copy(directos = perfiles?.completar(directos) ?: directos)
        }

    /** Como [directosPorCategoria], con cualquier filtro de Helix; sin filtros, todo Twitch. */
    suspend fun directosFiltrados(
        filtros: FiltrosDirectos,
        cursor: String? = null,
    ): ResultadoExplorar<PaginaDirectos> =
        ejecutarConToken(mensajeError = mensajeErrorDirectos) { token ->
            fuenteHelix.directosFiltrados(
                accessToken = token,
                filtros = filtros,
                cursor = cursor,
            ).also { resultado ->
                if (resultado is ResultadoHelix.Ok) perfiles?.preparar(token, resultado.datos.directos)
            }
        }.mapearOk { pagina ->
            val bloqueCache = calcularBloqueCacheMiniatura(ahoraMs())
            val directos = pagina.directos
                .distinctBy { it.login.lowercase() }
                .map { it.conCacheMiniatura(bloqueCache) }
            pagina.copy(directos = perfiles?.completar(directos) ?: directos)
        }

    private suspend fun <T> ejecutarConToken(
        mensajeError: String,
        llamada: suspend (token: String) -> ResultadoHelix<T>,
    ): ResultadoExplorar<T> {
        if (proveedorSesion.estadoActual !is EstadoSesion.Conectado) {
            return ResultadoExplorar.SinSesion
        }

        val tokenInicial = proveedorSesion.tokenVigente()
        if (tokenInicial.isNullOrBlank()) {
            return sinToken(mensajeError)
        }

        var resultado = llamada(tokenInicial)
        if (resultado is ResultadoHelix.NoAutorizado) {
            val tokenRenovado = proveedorSesion.renovarToken(tokenInicial)
            if (tokenRenovado.isNullOrBlank()) {
                return sinToken(mensajeError)
            }
            resultado = llamada(tokenRenovado)
        }

        return when (resultado) {
            is ResultadoHelix.Ok -> ResultadoExplorar.Ok(resultado.datos)
            ResultadoHelix.NoAutorizado -> ResultadoExplorar.SesionCaducada
            is ResultadoHelix.LimiteExcedido -> ResultadoExplorar.Error(mensajeLimiteExcedido)
            is ResultadoHelix.Error -> ResultadoExplorar.Error(mensajeError)
        }
    }

    // Sin token pero con la sesión abierta: Twitch no contestó, no es que haya caducado.
    private fun sinToken(mensajeError: String): ResultadoExplorar<Nothing> =
        if (proveedorSesion.estadoActual is EstadoSesion.Conectado) {
            ResultadoExplorar.Error(mensajeError)
        } else {
            ResultadoExplorar.SesionCaducada
        }

    private inline fun <T, R> ResultadoExplorar<T>.mapearOk(
        transformar: (T) -> R,
    ): ResultadoExplorar<R> = when (this) {
        is ResultadoExplorar.Ok -> ResultadoExplorar.Ok(transformar(datos))
        ResultadoExplorar.SinSesion -> ResultadoExplorar.SinSesion
        ResultadoExplorar.SesionCaducada -> ResultadoExplorar.SesionCaducada
        is ResultadoExplorar.Error -> ResultadoExplorar.Error(mensaje)
    }

    private fun Directo.conCacheMiniatura(bloqueCache: Long): Directo {
        val url = miniaturaUrl?.takeIf { it.isNotBlank() } ?: return this
        val separador = if ('?' in url) '&' else '?'
        val urlConParam = if ("?t=" in url || "&t=" in url) url else "$url${separador}t=$bloqueCache"
        return copy(miniaturaUrl = urlConParam)
    }

    companion object {
        const val MENSAJE_ERROR_CATEGORIAS = "No se pudieron cargar las categorías. Inténtalo de nuevo."
        const val MENSAJE_ERROR_DIRECTOS =
            "No se pudieron cargar los directos de esta categoría. Inténtalo de nuevo."
        const val MENSAJE_LIMITE_EXCEDIDO =
            "Twitch está limitando las peticiones. Inténtalo en unos momentos."

        internal fun calcularBloqueCacheMiniatura(ahoraMs: Long): Long =
            (ahoraMs / 60_000L) / 5L
    }
}
