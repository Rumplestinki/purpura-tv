package dev.purpura.tv.datos.portada

import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.ClipConIdioma
import dev.purpura.tv.datos.helix.PerfilBreve
import dev.purpura.tv.datos.modelo.Directo
import java.util.Locale

// Reglas de la portada sin red ni estado.

internal const val MAXIMO_POR_FILA = 20
internal const val MINIMO_POR_FILA = 4
internal const val MAXIMO_DESTACADOS = 6
private const val MAXIMO_DESTACADOS_POR_CATEGORIA = 2

/** Con menos directos que estos en tu idioma, la fila se completa con otros idiomas. */
internal const val POCOS_EN_IDIOMA = 10

/** «DropsActivados», «DropsEnabled», «DropsAtivados», «DropsON»…, ya normalizadas. */
private val ETIQUETA_DROPS = Regex("(twitch)?drops?(on|enabled|(activ|ativ|aktiv|habilitad)\\w*)?")

/** Identifica un canal al buscar repetidos. */
internal fun claveCanal(login: String): String = login.lowercase(Locale.ROOT)
internal val Directo.clave: String get() = claveCanal(login)

internal fun Directo.esDeIdioma(idioma: String): Boolean = this.idioma.equals(idioma, ignoreCase = true)

/** Qué directos caben en una fila. Con [soloIdioma] nunca se completa con otros idiomas. */
internal class PlanFila(
    val motivo: MotivoFila,
    val idsCategoria: Set<String> = emptySet(),
    val soloIdioma: Boolean = false,
    val alternarCategorias: Boolean = false,
    val acepta: (Directo) -> Boolean = { it.idCategoria in idsCategoria },
)

/** Más vistos primero y sin canales repetidos. */
internal fun ordenarBolsa(directos: List<Directo>): List<Directo> =
    directos.distinctBy { it.clave }.sortedByDescending { it.espectadores }

/**
 * Llena los [planes] en orden desde la [bolsa]. Un canal va a la primera fila que lo acepta, nunca a
 * dos, y los [excluidos] a ninguna. La fila que no llega a [MINIMO_POR_FILA] no sale ni gasta canales.
 *
 * Los [delCarrusel] ya se ven arriba: solo completan, al final, una fila que sin ellos no saldría.
 */
internal fun componerFilas(
    bolsa: List<Directo>,
    planes: List<PlanFila>,
    idioma: String,
    excluidos: Set<String>,
    delCarrusel: Set<String> = emptySet(),
): List<FilaPortada.DeDirectos> {
    val usados = excluidos.toMutableSet()
    return planes.mapNotNull { plan ->
        val directos = elegirDirectos(bolsa, plan, idioma, usados, delCarrusel)
        if (directos.size < MINIMO_POR_FILA) return@mapNotNull null
        directos.mapTo(usados) { it.clave }
        FilaPortada.DeDirectos(plan.motivo, directos)
    }
}

private fun elegirDirectos(
    bolsa: List<Directo>,
    plan: PlanFila,
    idioma: String,
    usados: Set<String>,
    delCarrusel: Set<String>,
): List<Directo> {
    val (repetidos, libres) = bolsa
        .filter { it.clave !in usados && plan.acepta(it) }
        .partition { it.clave in delCarrusel }
    return completarHastaMinimo(
        propios = ordenarParaFila(libres, plan, idioma).take(MAXIMO_POR_FILA),
        repetidos = ordenarParaFila(repetidos, plan, idioma),
    )
}

private fun ordenarParaFila(directos: List<Directo>, plan: PlanFila, idioma: String): List<Directo> {
    val (enIdioma, otros) = directos.partition { it.esDeIdioma(idioma) }
    val propios = if (plan.alternarCategorias) alternarPorCategoria(enIdioma) else enIdioma
    return if (plan.soloIdioma || propios.size >= POCOS_EN_IDIOMA) propios else propios + otros
}

private fun completarHastaMinimo(propios: List<Directo>, repetidos: List<Directo>): List<Directo> =
    propios + repetidos.take((MINIMO_POR_FILA - propios.size).coerceAtLeast(0))

/** El primero de cada categoría, luego el segundo de cada una…, para que ninguna llene la fila. */
internal fun alternarPorCategoria(directos: List<Directo>): List<Directo> =
    directos.groupBy { it.idCategoria }.values
        .flatMap { grupo -> grupo.withIndex() }
        .sortedBy { it.index }
        .map { it.value }

/** Tus categorías en tu idioma; si no llenan el carrusel, tu idioma y al final lo demás. */
internal fun elegirDestacados(
    bolsa: List<Directo>,
    idsMios: Set<String>,
    idioma: String,
    excluidos: Set<String>,
): List<Directo> {
    val porCategoria = HashMap<String?, Int>()
    return bolsa
        .filter { it.clave !in excluidos }
        .sortedBy { (if (it.esDeIdioma(idioma)) 0 else 2) + (if (it.idCategoria in idsMios) 0 else 1) }
        .filter { directo ->
            val cuantos = (porCategoria[directo.idCategoria] ?: 0) + 1
            porCategoria[directo.idCategoria] = cuantos
            cuantos <= MAXIMO_DESTACADOS_POR_CATEGORIA
        }
        .take(MAXIMO_DESTACADOS)
}

/** Categorías que juegan ahora los canales seguidos, de más a menos canales. */
internal fun categoriasFrecuentes(seguidos: List<Directo>): List<Categoria> =
    seguidos
        .distinctBy { it.clave }
        .filter { it.idCategoria != null && it.categoria.isNotBlank() }
        .groupBy { it.idCategoria.orEmpty() }
        .entries
        .sortedWith(
            compareByDescending<Map.Entry<String, List<Directo>>> { it.value.size }
                .thenByDescending { (_, canales) -> canales.sumOf { it.espectadores.toLong() } },
        )
        .map { (id, canales) -> Categoria(id = id, nombre = canales.first().categoria, caratulaUrl = null) }

/** Las que ya tenían fila siguen mientras sean tuyas; así un refresco no cambia unas por otras. */
internal fun elegirCategoriasConFila(
    previas: List<Categoria>,
    mias: List<Categoria>,
    masVistas: List<Categoria>,
    maximo: Int,
): List<Categoria> {
    val idsMios = mias.mapTo(HashSet()) { it.id }
    return (previas.filter { mias.isEmpty() || it.id in idsMios } + mias + masVistas)
        .distinctBy { it.id }
        .take(maximo)
}

/** Reparte las filas de [categorias] entre las [otras], empezando por una de categoría. */
internal fun <T> intercalar(categorias: List<T>, otras: List<T>): List<T> =
    categorias.flatMapIndexed { i, fila -> listOfNotNull(fila, otras.getOrNull(i)) } +
        otras.drop(categorias.size)

internal fun tieneDrops(directo: Directo): Boolean =
    directo.etiquetas.any { ETIQUETA_DROPS.matches(normalizarEtiqueta(it)) }

internal fun esDePais(directo: Directo, etiquetasPais: Set<String>): Boolean =
    directo.etiquetas.any { normalizarEtiqueta(it) in etiquetasPais }

/** Uno por canal, por vistas y con tu idioma delante. Sin perfil no hay login y el clip no sale. */
internal fun elegirClips(
    clips: List<ClipConIdioma>,
    perfiles: Map<String, PerfilBreve>,
    idioma: String,
    excluidos: Set<String>,
): List<ClipPortada> {
    val (enIdioma, otros) = clips
        .sortedByDescending { it.clip.clip.vistas }
        .distinctBy { it.clip.idCanal }
        .filter { perfiles[it.clip.idCanal]?.let { perfil -> claveCanal(perfil.login) !in excluidos } == true }
        .partition { it.idioma.equals(idioma, ignoreCase = true) }
    return (if (enIdioma.size >= POCOS_EN_IDIOMA) enIdioma else enIdioma + otros)
        .take(MAXIMO_POR_FILA)
        .mapNotNull { (clip, _) ->
            val perfil = perfiles[clip.idCanal] ?: return@mapNotNull null
            ClipPortada(
                clip = clip.clip,
                idCanal = clip.idCanal,
                loginCanal = perfil.login,
                nombreCanal = clip.nombreCanal.ifEmpty { perfil.login },
                avatarUrl = perfil.avatarUrl,
                esPartner = perfil.esPartner,
            )
        }
}

internal fun clavesDe(filas: List<FilaPortada>): Set<String> = filas.flatMapTo(HashSet()) { fila ->
    when (fila) {
        is FilaPortada.DeDirectos -> fila.directos.map { it.clave }
        is FilaPortada.DeClips -> fila.clips.map { claveCanal(it.loginCanal) }
        is FilaPortada.DeCategorias -> emptyList()
    }
}

/**
 * Pone la carga [nueva] sobre la [previa]: cada fila sigue en su sitio y las que no estaban van al
 * final. Si la carga tuvo fallos ([conservar]), las filas que no llegaron se quedan como estaban,
 * sin los canales que ahora salen en otra ni los [seguidos]; los del carrusel, solo si hacen falta.
 */
internal fun fusionarPortadas(
    previa: Portada?,
    nueva: Portada,
    conservar: Boolean,
    seguidos: Set<String>,
): Portada {
    if (previa == null) return nueva
    val nuevas = nueva.filas.associateBy { it.id }
    val ocupados = clavesDe(nueva.filas) + seguidos
    val destacados = nueva.destacados.ifEmpty {
        if (conservar) previa.destacados.filter { it.clave !in seguidos } else emptyList()
    }
    val delCarrusel = destacados.mapTo(HashSet()) { it.clave }
    val enSuSitio = previa.filas.mapNotNull { fila ->
        nuevas[fila.id] ?: if (conservar) fila.sinCanales(ocupados, delCarrusel) else null
    }
    val idsPrevios = previa.filas.mapTo(HashSet()) { it.id }
    return Portada(
        destacados = destacados,
        filas = enSuSitio + nueva.filas.filter { it.id !in idsPrevios },
    )
}

private fun FilaPortada.sinCanales(claves: Set<String>, delCarrusel: Set<String>): FilaPortada? = when (this) {
    is FilaPortada.DeCategorias -> this
    is FilaPortada.DeDirectos -> {
        val (repetidos, propios) = directos.filter { it.clave !in claves }.partition { it.clave in delCarrusel }
        copy(directos = completarHastaMinimo(propios, repetidos)).takeIf { it.directos.size >= MINIMO_POR_FILA }
    }
    is FilaPortada.DeClips -> copy(clips = clips.filter { claveCanal(it.loginCanal) !in claves })
        .takeIf { it.clips.size >= MINIMO_POR_FILA }
}
