package dev.purpura.tv.datos.siguiendo

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.avisos.InstantaneaSeguidos
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.PaginaDirectos
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.perfiles.PerfilesCanales
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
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
}

class RepositorioDirectos internal constructor(
    private val proveedorSesion: ProveedorSesionDirectos,
    private val fuenteHelix: FuenteDirectosHelix,
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
    private val mensajeErrorGenerico: String = MENSAJE_ERROR_GENERICO,
    private val mensajeLimiteExcedido: String = MENSAJE_LIMITE_EXCEDIDO,
    private val perfiles: PerfilesCanales? = null,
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
        },
        mensajeErrorGenerico = mensajeErrorGenerico,
        mensajeLimiteExcedido = mensajeLimiteExcedido,
        perfiles = clienteHelix.perfiles,
    )

    private val _ultimosSeguidos = MutableStateFlow<InstantaneaSeguidos?>(null)
    val ultimosSeguidos: StateFlow<InstantaneaSeguidos?> = _ultimosSeguidos.asStateFlow()

    suspend fun cargar(): EstadoSiguiendo {
        return when (val consulta = consultarConRenovacion()) {
            ConsultaInicial.SinSesion -> EstadoSiguiendo.SinSesion
            ConsultaInicial.SesionCaducada -> EstadoSiguiendo.SesionCaducada
            ConsultaInicial.SinRed -> EstadoSiguiendo.Error(mensajeErrorGenerico)
            is ConsultaInicial.Resultado -> when (val seguidos = consulta.seguidos) {
                is ResultadoHelix.Ok -> {
                    val (enVivo, completo) = completarYPublicarSeguidos(
                        token = consulta.tokenEnUso,
                        userId = consulta.userId,
                        primeraPagina = seguidos.datos,
                        antesDePublicar = { perfiles?.preparar(consulta.tokenEnUso, it) },
                    )
                    EstadoSiguiendo.Listo(enVivo = enVivo, completo = completo)
                }

                ResultadoHelix.NoAutorizado -> EstadoSiguiendo.SesionCaducada
                is ResultadoHelix.LimiteExcedido -> EstadoSiguiendo.Error(mensajeLimiteExcedido)
                is ResultadoHelix.Error -> EstadoSiguiendo.Error(mensajeErrorGenerico)
            }
        }
    }

    /** Lo llama el vigilante cada poco: las fotos salen de memoria, sin peticiones de más. */
    suspend fun refrescarSeguidos() {
        val consulta = consultarConRenovacion() as? ConsultaInicial.Resultado
            ?: return
        val seguidos = consulta.seguidos as? ResultadoHelix.Ok ?: return
        completarYPublicarSeguidos(
            token = consulta.tokenEnUso,
            userId = consulta.userId,
            primeraPagina = seguidos.datos,
        )
    }

    private suspend fun consultarConRenovacion(): ConsultaInicial {
        val sesion = proveedorSesion.estadoActual as? EstadoSesion.Conectado
            ?: return ConsultaInicial.SinSesion

        val tokenInicial = proveedorSesion.tokenVigente()
        if (tokenInicial.isNullOrBlank()) {
            return sinToken()
        }

        var tokenEnUso: String = tokenInicial
        var resSeguidos = fuenteHelix.directosSeguidos(tokenInicial, sesion.userId)

        if (resSeguidos is ResultadoHelix.NoAutorizado) {
            val tokenRenovado = proveedorSesion.renovarToken(tokenInicial)
            if (tokenRenovado.isNullOrBlank()) {
                return sinToken()
            }
            resSeguidos = fuenteHelix.directosSeguidos(tokenRenovado, sesion.userId)
            tokenEnUso = tokenRenovado
        }

        return ConsultaInicial.Resultado(
            userId = sesion.userId,
            tokenEnUso = tokenEnUso,
            seguidos = resSeguidos,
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
        antesDePublicar: suspend (List<Directo>) -> Unit = {},
    ): SeguidosCargados {
        val ahora = ahoraMs()
        val bloqueCache = calcularBloqueCacheMiniatura(ahora)
        val (restantes, completo) = cargarPaginasRestantes(token, userId, primeraPagina.cursorSiguiente)
        val cargados = primeraPagina.directos + restantes
        antesDePublicar(cargados)
        val enVivo = cargados
            .sortedByDescending { it.espectadores }
            .distinctBy { it.login.lowercase() }
            .map { it.conCacheMiniatura(bloqueCache) }
            .conPerfilesGuardados()
        // A medias no se publica: con la siguiente saldrían avisos de directos que ya estaban.
        if (completo) {
            _ultimosSeguidos.value = InstantaneaSeguidos(
                userId = userId,
                enVivo = enVivo,
                tomadaEnMs = ahora,
            )
        }
        return SeguidosCargados(enVivo, completo)
    }

    private sealed interface ConsultaInicial {
        data object SinSesion : ConsultaInicial
        data object SesionCaducada : ConsultaInicial
        data object SinRed : ConsultaInicial
        data class Resultado(
            val userId: String,
            val tokenEnUso: String,
            val seguidos: ResultadoHelix<PaginaDirectos>,
        ) : ConsultaInicial
    }

    /** Pide las páginas tras la primera (máx. [MAX_PAGINAS_SEGUIDOS] en total); un fallo corta, conserva lo ya cargado y lo marca incompleto. */
    private suspend fun cargarPaginasRestantes(
        token: String,
        userId: String,
        cursorInicial: String?,
    ): PaginasRestantes {
        val extra = mutableListOf<Directo>()
        val cursoresVistos = mutableSetOf<String>()
        var cursor = cursorInicial
        var paginas = 1
        while (!cursor.isNullOrBlank() && paginas < MAX_PAGINAS_SEGUIDOS && cursoresVistos.add(cursor)) {
            val pagina = (fuenteHelix.directosSeguidos(token, userId, cursor) as? ResultadoHelix.Ok)
                ?.datos ?: return PaginasRestantes(extra, completo = false)
            extra += pagina.directos
            cursor = pagina.cursorSiguiente
            paginas++
        }
        return PaginasRestantes(extra, completo = true)
    }

    private fun List<Directo>.conPerfilesGuardados(): List<Directo> = perfiles?.completar(this) ?: this

    private fun Directo.conCacheMiniatura(bloqueCache: Long): Directo {
        val url = miniaturaUrl?.takeIf { it.isNotBlank() } ?: return this
        val separador = if ('?' in url) '&' else '?'
        val urlConParam = if ("?t=" in url || "&t=" in url) url else "$url${separador}t=$bloqueCache"
        return copy(miniaturaUrl = urlConParam)
    }

    private data class SeguidosCargados(
        val enVivo: List<Directo>,
        val completo: Boolean,
    )

    private data class PaginasRestantes(val directos: List<Directo>, val completo: Boolean)

    companion object {
        const val MAX_PAGINAS_SEGUIDOS = 5

        const val MENSAJE_ERROR_GENERICO = "No se pudieron cargar los directos. Inténtalo de nuevo."
        const val MENSAJE_LIMITE_EXCEDIDO =
            "Twitch está limitando las peticiones. Inténtalo en unos momentos."

        internal fun calcularBloqueCacheMiniatura(ahoraMs: Long): Long =
            (ahoraMs / 60_000L) / 5L
    }
}
