package dev.purpura.tv.datos.siguiendo

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.avisos.InstantaneaSeguidos
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.PaginaDirectos
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal interface ProveedorSesionDirectos {
    val estadoActual: EstadoSesion
    suspend fun tokenVigente(): String?
    suspend fun renovarToken(tokenRechazado: String): String?
}

internal interface FuenteDirectosHelix {
    suspend fun directosSeguidos(
        accessToken: String,
        userId: String,
        cursor: String? = null,
    ): ResultadoHelix<PaginaDirectos>
    suspend fun directosPopulares(accessToken: String): ResultadoHelix<PaginaDirectos>
}

class RepositorioDirectos internal constructor(
    private val proveedorSesion: ProveedorSesionDirectos,
    private val fuenteHelix: FuenteDirectosHelix,
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
    private val mensajeErrorGenerico: String = MENSAJE_ERROR_GENERICO,
    private val mensajeLimiteExcedido: String = MENSAJE_LIMITE_EXCEDIDO,
) {

    constructor(
        gestorSesion: GestorSesion,
        clienteHelix: ClienteHelix,
        mensajeErrorGenerico: String = MENSAJE_ERROR_GENERICO,
        mensajeLimiteExcedido: String = MENSAJE_LIMITE_EXCEDIDO,
    ) : this(
        proveedorSesion = object : ProveedorSesionDirectos {
            override val estadoActual: EstadoSesion
                get() = gestorSesion.estado.value

            override suspend fun tokenVigente(): String? = gestorSesion.tokenVigente()

            override suspend fun renovarToken(tokenRechazado: String): String? =
                gestorSesion.renovarToken(tokenRechazado)
        },
        fuenteHelix = object : FuenteDirectosHelix {
            override suspend fun directosSeguidos(
                accessToken: String,
                userId: String,
                cursor: String?,
            ): ResultadoHelix<PaginaDirectos> = clienteHelix.directosSeguidos(accessToken, userId, cursor)

            override suspend fun directosPopulares(
                accessToken: String,
            ): ResultadoHelix<PaginaDirectos> = clienteHelix.directosPopulares(accessToken)
        },
        mensajeErrorGenerico = mensajeErrorGenerico,
        mensajeLimiteExcedido = mensajeLimiteExcedido,
    )

    private val _ultimosSeguidos = MutableStateFlow<InstantaneaSeguidos?>(null)
    val ultimosSeguidos: StateFlow<InstantaneaSeguidos?> = _ultimosSeguidos.asStateFlow()

    suspend fun cargar(): EstadoSiguiendo {
        return when (val consulta = consultarConRenovacion(incluirPopulares = true)) {
            ConsultaInicial.SinSesion -> EstadoSiguiendo.SinSesion
            ConsultaInicial.SesionCaducada -> EstadoSiguiendo.SesionCaducada
            ConsultaInicial.SinRed -> EstadoSiguiendo.Error(mensajeErrorGenerico)
            is ConsultaInicial.Resultado -> when (val seguidos = consulta.seguidos) {
                is ResultadoHelix.Ok -> {
                    val (enVivo, bloqueCache) = completarYPublicarSeguidos(
                        token = consulta.tokenEnUso,
                        userId = consulta.userId,
                        primeraPagina = seguidos.datos,
                    )
                    val loginsEnVivo = enVivo.mapTo(HashSet()) { it.login.lowercase() }
                    val recomendados = when (val populares = consulta.populares) {
                        is ResultadoHelix.Ok -> populares.datos.directos
                            .asSequence()
                            .filter { it.login.lowercase() !in loginsEnVivo }
                            .distinctBy { it.login.lowercase() }
                            .map { it.conCacheMiniatura(bloqueCache) }
                            .toList()

                        else -> emptyList()
                    }
                    EstadoSiguiendo.Listo(
                        enVivo = enVivo,
                        recomendados = recomendados,
                    )
                }

                ResultadoHelix.NoAutorizado -> EstadoSiguiendo.SesionCaducada
                is ResultadoHelix.LimiteExcedido -> EstadoSiguiendo.Error(mensajeLimiteExcedido)
                is ResultadoHelix.Error -> EstadoSiguiendo.Error(mensajeErrorGenerico)
            }
        }
    }

    suspend fun refrescarSeguidos() {
        val consulta = consultarConRenovacion(incluirPopulares = false) as? ConsultaInicial.Resultado
            ?: return
        val seguidos = consulta.seguidos as? ResultadoHelix.Ok ?: return
        completarYPublicarSeguidos(
            token = consulta.tokenEnUso,
            userId = consulta.userId,
            primeraPagina = seguidos.datos,
        )
    }

    private suspend fun consultarConRenovacion(incluirPopulares: Boolean): ConsultaInicial {
        val sesion = proveedorSesion.estadoActual as? EstadoSesion.Conectado
            ?: return ConsultaInicial.SinSesion

        val tokenInicial = proveedorSesion.tokenVigente()
        if (tokenInicial.isNullOrBlank()) {
            return sinToken()
        }

        var tokenEnUso: String = tokenInicial
        var (resSeguidos, resPopulares) = if (incluirPopulares) {
            consultarEnParalelo(tokenInicial, sesion.userId)
        } else {
            fuenteHelix.directosSeguidos(tokenInicial, sesion.userId) to null
        }

        val seguidosNoAutorizado = resSeguidos is ResultadoHelix.NoAutorizado
        val popularesNoAutorizado = resPopulares is ResultadoHelix.NoAutorizado
        if (seguidosNoAutorizado || popularesNoAutorizado) {
            val tokenRenovado = proveedorSesion.renovarToken(tokenInicial)
            if (tokenRenovado.isNullOrBlank()) {
                if (seguidosNoAutorizado) {
                    return sinToken()
                }
            } else {
                val (nuevoSeguidos, nuevoPopulares) = coroutineScope {
                    val segDeferred = if (seguidosNoAutorizado) {
                        async { fuenteHelix.directosSeguidos(tokenRenovado, sesion.userId) }
                    } else {
                        null
                    }
                    val popDeferred = if (popularesNoAutorizado) {
                        async { fuenteHelix.directosPopulares(tokenRenovado) }
                    } else {
                        null
                    }
                    (segDeferred?.await() ?: resSeguidos) to (popDeferred?.await() ?: resPopulares)
                }
                tokenEnUso = tokenRenovado
                resSeguidos = nuevoSeguidos
                resPopulares = nuevoPopulares
            }
        }

        return ConsultaInicial.Resultado(
            userId = sesion.userId,
            tokenEnUso = tokenEnUso,
            seguidos = resSeguidos,
            populares = resPopulares,
        )
    }

    // Sin token pero con la sesión abierta: Twitch no contestó, no es que haya caducado.
    private fun sinToken(): ConsultaInicial =
        if (proveedorSesion.estadoActual is EstadoSesion.Conectado) {
            ConsultaInicial.SinRed
        } else {
            ConsultaInicial.SesionCaducada
        }

    private suspend fun completarYPublicarSeguidos(
        token: String,
        userId: String,
        primeraPagina: PaginaDirectos,
    ): Pair<List<Directo>, Long> {
        val ahora = ahoraMs()
        val bloqueCache = calcularBloqueCacheMiniatura(ahora)
        val todosSeguidos = primeraPagina.directos +
            cargarPaginasRestantes(token, userId, primeraPagina.cursorSiguiente)
        val enVivo = todosSeguidos
            .sortedByDescending { it.espectadores }
            .distinctBy { it.login.lowercase() }
            .map { it.conCacheMiniatura(bloqueCache) }
        _ultimosSeguidos.value = InstantaneaSeguidos(
            userId = userId,
            enVivo = enVivo,
            tomadaEnMs = ahora,
        )
        return enVivo to bloqueCache
    }

    private sealed interface ConsultaInicial {
        data object SinSesion : ConsultaInicial
        data object SesionCaducada : ConsultaInicial
        data object SinRed : ConsultaInicial
        data class Resultado(
            val userId: String,
            val tokenEnUso: String,
            val seguidos: ResultadoHelix<PaginaDirectos>,
            val populares: ResultadoHelix<PaginaDirectos>?,
        ) : ConsultaInicial
    }

    /** Pide las páginas tras la primera (máx. [MAX_PAGINAS_SEGUIDOS] en total); un fallo corta y conserva lo ya cargado. */
    private suspend fun cargarPaginasRestantes(
        token: String,
        userId: String,
        cursorInicial: String?,
    ): List<Directo> {
        val extra = mutableListOf<Directo>()
        val cursoresVistos = mutableSetOf<String>()
        var cursor = cursorInicial
        var paginas = 1
        while (!cursor.isNullOrBlank() && paginas < MAX_PAGINAS_SEGUIDOS && cursoresVistos.add(cursor)) {
            val pagina = (fuenteHelix.directosSeguidos(token, userId, cursor) as? ResultadoHelix.Ok)
                ?.datos ?: break
            extra += pagina.directos
            cursor = pagina.cursorSiguiente
            paginas++
        }
        return extra
    }

    private suspend fun consultarEnParalelo(
        token: String,
        userId: String,
    ): Pair<ResultadoHelix<PaginaDirectos>, ResultadoHelix<PaginaDirectos>> = coroutineScope {
        val seguidosDeferred = async { fuenteHelix.directosSeguidos(token, userId) }
        val popularesDeferred = async { fuenteHelix.directosPopulares(token) }
        seguidosDeferred.await() to popularesDeferred.await()
    }

    private fun Directo.conCacheMiniatura(bloqueCache: Long): Directo {
        val url = miniaturaUrl?.takeIf { it.isNotBlank() } ?: return this
        val separador = if ('?' in url) '&' else '?'
        val urlConParam = if ("?t=" in url || "&t=" in url) url else "$url${separador}t=$bloqueCache"
        return copy(miniaturaUrl = urlConParam)
    }

    companion object {
        const val MAX_PAGINAS_SEGUIDOS = 5

        const val MENSAJE_ERROR_GENERICO = "No se pudieron cargar los directos. Inténtalo de nuevo."
        const val MENSAJE_LIMITE_EXCEDIDO =
            "Twitch está limitando las peticiones. Inténtalo en unos momentos."

        internal fun calcularBloqueCacheMiniatura(ahoraMs: Long): Long =
            (ahoraMs / 60_000L) / 5L
    }
}
