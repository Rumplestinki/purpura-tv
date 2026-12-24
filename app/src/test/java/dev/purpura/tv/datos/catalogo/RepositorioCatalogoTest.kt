package dev.purpura.tv.datos.catalogo

import dev.purpura.tv.datos.explorar.ResultadoExplorar
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.FiltrosDirectos
import dev.purpura.tv.datos.helix.PaginaCategorias
import dev.purpura.tv.datos.helix.PaginaDirectos
import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositorioCatalogoTest {

    private val web = WebFalsa()
    private val helix = HelixFalso()
    private var reloj = 0L
    private val repositorio = RepositorioCatalogo(web, helix, ahoraMs = { 600_000L }, relojMs = { reloj })

    private fun <T> ResultadoExplorar<T>.ok(): T = (this as ResultadoExplorar.Ok).datos

    @Test
    fun primeraPaginaSaleDeLaWebConFiltrosDisponibles() = runTest {
        web.categorias = listOf(categoria("1", 50))

        val pagina = repositorio.categorias().ok()

        assertEquals(listOf(categoria("1", 50)), pagina.elementos)
        assertEquals(FiltrosDisponibles.TODOS, pagina.filtrosDisponibles)
        assertEquals(0, helix.cursoresCategorias.size)
    }

    @Test
    fun cursorSigueEnHelixSaltandoLoYaMostrado() = runTest {
        web.categorias = listOf(categoria("1", 50), categoria("2", 40))
        helix.categorias = mapOf(
            null to paginaHelix("a", "1", "2"),
            "a" to paginaHelix("b", "2", "3"),
            "b" to paginaHelix(null, "3", "4"),
        )

        val primera = repositorio.categorias().ok()
        val segunda = repositorio.categorias(cursor = primera.cursorSiguiente).ok()
        val tercera = repositorio.categorias(cursor = segunda.cursorSiguiente).ok()

        assertEquals(listOf("3"), segunda.elementos.map { it.id })
        assertNull(segunda.elementos.single().espectadores)
        assertEquals(FiltrosDisponibles.TODOS, segunda.filtrosDisponibles)
        assertEquals(listOf("4"), tercera.elementos.map { it.id })
        assertNull(tercera.cursorSiguiente)
        assertEquals(listOf(null, "a", "b"), helix.cursoresCategorias)
        assertEquals(1, web.llamadas)
    }

    @Test
    fun etiquetasYOrdenNoContinuanPorqueHelixNoLosSabeAplicar() = runTest {
        web.categorias = listOf(categoria("1", 50))
        web.directos = listOf(directo("canal_a"))

        val filtro = FiltroCategorias(listOf(GrupoCategorias.IRL.idEtiqueta))
        assertNull(repositorio.categorias(filtro).ok().cursorSiguiente)
        assertEquals(filtro, web.ultimoFiltro)
        assertNull(repositorio.directos(FiltroDirectos(orden = OrdenDirectos.RECIENTES)).ok().cursorSiguiente)
        assertNull(repositorio.directos(FiltroDirectos(etiqueta = "Español")).ok().cursorSiguiente)
        assertNull(
            repositorio.directos(
                FiltroDirectos(idioma = IdiomaDirecto.ESPANOL, orden = OrdenDirectos.MENOS_ESPECTADORES),
            ).ok().cursorSiguiente,
        )
        assertNotNull(repositorio.directos(FiltroDirectos(idCategoria = "1")).ok().cursorSiguiente)
    }

    @Test
    fun siLaWebFallaUsaHelixSinFiltrosYNoInsisteHastaPasarLaPausa() = runTest {
        web.categorias = null
        helix.categorias = mapOf(
            null to paginaHelix("a", "1"),
            "a" to paginaHelix(null, "2"),
        )

        val primera = repositorio.categorias().ok()
        val segunda = repositorio.categorias(cursor = primera.cursorSiguiente).ok()
        repositorio.directos()

        assertEquals(FiltrosDisponibles.NINGUNO, primera.filtrosDisponibles)
        assertEquals(FiltrosDisponibles.NINGUNO, segunda.filtrosDisponibles)
        assertEquals(listOf("1", "2"), (primera.elementos + segunda.elementos).map { it.id })
        assertTrue(repositorio.etiquetas().isEmpty())
        assertEquals(1, web.llamadas)

        reloj = RepositorioCatalogo.PAUSA_TRAS_FALLO_MS
        web.categorias = listOf(categoria("1", 50))
        assertEquals(FiltrosDisponibles.TODOS, repositorio.categorias().ok().filtrosDisponibles)
        assertEquals(2, web.llamadas)
    }

    @Test
    fun sinConexionAlReintentarVuelveAProbarLaWeb() = runTest {
        web.categorias = null
        helix.error = ResultadoExplorar.Error("sin red")

        assertEquals(ResultadoExplorar.Error("sin red"), repositorio.categorias())

        web.categorias = listOf(categoria("1", 50))
        assertEquals(FiltrosDisponibles.TODOS, repositorio.categorias().ok().filtrosDisponibles)
    }

    @Test
    fun laCacheEvitaRepetirCaducaYEstaAcotada() = runTest {
        web.categorias = listOf(categoria("1", 50))

        repositorio.categorias()
        repositorio.categorias()
        assertEquals(1, web.llamadas)

        reloj = RepositorioCatalogo.DURACION_CACHE_MS
        repositorio.categorias()
        assertEquals(2, web.llamadas)

        repeat(RepositorioCatalogo.MAX_LISTAS_EN_CACHE) { repositorio.categorias(FiltroCategorias(listOf("t$it"))) }
        val antes = web.llamadas
        repositorio.categorias()
        assertEquals(antes + 1, web.llamadas)
    }

    @Test
    fun directosDeLaWebRefrescanMiniaturaYSiguenEnHelix() = runTest {
        web.directos = listOf(directo("canal_a", "https://img.example/a.jpg"))
        helix.directos = PaginaDirectos(listOf(directo("Canal_A"), directo("canal_b")), null)

        val primera = repositorio.directos().ok()
        val segunda = repositorio.directos(cursor = primera.cursorSiguiente).ok()

        assertEquals("https://img.example/a.jpg?t=2", primera.elementos.single().miniaturaUrl)
        assertEquals(listOf("canal_b"), segunda.elementos.map { it.login })
    }

    @Test
    fun elIdiomaContinuaEnHelixSinRepetidos() = runTest {
        val filtro = FiltroDirectos(idCategoria = "1", idioma = IdiomaDirecto.ESPANOL)
        val filtrosHelix = FiltrosDirectos(idsCategoria = listOf("1"), idiomas = listOf("es"))
        web.directos = listOf(directo("canal_a"), directo("canal_b"))
        helix.directos = PaginaDirectos(listOf(directo("canal_b"), directo("canal_c")), "a")
        helix.directosSiguientes = PaginaDirectos(listOf(directo("canal_c"), directo("canal_d")), null)

        val primera = repositorio.directos(filtro).ok()
        val segunda = repositorio.directos(filtro, primera.cursorSiguiente).ok()
        val tercera = repositorio.directos(filtro, segunda.cursorSiguiente).ok()

        assertEquals(listOf("canal_c"), segunda.elementos.map { it.login })
        assertEquals(listOf("canal_d"), tercera.elementos.map { it.login })
        assertEquals(FiltrosDisponibles.TODOS, tercera.filtrosDisponibles)
        assertNull(tercera.cursorSiguiente)
        assertEquals(listOf(filtrosHelix to null, filtrosHelix to "a"), helix.peticionesDirectos)
    }

    @Test
    fun conLaWebCaidaElIdiomaSigueFuncionando() = runTest {
        val filtro = FiltroDirectos(
            idioma = IdiomaDirecto.ESPANOL,
            etiqueta = "Español",
            orden = OrdenDirectos.RECIENTES,
        )
        web.directos = null
        helix.directos = PaginaDirectos(listOf(directo("canal_a")), "a")
        helix.directosSiguientes = PaginaDirectos(listOf(directo("canal_b")), null)

        val primera = repositorio.directos(filtro).ok()
        val segunda = repositorio.directos(filtro, primera.cursorSiguiente).ok()

        assertEquals(FiltrosDisponibles.SOLO_IDIOMA, primera.filtrosDisponibles)
        assertEquals(FiltrosDisponibles.SOLO_IDIOMA, segunda.filtrosDisponibles)
        assertEquals(listOf("canal_a", "canal_b"), (primera.elementos + segunda.elementos).map { it.login })
        val filtrosHelix = FiltrosDirectos(idiomas = listOf("es"))
        assertEquals(listOf(filtrosHelix to null, filtrosHelix to "a"), helix.peticionesDirectos)
    }

    @Test
    fun losIdiomasUsanLosCodigosDeHelix() {
        assertEquals(
            listOf("es", "en", "pt", "fr", "de", "it", "ca", "ja", "ko", "zh", "ru", "pl", "tr", "ar"),
            IdiomaDirecto.entries.map { it.codigoHelix },
        )
    }

    private fun categoria(id: String, espectadores: Int) =
        CategoriaCatalogo(id, "Categoría $id", null, espectadores)

    private fun directo(login: String, miniatura: String? = null) =
        Directo(login, login, "Título", "Juego", 10, miniatura)

    private fun paginaHelix(cursor: String?, vararg ids: String) =
        PaginaCategorias(ids.map { Categoria(it, "Categoría $it", null) }, cursor)

    private class WebFalsa : FuenteCatalogoWeb {
        var categorias: List<CategoriaCatalogo>? = emptyList()
        var directos: List<Directo>? = emptyList()
        var ultimoFiltro: FiltroCategorias? = null
        var llamadas = 0

        override suspend fun categorias(filtro: FiltroCategorias): List<CategoriaCatalogo>? {
            llamadas++
            ultimoFiltro = filtro
            return categorias
        }

        override suspend fun etiquetas(): List<EtiquetaCatalogo>? {
            llamadas++
            return emptyList()
        }

        override suspend fun directos(filtro: FiltroDirectos): List<Directo>? {
            llamadas++
            return directos
        }
    }

    private class HelixFalso : FuenteCatalogoHelix {
        var categorias: Map<String?, PaginaCategorias> = emptyMap()
        var directos = PaginaDirectos(emptyList(), null)
        var directosSiguientes: PaginaDirectos? = null
        var error: ResultadoExplorar.Error? = null
        val peticionesDirectos = mutableListOf<Pair<FiltrosDirectos, String?>>()
        val cursoresCategorias = mutableListOf<String?>()

        override suspend fun categorias(cursor: String?): ResultadoExplorar<PaginaCategorias> {
            cursoresCategorias += cursor
            return error ?: ResultadoExplorar.Ok(categorias.getValue(cursor))
        }

        override suspend fun directos(
            filtros: FiltrosDirectos,
            cursor: String?,
        ): ResultadoExplorar<PaginaDirectos> {
            peticionesDirectos += filtros to cursor
            val pagina = if (cursor == null) directos else checkNotNull(directosSiguientes)
            return error ?: ResultadoExplorar.Ok(pagina)
        }
    }
}
