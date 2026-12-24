package dev.purpura.tv.datos.catalogo

import dev.purpura.tv.datos.explorar.RepositorioExplorar
import dev.purpura.tv.datos.explorar.ResultadoExplorar
import dev.purpura.tv.datos.helix.FiltrosDirectos
import dev.purpura.tv.datos.helix.PaginaCategorias
import dev.purpura.tv.datos.helix.PaginaDirectos
import dev.purpura.tv.datos.modelo.Directo

internal interface FuenteCatalogoWeb {
    suspend fun categorias(filtro: FiltroCategorias): List<CategoriaCatalogo>?
    suspend fun etiquetas(): List<EtiquetaCatalogo>?
    suspend fun directos(filtro: FiltroDirectos): List<Directo>?
}

internal interface FuenteCatalogoHelix {
    suspend fun categorias(cursor: String?): ResultadoExplorar<PaginaCategorias>
    suspend fun directos(filtros: FiltrosDirectos, cursor: String?): ResultadoExplorar<PaginaDirectos>
}

/**
 * Lo que muestra Explorar. La primera página sale de la web (espectadores, etiquetas y filtros) y,
 * si Helix sabe aplicar los mismos filtros, las siguientes salen de él sin repetir lo ya mostrado.
 *
 * Si la web falla, todo sale de Helix, `filtrosDisponibles` dice qué filtros quedan y la web
 * descansa [PAUSA_TRAS_FALLO_MS]. Conviene una sola instancia: guarda esa pausa y una caché corta.
 */
class RepositorioCatalogo internal constructor(
    private val web: FuenteCatalogoWeb,
    private val helix: FuenteCatalogoHelix,
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
    private val relojMs: () -> Long = { System.nanoTime() / NANOS_POR_MS },
) {
    constructor(clienteWeb: ClienteCatalogoWeb, repositorioExplorar: RepositorioExplorar) : this(
        web = object : FuenteCatalogoWeb {
            override suspend fun categorias(filtro: FiltroCategorias) = clienteWeb.categorias(filtro)
            override suspend fun etiquetas() = clienteWeb.etiquetas()
            override suspend fun directos(filtro: FiltroDirectos) = clienteWeb.directos(filtro)
        },
        helix = object : FuenteCatalogoHelix {
            override suspend fun categorias(cursor: String?) = repositorioExplorar.categoriasTop(cursor)

            override suspend fun directos(filtros: FiltrosDirectos, cursor: String?) =
                repositorioExplorar.directosFiltrados(filtros, cursor)
        },
    )

    private class Guardado(val enMs: Long, val elementos: List<Any>)

    private val candado = Any()
    private val cache = LinkedHashMap<Any, Guardado>()
    private var webEnPausaHastaMs: Long? = null

    /** Para la primera página, sin [cursor]; para seguir, el de la página anterior y el mismo filtro. */
    suspend fun categorias(
        filtro: FiltroCategorias = FiltroCategorias(),
        cursor: CursorCatalogo? = null,
    ): ResultadoExplorar<PaginaCatalogo<CategoriaCatalogo>> = cargar(
        cursor = cursor,
        continuaEnHelix = filtro.estaVacio,
        filtrosSinWeb = FiltrosDisponibles.NINGUNO,
        clave = { it.id },
        pedirWeb = { desdeWeb(filtro) { web.categorias(filtro) } },
        pedirHelix = { cursorHelix ->
            helix.categorias(cursorHelix).mapearOk { pagina ->
                pagina.categorias.map { CategoriaCatalogo(it.id, it.nombre, it.caratulaUrl) } to
                    pagina.cursorSiguiente
            }
        },
    )

    /** Mismo uso que [categorias]. */
    suspend fun directos(
        filtro: FiltroDirectos = FiltroDirectos(),
        cursor: CursorCatalogo? = null,
    ): ResultadoExplorar<PaginaCatalogo<Directo>> = cargar(
        cursor = cursor,
        continuaEnHelix = filtro.loCubreHelix,
        filtrosSinWeb = FiltrosDisponibles.SOLO_IDIOMA,
        clave = { it.login.lowercase() },
        pedirWeb = {
            desdeWeb(filtro) { web.directos(filtro)?.map { it.conMiniaturaFresca() } }
        },
        pedirHelix = { cursorHelix ->
            helix.directos(filtro.paraHelix(), cursorHelix).mapearOk { pagina ->
                pagina.directos to pagina.cursorSiguiente
            }
        },
    )

    /** Etiquetas para filtrar categorías, por orden alfabético; vacía si la web no está disponible. */
    suspend fun etiquetas(): List<EtiquetaCatalogo> =
        desdeWeb(CLAVE_ETIQUETAS) { web.etiquetas()?.sortedBy { it.nombre.lowercase() } }.orEmpty()

    private suspend fun <T : Any> cargar(
        cursor: CursorCatalogo?,
        continuaEnHelix: Boolean,
        filtrosSinWeb: FiltrosDisponibles,
        clave: (T) -> String,
        pedirWeb: suspend () -> List<T>?,
        pedirHelix: suspend (String?) -> ResultadoExplorar<Pair<List<T>, String?>>,
    ): ResultadoExplorar<PaginaCatalogo<T>> {
        if (cursor != null) return seguirEnHelix(cursor, clave, pedirHelix)

        val deWeb = pedirWeb()
        if (deWeb != null) {
            val siguiente = if (continuaEnHelix && deWeb.isNotEmpty()) {
                CursorCatalogo(null, deWeb.mapTo(HashSet(), clave), filtrosDisponibles = FiltrosDisponibles.TODOS)
            } else {
                null
            }
            return ResultadoExplorar.Ok(PaginaCatalogo(deWeb, siguiente, filtrosDisponibles = FiltrosDisponibles.TODOS))
        }

        val inicio = CursorCatalogo(null, emptySet(), filtrosDisponibles = filtrosSinWeb)
        val deHelix = seguirEnHelix(inicio, clave, pedirHelix)
        // Si tampoco responde Helix, lo que falla es la conexión: al reintentar se prueba la web.
        if (deHelix is ResultadoExplorar.Error) synchronized(candado) { webEnPausaHastaMs = null }
        return deHelix
    }

    /** Las primeras páginas de Helix repiten lo que ya dio la web: avanza hasta encontrar algo nuevo. */
    private suspend fun <T : Any> seguirEnHelix(
        desde: CursorCatalogo,
        clave: (T) -> String,
        pedirHelix: suspend (String?) -> ResultadoExplorar<Pair<List<T>, String?>>,
    ): ResultadoExplorar<PaginaCatalogo<T>> {
        var cursorHelix = desde.cursorHelix
        var nuevos = emptyList<T>()
        var paginas = 0
        do {
            val (elementos, siguiente) = when (val resultado = pedirHelix(cursorHelix)) {
                is ResultadoExplorar.Ok -> resultado.datos
                is ResultadoExplorar.Error -> return resultado
                ResultadoExplorar.SinSesion -> return ResultadoExplorar.SinSesion
                ResultadoExplorar.SesionCaducada -> return ResultadoExplorar.SesionCaducada
            }
            nuevos = elementos.filter { clave(it) !in desde.clavesVistas }.distinctBy(clave)
            cursorHelix = siguiente?.takeIf { it.isNotBlank() }
            paginas++
        } while (nuevos.isEmpty() && cursorHelix != null && paginas < MAX_PAGINAS_SEGUIDAS)

        val cursorSiguiente = cursorHelix?.let {
            CursorCatalogo(it, desde.clavesVistas + nuevos.map(clave), desde.filtrosDisponibles)
        }
        return ResultadoExplorar.Ok(PaginaCatalogo(nuevos, cursorSiguiente, desde.filtrosDisponibles))
    }

    /** Caché, y web si no está en pausa. `null` si la web no está disponible. */
    private suspend fun <T : Any> desdeWeb(clave: Any, pedir: suspend () -> List<T>?): List<T>? {
        synchronized(candado) {
            val ahora = relojMs()
            cache[clave]?.takeIf { ahora - it.enMs < DURACION_CACHE_MS }?.let {
                @Suppress("UNCHECKED_CAST") // Cada tipo de clave guarda siempre el mismo tipo de lista.
                return it.elementos as List<T>
            }
            if (webEnPausaHastaMs?.let { ahora < it } == true) return null
        }

        val elementos = pedir()
        synchronized(candado) {
            val ahora = relojMs()
            if (elementos == null) {
                webEnPausaHastaMs = ahora + PAUSA_TRAS_FALLO_MS
            } else {
                webEnPausaHastaMs = null
                cache.remove(clave)
                cache[clave] = Guardado(ahora, elementos)
                while (cache.size > MAX_LISTAS_EN_CACHE) cache.remove(cache.keys.first())
            }
        }
        return elementos
    }

    private fun FiltroDirectos.paraHelix() = FiltrosDirectos(
        idsCategoria = listOfNotNull(idCategoria?.takeIf { it.isNotBlank() }),
        idiomas = listOfNotNull(idioma?.codigoHelix),
    )

    private fun Directo.conMiniaturaFresca(): Directo {
        val url = miniaturaUrl ?: return this
        val bloque = RepositorioExplorar.calcularBloqueCacheMiniatura(ahoraMs())
        val separador = if ('?' in url) '&' else '?'
        return copy(miniaturaUrl = "$url${separador}t=$bloque")
    }

    private inline fun <T, R> ResultadoExplorar<T>.mapearOk(
        transformar: (T) -> R,
    ): ResultadoExplorar<R> = when (this) {
        is ResultadoExplorar.Ok -> ResultadoExplorar.Ok(transformar(datos))
        ResultadoExplorar.SinSesion -> ResultadoExplorar.SinSesion
        ResultadoExplorar.SesionCaducada -> ResultadoExplorar.SesionCaducada
        is ResultadoExplorar.Error -> this
    }

    companion object {
        internal const val PAUSA_TRAS_FALLO_MS = 5 * 60_000L
        internal const val DURACION_CACHE_MS = 60_000L
        internal const val MAX_LISTAS_EN_CACHE = 6
        internal const val MAX_PAGINAS_SEGUIDAS = 5
        private const val CLAVE_ETIQUETAS = "etiquetas"
        private const val NANOS_POR_MS = 1_000_000L
    }
}
