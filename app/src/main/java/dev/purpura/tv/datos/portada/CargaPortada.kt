package dev.purpura.tv.datos.portada

import dev.purpura.tv.datos.explorar.RepositorioExplorar
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.ClipConIdioma
import dev.purpura.tv.datos.helix.FiltrosDirectos
import dev.purpura.tv.datos.helix.MAXIMO_HELIX
import dev.purpura.tv.datos.helix.PaginaCategorias
import dev.purpura.tv.datos.helix.PaginaDirectos
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.perfiles.PerfilesCanales
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

internal interface FuentePortadaHelix {
    /** Hasta 100 directos por página, de más a menos vistos. */
    suspend fun directos(accessToken: String, filtros: FiltrosDirectos, cursor: String?): ResultadoHelix<PaginaDirectos>
    suspend fun categoriasTop(accessToken: String): ResultadoHelix<PaginaCategorias>
    suspend fun categorias(accessToken: String, ids: List<String>, nombres: List<String>): ResultadoHelix<List<Categoria>>
    suspend fun clips(
        accessToken: String,
        idCategoria: String,
        desde: Instant,
        hasta: Instant,
    ): ResultadoHelix<List<ClipConIdioma>>
}

/** Lo que no cambia de una carga a otra: los ids de cada tema y las carátulas ya pedidas. */
internal class MemoriaCategorias {
    /** `null` hasta que Twitch conteste una vez. */
    var idsPorTema: Map<TemaPortada, Set<String>>? = null
        private set
    private var conocidas: Map<String, Categoria> = emptyMap()

    operator fun get(id: String): Categoria? = conocidas[id]

    fun recordar(categorias: List<Categoria>) {
        val base = if (conocidas.size > MAXIMO_CONOCIDAS) emptyMap() else conocidas
        conocidas = base + categorias.associateBy { it.id }
    }

    fun recordarTemas(categorias: List<Categoria>) {
        val idPorNombre = categorias.associate { normalizarEtiqueta(it.nombre) to it.id }
        idsPorTema = TemaPortada.entries.associateWith { tema ->
            tema.nombres.mapNotNullTo(LinkedHashSet()) { idPorNombre[normalizarEtiqueta(it)] }
        }
    }

    private companion object {
        const val MAXIMO_CONOCIDAS = 300
    }
}

internal class DatosCarga(
    val seguidos: List<Directo>,
    val idioma: String,
    val pais: String?,
    val categoriasPrevias: List<Categoria>,
    val ahoraMs: Long,
)

/**
 * Una carga completa de la portada, de arriba abajo. Todo lo que llega va a una bolsa común y las
 * filas se eligen de ahí; solo se pide aparte lo que falte.
 */
internal class CargaPortada(
    private val peticiones: PeticionesPortada,
    private val fuente: FuentePortadaHelix,
    private val perfiles: PerfilesCanales,
    private val memoria: MemoriaCategorias,
    private val datos: DatosCarga,
    private val publicar: (Portada) -> Unit,
) {
    private val idioma = datos.idioma
    private val clavesSeguidos = datos.seguidos.mapTo(HashSet()) { it.clave }
    private val mias = categoriasFrecuentes(datos.seguidos)
    private val idsMios = mias.take(MAXIMO_HELIX).map { it.id }
    private val bloqueCache = RepositorioExplorar.calcularBloqueCacheMiniatura(datos.ahoraMs)

    private var bolsa: List<Directo> = emptyList()
    private var paginasBolsa = 0
    private var cursorBolsa: String? = null
    private var bolsaAgotada = false
    private var globalesPedidos = false
    private var delCarrusel: Set<String> = emptySet()

    suspend fun ejecutar(): Portada {
        val arriba = conFotos(cargarPrimeraPantalla())
        publicar(arriba)

        val masVistas = peticiones.pedir { fuente.categoriasTop(it) }?.categorias.orEmpty()
        val medio = conFotos(arriba.copy(filas = arriba.filas + cargarFilasDelMedio(arriba.filas, masVistas)))
        publicar(medio)

        val clips = cargarClips(masVistas, excluidos = clavesSeguidos + clavesDe(medio.filas))
        return conFotosGuardadas(medio.copy(filas = medio.filas + listOfNotNull(clips)))
    }

    private suspend fun cargarPrimeraPantalla(): Portada {
        coroutineScope {
            launch { ampliarBolsa(PAGINAS_PRIMERA_PANTALLA) }
            if (idsMios.isNotEmpty()) launch { sumarDeCategorias(idsMios, soloIdioma = true) }
        }

        val gustarte = PlanFila(
            motivo = MotivoFila.PodrianGustarte,
            idsCategoria = idsMios.toSet(),
            alternarCategorias = true,
        )
        if (idsMios.isNotEmpty() && cuantosEnIdioma(componer(listOf(gustarte)), gustarte) < POCOS_EN_IDIOMA) {
            sumarDeCategorias(idsMios, soloIdioma = false)
        }
        if (bolsa.count { it.esDeIdioma(idioma) } < POCOS_EN_IDIOMA) sumarGlobales()

        // Antes que las filas: así no repiten lo que ya se ve en el carrusel.
        val destacados = elegirDestacados(bolsa, idsMios.toSet(), idioma, clavesSeguidos)
        delCarrusel = destacados.mapTo(HashSet()) { it.clave }
        val filas = filasConPais(gustarte)
            ?: componer(
                listOf(
                    gustarte,
                    PlanFila(MotivoFila.EnTuIdioma(idioma), soloIdioma = true, acepta = { true }),
                ),
            )
        return Portada(destacados = destacados, filas = filas)
    }

    /** `null` si el país no tiene tabla o no llega al mínimo ni con toda la bolsa. */
    private suspend fun filasConPais(gustarte: PlanFila): List<FilaPortada>? {
        val pais = datos.pais ?: return null
        val etiquetas = etiquetasDePais(pais).ifEmpty { return null }
        val planPais = PlanFila(
            motivo = MotivoFila.DeTuPais(pais),
            soloIdioma = true,
            acepta = { esDePais(it, etiquetas) },
        )
        fun filas() = componer(listOf(gustarte, planPais)).takeIf { filas -> filas.any { it.motivo == planPais.motivo } }
        ampliarBolsa(MAXIMO_PAGINAS_BOLSA) { filas() != null }
        return filas()
    }

    private suspend fun cargarFilasDelMedio(
        arriba: List<FilaPortada>,
        masVistas: List<Categoria>,
    ): List<FilaPortada> {
        val usados = clavesDe(arriba)
        val drops = PlanFila(MotivoFila.Drops, acepta = ::tieneDrops)
        ampliarBolsa(PAGINAS_BOLSA)
        ampliarBolsa(MAXIMO_PAGINAS_BOLSA) {
            cuantosEnIdioma(componer(listOf(drops), usados), drops) >= POCOS_EN_IDIOMA
        }
        memoria.recordar(masVistas)
        completarMemoria()

        val conFila = elegirCategoriasConFila(datos.categoriasPrevias, mias, masVistas, FILAS_DE_CATEGORIA)
        val deCategoria = conFila.map { categoria ->
            PlanFila(MotivoFila.DeCategoria(memoria[categoria.id] ?: categoria), setOf(categoria.id))
        }
        val deTema = memoria.idsPorTema.orEmpty()
            .filterValues { it.isNotEmpty() }
            .map { (tema, ids) -> PlanFila(MotivoFila.DeTema(tema), ids) }
        val porCategoria = intercalar(deCategoria, deTema)
        val tendencia = PlanFila(MotivoFila.EnTendencia, acepta = { true })
        val planes = listOf(drops) + porCategoria + tendencia

        pedirLoQueFalte(planes, porCategoria, usados)
        if (planesCortos(planes, listOf(drops, tendencia), usados).isNotEmpty()) sumarGlobales()

        val filas = componer(planes, usados)
        val (filasDeCategoria, otras) = filas
            .filter { it.motivo != MotivoFila.Drops }
            .partition { it.motivo is MotivoFila.DeCategoria }
        return listOfNotNull(filaDeCategorias(masVistas)) +
            filas.filter { it.motivo == MotivoFila.Drops } +
            // Otra vez: si una fila de en medio no salió, dos de categoría podrían quedar juntas.
            intercalar(filasDeCategoria, otras)
    }

    /** Una petición en tu idioma para todas las filas cortas y otra, sin idioma, por cada una que siga corta. */
    private suspend fun pedirLoQueFalte(planes: List<PlanFila>, porCategoria: List<PlanFila>, usados: Set<String>) {
        val ids = planesCortos(planes, porCategoria, usados).flatMap { it.idsCategoria }.distinct()
        if (ids.isEmpty()) return
        sumarDeCategorias(ids.take(MAXIMO_HELIX), soloIdioma = true)
        for (plan in planesCortos(planes, porCategoria, usados)) {
            sumarDeCategorias(plan.idsCategoria.toList(), soloIdioma = false)
        }
    }

    private fun planesCortos(planes: List<PlanFila>, revisar: List<PlanFila>, usados: Set<String>): List<PlanFila> {
        val filas = componer(planes, usados)
        return revisar.filter { cuantosEnIdioma(filas, it) < POCOS_EN_IDIOMA }
    }

    private fun filaDeCategorias(masVistas: List<Categoria>): FilaPortada? =
        (mias + masVistas)
            .distinctBy { it.id }
            .take(MAXIMO_POR_FILA)
            .map { memoria[it.id] ?: it }
            .takeIf { it.size >= MINIMO_POR_FILA }
            ?.let { FilaPortada.DeCategorias(MotivoFila.CategoriasParaTi, it) }

    /** Los ids de los temas (una vez) y las carátulas de tus categorías, en la misma petición. */
    private suspend fun completarMemoria() {
        val nombres = if (memoria.idsPorTema == null) TemaPortada.entries.flatMap { it.nombres } else emptyList()
        val ids = mias.take(MAXIMO_POR_FILA).map { it.id }.filter { memoria[it] == null }
        if (nombres.isEmpty() && ids.isEmpty()) return
        val categorias = peticiones.pedir { fuente.categorias(it, ids, nombres) } ?: return
        memoria.recordar(categorias)
        if (nombres.isNotEmpty()) memoria.recordarTemas(categorias)
    }

    private suspend fun cargarClips(masVistas: List<Categoria>, excluidos: Set<String>): FilaPortada? {
        val hasta = Instant.ofEpochMilli(datos.ahoraMs)
        val clips = (mias + masVistas).distinctBy { it.id }.take(CATEGORIAS_CON_CLIPS).flatMap { categoria ->
            peticiones.pedir { fuente.clips(it, categoria.id, hasta - VENTANA_CLIPS, hasta) }.orEmpty()
        }
        if (clips.isEmpty() || peticiones.corte != null) return null

        val canales = clips
            .sortedWith(
                compareByDescending<ClipConIdioma> { it.idioma.equals(idioma, ignoreCase = true) }
                    .thenByDescending { it.clip.clip.vistas },
            )
            .map { it.clip.idCanal }
            .distinct()
            .take(MAXIMO_HELIX)
        val perfilesClips = perfiles.obtener(peticiones.token, canales)
        if (perfilesClips.isEmpty()) peticiones.anotarFallo()
        return elegirClips(clips, perfilesClips, idioma, excluidos)
            .takeIf { it.size >= MINIMO_POR_FILA }
            ?.let { FilaPortada.DeClips(MotivoFila.ClipsPopulares, it) }
    }

    /** Pide páginas de tu idioma hasta tener [hasta] en total o hasta que [basta]. */
    private suspend fun ampliarBolsa(hasta: Int, basta: () -> Boolean = { false }) {
        while (paginasBolsa < hasta && !bolsaAgotada && !basta()) {
            val cursor = cursorBolsa
            val pagina = peticiones.pedir { fuente.directos(it, FiltrosDirectos(idiomas = listOf(idioma)), cursor) }
            paginasBolsa++
            cursorBolsa = pagina?.cursorSiguiente
            bolsaAgotada = cursorBolsa == null || cursorBolsa == cursor
            sumar(pagina)
        }
    }

    private suspend fun sumarDeCategorias(ids: List<String>, soloIdioma: Boolean) {
        val filtros = FiltrosDirectos(
            idsCategoria = ids,
            idiomas = if (soloIdioma) listOf(idioma) else emptyList(),
        )
        sumar(peticiones.pedir { fuente.directos(it, filtros, cursor = null) })
    }

    private suspend fun sumarGlobales() {
        if (globalesPedidos) return
        globalesPedidos = true
        sumar(peticiones.pedir { fuente.directos(it, FiltrosDirectos(), cursor = null) })
    }

    private fun sumar(pagina: PaginaDirectos?) {
        if (pagina != null) bolsa = ordenarBolsa(bolsa + pagina.directos)
    }

    private fun componer(planes: List<PlanFila>, usados: Set<String> = emptySet()) =
        componerFilas(bolsa, planes, idioma, excluidos = clavesSeguidos + usados, delCarrusel = delCarrusel)

    private fun cuantosEnIdioma(filas: List<FilaPortada.DeDirectos>, plan: PlanFila): Int =
        filas.firstOrNull { it.motivo == plan.motivo }?.directos?.count { it.esDeIdioma(idioma) } ?: 0

    private suspend fun conFotos(portada: Portada): Portada {
        val directos = portada.destacados +
            portada.filas.filterIsInstance<FilaPortada.DeDirectos>().flatMap { it.directos }
        // Tras un corte ya no se pide nada: valen las fotos que haya en memoria.
        if (peticiones.corte == null) perfiles.preparar(peticiones.token, directos)
        return conFotosGuardadas(portada)
    }

    private fun conFotosGuardadas(portada: Portada): Portada = Portada(
        destacados = terminar(portada.destacados),
        filas = portada.filas.map { fila ->
            if (fila is FilaPortada.DeDirectos) fila.copy(directos = terminar(fila.directos)) else fila
        },
    )

    private fun terminar(directos: List<Directo>): List<Directo> =
        perfiles.completar(directos).map { it.conCacheMiniatura() }

    private fun Directo.conCacheMiniatura(): Directo {
        val url = miniaturaUrl?.takeIf { it.isNotBlank() } ?: return this
        if ("?t=" in url || "&t=" in url) return this
        return copy(miniaturaUrl = "$url${if ('?' in url) '&' else '?'}t=$bloqueCache")
    }

    private companion object {
        const val PAGINAS_PRIMERA_PANTALLA = 2
        const val PAGINAS_BOLSA = 3
        const val MAXIMO_PAGINAS_BOLSA = 5
        const val FILAS_DE_CATEGORIA = 3
        const val CATEGORIAS_CON_CLIPS = 4
        val VENTANA_CLIPS: Duration = Duration.ofHours(24)
    }
}
