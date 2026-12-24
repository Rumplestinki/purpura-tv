package dev.purpura.tv.datos.explorar

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.FiltrosDirectos
import dev.purpura.tv.datos.helix.PaginaCategorias
import dev.purpura.tv.datos.helix.PaginaDirectos
import dev.purpura.tv.datos.helix.PerfilBreve
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.perfiles.PerfilesCanales
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositorioExplorarTest {

    @Test
    fun directosFiltradosRenuevaElTokenYPasaFiltrosYCursor() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("viejo", "nuevo")),
        )
        val helix = HelixExplorarFalso(
            respuestaDirectos = { token, idiomas, cursor ->
                assertEquals("es", idiomas)
                assertEquals("cursor-1", cursor)
                if (token == "viejo") {
                    ResultadoHelix.NoAutorizado
                } else {
                    ResultadoHelix.Ok(PaginaDirectos(emptyList(), "cursor-2"))
                }
            },
        )
        val repo = RepositorioExplorar(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.directosFiltrados(FiltrosDirectos(idiomas = listOf("es")), "cursor-1")

        assertEquals("cursor-2", (resultado as ResultadoExplorar.Ok).datos.cursorSiguiente)
        assertEquals(2, helix.llamadasDirectos)
    }

    @Test
    fun categoriasTopDevuelvePaginaDeduplicadaYCursor() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val helix = HelixExplorarFalso(
            respuestaCategorias = { _, cursor ->
                assertEquals("cursor-1", cursor)
                ResultadoHelix.Ok(
                    PaginaCategorias(
                        categorias = listOf(
                            categoria("509658", "Just Chatting"),
                            categoria("21779", "League of Legends"),
                            categoria("509658", "Just Chatting"),
                        ),
                        cursorSiguiente = "cursor-2",
                    ),
                )
            },
        )
        val repo = RepositorioExplorar(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.categoriasTop(cursor = "cursor-1") as ResultadoExplorar.Ok

        assertEquals(listOf("509658", "21779"), resultado.datos.categorias.map { it.id })
        assertEquals("cursor-2", resultado.datos.cursorSiguiente)
        assertEquals(1, helix.llamadasCategorias)
    }

    @Test
    fun directosPorCategoriaPasaIdCategoriaYAgregaCacheMiniatura() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val helix = HelixExplorarFalso(
            respuestaDirectos = { _, idCategoria, cursor ->
                assertEquals("509658", idCategoria)
                assertEquals("cursor-d1", cursor)
                ResultadoHelix.Ok(
                    PaginaDirectos(
                        directos = listOf(
                            directo("ibai", 30_000, "https://img.example/ibai.jpg"),
                            directo("Ibai", 29_900, "https://img.example/ibai2.jpg"),
                            directo("midudev", 4_500, "https://img.example/midu.jpg?w=440"),
                        ),
                        cursorSiguiente = "cursor-d2",
                    ),
                )
            },
        )
        val repo = RepositorioExplorar(
            proveedorSesion = proveedor,
            fuenteHelix = helix,
            ahoraMs = { 600_000L }, // bloque 2
        )

        val resultado = repo.directosPorCategoria(
            idCategoria = "509658",
            cursor = "cursor-d1",
        ) as ResultadoExplorar.Ok

        assertEquals(listOf("ibai", "midudev"), resultado.datos.directos.map { it.login })
        assertEquals("https://img.example/ibai.jpg?t=2", resultado.datos.directos[0].miniaturaUrl)
        assertEquals("https://img.example/midu.jpg?w=440&t=2", resultado.datos.directos[1].miniaturaUrl)
        assertEquals("cursor-d2", resultado.datos.cursorSiguiente)
        assertEquals(1, helix.llamadasDirectos)
    }

    @Test
    fun error401RefrescaTokenYReintentaUnaVez() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_viejo", "token_nuevo")),
        )
        val helix = HelixExplorarFalso(
            respuestaCategorias = { token, _ ->
                if (token == "token_viejo") {
                    ResultadoHelix.NoAutorizado
                } else {
                    ResultadoHelix.Ok(PaginaCategorias(listOf(categoria("1", "Ajedrez")), null))
                }
            },
        )
        val repo = RepositorioExplorar(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.categoriasTop() as ResultadoExplorar.Ok

        assertEquals(2, proveedor.solicitudesToken)
        assertEquals(2, helix.llamadasCategorias)
        assertEquals(listOf("1"), resultado.datos.categorias.map { it.id })
    }

    @Test
    fun error401DosVecesDevuelveSesionCaducadaSinSeguirReintentando() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_1", "token_2", "token_3")),
        )
        val helix = HelixExplorarFalso(
            respuestaCategorias = { _, _ -> ResultadoHelix.NoAutorizado },
            respuestaDirectos = { _, _, _ -> ResultadoHelix.NoAutorizado },
        )
        val repo = RepositorioExplorar(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultadoCategorias = repo.categoriasTop()

        assertEquals(ResultadoExplorar.SesionCaducada, resultadoCategorias)
        assertEquals(2, proveedor.solicitudesToken)
        assertEquals(2, helix.llamadasCategorias)
    }

    @Test
    fun sinSesionDevuelveSinSesionSinHacerPeticiones() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.SinSesion(),
            tokens = ArrayDeque(listOf("no_usar")),
        )
        val helix = HelixExplorarFalso(
            respuestaCategorias = { _, _ -> error("No debe consultar categorías sin sesión") },
            respuestaDirectos = { _, _, _ -> error("No debe consultar directos sin sesión") },
        )
        val repo = RepositorioExplorar(proveedorSesion = proveedor, fuenteHelix = helix)

        assertEquals(ResultadoExplorar.SinSesion, repo.categoriasTop())
        assertEquals(ResultadoExplorar.SinSesion, repo.directosPorCategoria("509658"))
        assertEquals(0, proveedor.solicitudesToken)
        assertEquals(0, helix.llamadasCategorias)
        assertEquals(0, helix.llamadasDirectos)
    }

    @Test
    fun error429YErrorGenericoDevuelvenMensajesClarosEnEspanol() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok", "token_ok")),
        )
        val helix = HelixExplorarFalso(
            respuestaCategorias = { _, _ -> ResultadoHelix.LimiteExcedido(reintentarEnSeg = 20L) },
            respuestaDirectos = { _, _, _ -> ResultadoHelix.Error("Error HTTP 500") },
        )
        val repo = RepositorioExplorar(proveedorSesion = proveedor, fuenteHelix = helix)

        val res429 = repo.categoriasTop()
        val resError = repo.directosPorCategoria("509658")

        assertTrue(res429 is ResultadoExplorar.Error)
        assertEquals(RepositorioExplorar.MENSAJE_LIMITE_EXCEDIDO, (res429 as ResultadoExplorar.Error).mensaje)
        assertFalse(res429.mensaje.contains("{"))

        assertTrue(resError is ResultadoExplorar.Error)
        assertEquals(RepositorioExplorar.MENSAJE_ERROR_DIRECTOS, (resError as ResultadoExplorar.Error).mensaje)
    }

    private fun categoria(id: String, nombre: String) = Categoria(
        id = id,
        nombre = nombre,
        caratulaUrl = "https://img.example/cat-$id.jpg",
    )

    @Test
    fun directosPorCategoriaTraenFotoYSocio() = runTest {
        val resultado = repoConPerfiles(perfilesFalsos { perfilesDe(it) })
            .directosPorCategoria("509658") as ResultadoExplorar.Ok

        val directo = resultado.datos.directos.single()
        assertEquals("foto-1", directo.avatarUrl)
        assertTrue(directo.esPartner)
    }

    @Test
    fun siLosPerfilesFallanOTardanLaCategoriaSaleSinFoto() = runTest {
        val fallos = listOf<suspend () -> ResultadoHelix<Map<String, PerfilBreve>>>(
            { ResultadoHelix.Error("fallo") },
            { ResultadoHelix.NoAutorizado },
            { ResultadoHelix.LimiteExcedido(30) },
            { awaitCancellation() },
        )
        val esperado = repoConPerfiles(null).directosPorCategoria("509658")
        assertTrue(esperado is ResultadoExplorar.Ok)

        for (fallo in fallos) {
            assertEquals(esperado, repoConPerfiles(perfilesFalsos { fallo() }).directosPorCategoria("509658"))
        }
    }

    private fun repoConPerfiles(perfiles: PerfilesCanales?) = RepositorioExplorar(
        proveedorSesion = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        ),
        fuenteHelix = HelixExplorarFalso(
            respuestaDirectos = { _, _, _ ->
                ResultadoHelix.Ok(PaginaDirectos(listOf(directo("uno", 10, null).copy(idCanal = "1")), null))
            },
        ),
        ahoraMs = { 600_000L },
        perfiles = perfiles,
    )

    private fun TestScope.perfilesFalsos(
        responder: suspend (List<String>) -> ResultadoHelix<Map<String, PerfilBreve>>,
    ) = PerfilesCanales(fuente = { _, ids -> responder(ids) }, alcance = backgroundScope)

    private fun perfilesDe(ids: List<String>) =
        ResultadoHelix.Ok(ids.associateWith { PerfilBreve("canal$it", "foto-$it", esPartner = true) })

    private fun directo(
        login: String,
        espectadores: Int,
        miniaturaUrl: String?,
    ) = Directo(
        login = login,
        nombreVisible = login,
        titulo = "Directo de $login",
        categoria = "Just Chatting",
        espectadores = espectadores,
        miniaturaUrl = miniaturaUrl,
    )

    private class SesionFalsa(
        override val estadoActual: EstadoSesion,
        private val tokens: ArrayDeque<String?>,
    ) : ProveedorSesionExplorar {
        var solicitudesToken: Int = 0
            private set

        override suspend fun tokenVigente(): String? {
            solicitudesToken++
            return if (tokens.isEmpty()) null else tokens.removeFirst()
        }

        override suspend fun renovarToken(tokenRechazado: String): String? = tokenVigente()
    }

    private class HelixExplorarFalso(
        private val respuestaCategorias: suspend (String, String?) -> ResultadoHelix<PaginaCategorias> = { _, _ ->
            ResultadoHelix.Ok(PaginaCategorias(emptyList(), null))
        },
        private val respuestaDirectos: suspend (String, String, String?) -> ResultadoHelix<PaginaDirectos> = { _, _, _ ->
            ResultadoHelix.Ok(PaginaDirectos(emptyList(), null))
        },
    ) : FuenteExplorarHelix {
        var llamadasCategorias: Int = 0
            private set
        var llamadasDirectos: Int = 0
            private set

        override suspend fun categoriasTop(
            accessToken: String,
            cursor: String?,
        ): ResultadoHelix<PaginaCategorias> {
            llamadasCategorias++
            return respuestaCategorias(accessToken, cursor)
        }

        override suspend fun directosPorCategoria(
            accessToken: String,
            idCategoria: String,
            cursor: String?,
        ): ResultadoHelix<PaginaDirectos> {
            llamadasDirectos++
            return respuestaDirectos(accessToken, idCategoria, cursor)
        }

        override suspend fun directosFiltrados(
            accessToken: String,
            filtros: FiltrosDirectos,
            cursor: String?,
        ): ResultadoHelix<PaginaDirectos> {
            llamadasDirectos++
            return respuestaDirectos(accessToken, filtros.idiomas.joinToString(), cursor)
        }
    }
}
