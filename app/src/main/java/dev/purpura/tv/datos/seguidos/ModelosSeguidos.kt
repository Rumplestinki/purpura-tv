package dev.purpura.tv.datos.seguidos

import dev.purpura.tv.datos.helix.CanalSeguido
import dev.purpura.tv.datos.helix.DirectoProgramado
import dev.purpura.tv.datos.helix.PerfilBreve
import dev.purpura.tv.datos.helix.VideoDeCanal
import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale

/** Lo que la pantalla puede mostrar de una lista de Siguiendo. */
sealed interface EstadoSeguidos<out T> {
    data object Cargando : EstadoSeguidos<Nothing>

    /** [hayMas]: quedan canales por pedir con `cargarMas`. [cargandoMas]: ya se está pidiendo la siguiente tanda. */
    data class Lista<T>(
        val elementos: List<T>,
        val hayMas: Boolean,
        val cargandoMas: Boolean = false,
    ) : EstadoSeguidos<T>

    /** Twitch contestó y de verdad no hay nada que mostrar. */
    data object Vacio : EstadoSeguidos<Nothing>

    data class Error(val mensaje: String) : EstadoSeguidos<Nothing>

    data object SinSesion : EstadoSeguidos<Nothing>
}

data class CanalSeguidoEnLista(
    val canal: CanalSeguido,
    val avatarUrl: String?,
    val esPartner: Boolean,
    val enVivo: Boolean,
    val espectadores: Int,
)

data class VideoSeguido(
    val video: VideoDeCanal,
    val avatarUrl: String?,
    val esPartner: Boolean,
)

data class ProximoSeguido(
    val programado: DirectoProgramado,
    val idCanal: String,
    val loginCanal: String,
    val nombreCanal: String,
    val avatarUrl: String?,
    val esPartner: Boolean,
)

/** Una categoría con los canales que sigues que la juegan ahora. */
data class CategoriaSeguida(
    val idCategoria: String?,
    val nombre: String,
    val caratulaUrl: String?,
    val canales: Int,
    val espectadores: Int,
)

private val MARCAS_DIACRITICAS = Regex("\\p{Mn}+")

/** Minúsculas y sin acentos, para ordenar y comparar nombres. */
internal fun claveDeNombre(texto: String): String =
    Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
        .replace(MARCAS_DIACRITICAS, "")
        .lowercase(Locale.ROOT)

/** En vivo primero, por espectadores; luego el resto por nombre sin distinguir mayúsculas ni acentos. */
internal fun ordenarCanalesSeguidos(
    canales: List<CanalSeguido>,
    enVivo: List<Directo>,
    perfiles: Map<String, PerfilBreve> = emptyMap(),
): List<CanalSeguidoEnLista> {
    val directos = enVivo.groupBy { it.login.lowercase(Locale.ROOT) }
        .mapValues { (_, repetidos) -> repetidos.maxOf { it.espectadores } }
    // La clave de nombre se calcula una vez por canal, no en cada comparación.
    return canales
        .map { canal ->
            val espectadores = directos[canal.login.lowercase(Locale.ROOT)]
            val perfil = perfiles[canal.id]
            val item = CanalSeguidoEnLista(
                canal = canal,
                avatarUrl = perfil?.avatarUrl,
                esPartner = perfil?.esPartner ?: false,
                enVivo = espectadores != null,
                espectadores = espectadores ?: 0,
            )
            item to claveDeNombre(canal.nombreVisible)
        }
        .sortedWith(
            compareByDescending<Pair<CanalSeguidoEnLista, String>> { it.first.enVivo }
                .thenByDescending { it.first.espectadores }
                .thenBy { it.second }
                .thenBy { it.first.canal.login },
        )
        .map { it.first }
}

/** Primero los que están en vivo, después los que seguiste más recientemente. */
internal fun ordenarParaTandas(canales: List<CanalSeguido>, enVivo: List<Directo>): List<CanalSeguido> {
    val logins = enVivo.mapTo(HashSet()) { it.login.lowercase(Locale.ROOT) }
    return canales
        .map { it to (it.login.lowercase(Locale.ROOT) in logins) }
        .sortedWith(
            compareByDescending<Pair<CanalSeguido, Boolean>> { it.second }
                .thenByDescending { it.first.seguidoDesde },
        )
        .map { it.first }
}

/**
 * Categorías de los [directos] de tus canales, de más a menos canales. Los directos sin categoría
 * no cuentan. [caratulas] recibe los ids de categoría y devuelve la carátula de cada uno; si falla,
 * las categorías salen sin carátula.
 */
suspend fun categoriasEnVivoSeguidas(
    directos: List<Directo>,
    despachador: CoroutineDispatcher = Dispatchers.Default,
    caratulas: suspend (List<String>) -> Map<String, String?>,
): List<CategoriaSeguida> {
    val grupos = withContext(despachador) { agrupar(directos) }
    if (grupos.isEmpty()) return emptyList()

    val ids = grupos.mapNotNull { it.id }
    val imagenes: Map<String, String?> = if (ids.isEmpty()) {
        emptyMap()
    } else {
        try {
            caratulas(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
    }
    return withContext(despachador) {
        grupos
            .map {
                CategoriaSeguida(it.id, it.nombre, it.id?.let(imagenes::get), it.logins.size, it.espectadores) to
                    claveDeNombre(it.nombre)
            }
            .sortedWith(
                compareByDescending<Pair<CategoriaSeguida, String>> { it.first.canales }
                    .thenByDescending { it.first.espectadores }
                    .thenBy { it.second },
            )
            .map { it.first }
    }
}

private class Grupo(val id: String?, val nombre: String) {
    val logins = HashSet<String>()
    var espectadores = 0
}

private fun agrupar(directos: List<Directo>): List<Grupo> {
    val grupos = LinkedHashMap<String, Grupo>()
    for (directo in directos) {
        val nombre = directo.categoria.trim()
        if (nombre.isEmpty()) continue
        val id = directo.idCategoria?.trim()?.takeIf { it.isNotEmpty() }
        val grupo = grupos.getOrPut(id?.let { "id:$it" } ?: "nombre:${claveDeNombre(nombre)}") {
            Grupo(id, nombre)
        }
        // Un canal cuenta una sola vez en cada categoría.
        if (grupo.logins.add(directo.login.lowercase(Locale.ROOT))) {
            grupo.espectadores += directo.espectadores.coerceAtLeast(0)
        }
    }
    return grupos.values.toList()
}
