package dev.purpura.tv.datos.seguidos

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.explorar.ProveedorSesionExplorar
import dev.purpura.tv.datos.helix.CanalSeguido
import dev.purpura.tv.datos.helix.DirectoProgramado
import dev.purpura.tv.datos.helix.PaginaCanalesSeguidos
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.helix.VideoDeCanal
import dev.purpura.tv.datos.helix.Vod
import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.temporal.ChronoUnit

internal val AHORA: Instant = Instant.parse("2026-12-22T12:00:00Z")

internal fun conectado(userId: String = "100") = EstadoSesion.Conectado(login = "usuario", userId = userId)

internal class SesionFalsa(
    var estado: EstadoSesion = conectado(),
    var token: String? = "token",
    private val renovados: ArrayDeque<String?> = ArrayDeque(),
) : ProveedorSesionExplorar {
    var renovaciones = 0
        private set

    override val estadoActual: EstadoSesion get() = estado

    override suspend fun tokenVigente(): String? = token

    override suspend fun renovarToken(tokenRechazado: String): String? {
        renovaciones++
        return renovados.removeFirstOrNull()
    }
}

internal class FuenteFalsa(
    var respuestaCanales: (token: String, cursor: String?) -> ResultadoHelix<PaginaCanalesSeguidos> =
        { _, _ -> ResultadoHelix.Ok(PaginaCanalesSeguidos(emptyList(), 0, null)) },
    var respuestaVideos: suspend (token: String, idCanal: String) -> ResultadoHelix<List<VideoDeCanal>> =
        { _, _ -> ResultadoHelix.Ok(emptyList()) },
    var respuestaProximos: suspend (token: String, idCanal: String) -> ResultadoHelix<List<DirectoProgramado>> =
        { _, _ -> ResultadoHelix.Ok(emptyList()) },
    /** Espera simulada de cada petición de videos o próximos, para medir cuántas van a la vez. */
    var esperaMs: Long = 0,
) : FuenteSeguidosHelix {
    val cursoresPedidos = mutableListOf<String?>()
    val canalesPedidos = mutableListOf<String>()
    var simultaneasMaximas = 0
        private set
    private var simultaneas = 0

    override suspend fun canalesSeguidos(accessToken: String, userId: String, cursor: String?) =
        respuestaCanales(accessToken, cursor).also { cursoresPedidos += cursor }

    override suspend fun videosDeCanal(accessToken: String, idCanal: String, limite: Int) =
        contando(idCanal) { respuestaVideos(accessToken, idCanal) }

    override suspend fun proximos(accessToken: String, idCanal: String) =
        contando(idCanal) { respuestaProximos(accessToken, idCanal) }

    private suspend fun <T> contando(idCanal: String, llamada: suspend () -> T): T {
        canalesPedidos += idCanal
        simultaneas++
        simultaneasMaximas = maxOf(simultaneasMaximas, simultaneas)
        try {
            if (esperaMs > 0) delay(esperaMs)
            return llamada()
        } finally {
            simultaneas--
        }
    }
}

internal fun canal(n: Int, nombre: String = "Canal $n") = CanalSeguido(
    id = n.toString(),
    login = "canal$n",
    nombreVisible = nombre,
    // Cuanto mayor es n, más reciente es el seguimiento.
    seguidoDesde = AHORA.minus(1_000, ChronoUnit.DAYS).plus(n.toLong(), ChronoUnit.MINUTES),
)

internal fun pagina(vararg canales: CanalSeguido, cursor: String? = null) =
    ResultadoHelix.Ok(PaginaCanalesSeguidos(canales.toList(), canales.size, cursor))

internal fun canalesDel(rango: IntRange) = rango.map { canal(it) }

internal fun video(id: String, idCanal: Int, creadoEn: Instant?) = VideoDeCanal(
    vod = Vod(id = id, titulo = "Video $id", miniaturaUrl = null, duracion = "1:00", fecha = "", vistas = 0),
    idCanal = idCanal.toString(),
    loginCanal = "canal$idCanal",
    nombreCanal = "Canal $idCanal",
    creadoEn = creadoEn,
)

internal fun programado(id: String, inicio: Instant) = DirectoProgramado(
    id = id,
    inicio = inicio,
    fin = inicio.plus(2, ChronoUnit.HOURS),
    titulo = "Directo $id",
    categoria = "Just Chatting",
)

internal fun directo(
    login: String,
    espectadores: Int,
    categoria: String = "Just Chatting",
    idCategoria: String? = null,
) = Directo(
    login = login,
    nombreVisible = login,
    titulo = "",
    categoria = categoria,
    espectadores = espectadores,
    idCategoria = idCategoria,
)
