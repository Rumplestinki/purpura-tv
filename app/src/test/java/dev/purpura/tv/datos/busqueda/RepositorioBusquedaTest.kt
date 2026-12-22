package dev.purpura.tv.datos.busqueda

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.CanalBusqueda
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.PaginaCanalesBusqueda
import dev.purpura.tv.datos.helix.PaginaCategorias
import dev.purpura.tv.datos.helix.ResultadoHelix
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositorioBusquedaTest {

    @Test
    fun ordenaCanalesEnVivoPrimeroYEjecutaEnParalelo() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val canalesIniciado = CompletableDeferred<Unit>()
        val categoriasIniciado = CompletableDeferred<Unit>()
        val helix = HelixBusquedaFalso(
            respuestaCanales = { _, consulta, _ ->
                assertEquals("valorant", consulta)
                canalesIniciado.complete(Unit)
                categoriasIniciado.await()
                ResultadoHelix.Ok(
                    PaginaCanalesBusqueda(
                        canales = listOf(
                            canal("1", "offline_a", enVivo = false),
                            canal("2", "vivo_a", enVivo = true),
                            canal("3", "offline_b", enVivo = false),
                            canal("4", "vivo_b", enVivo = true),
                            canal("5", "VIVO_A", enVivo = true),
                        ),
                        cursorSiguiente = null,
                    ),
                )
            },
            respuestaCategorias = { _, consulta, _ ->
                assertEquals("valorant", consulta)
                categoriasIniciado.complete(Unit)
                canalesIniciado.await()
                ResultadoHelix.Ok(
                    PaginaCategorias(
                        categorias = listOf(
                            categoria("516575", "VALORANT"),
                            categoria("516575", "VALORANT"),
                        ),
                        cursorSiguiente = null,
                    ),
                )
            },
        )
        val repo = RepositorioBusqueda(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.buscar("  valorant  ") as ResultadoBusqueda.Ok

        assertEquals(
            listOf("vivo_a", "vivo_b", "offline_a", "offline_b"),
            resultado.canales.map { it.login },
        )
        assertEquals(listOf("516575"), resultado.categorias.map { it.id })
        assertEquals(1, helix.llamadasCanales)
        assertEquals(1, helix.llamadasCategorias)
    }

    @Test
    fun siFallaUnaBusquedaDevuelveResultadosDeLaOtra() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok", "token_ok")),
        )
        val helixFallaCanales = HelixBusquedaFalso(
            respuestaCanales = { _, _, _ -> ResultadoHelix.Error("Error HTTP 500") },
            respuestaCategorias = { _, _, _ ->
                ResultadoHelix.Ok(PaginaCategorias(listOf(categoria("509658", "Just Chatting")), null))
            },
        )
        val repo1 = RepositorioBusqueda(proveedorSesion = proveedor, fuenteHelix = helixFallaCanales)

        val res1 = repo1.buscar("just") as ResultadoBusqueda.Ok
        assertTrue(res1.canales.isEmpty())
        assertEquals(listOf("509658"), res1.categorias.map { it.id })

        val helixFallaCategorias = HelixBusquedaFalso(
            respuestaCanales = { _, _, _ ->
                ResultadoHelix.Ok(PaginaCanalesBusqueda(listOf(canal("1", "ibai", enVivo = true)), null))
            },
            respuestaCategorias = { _, _, _ -> ResultadoHelix.LimiteExcedido(reintentarEnSeg = 10L) },
        )
        val repo2 = RepositorioBusqueda(proveedorSesion = proveedor, fuenteHelix = helixFallaCategorias)

        val res2 = repo2.buscar("ibai") as ResultadoBusqueda.Ok
        assertEquals(listOf("ibai"), res2.canales.map { it.login })
        assertTrue(res2.categorias.isEmpty())
    }

    @Test
    fun error401RefrescaTokenYReintentaUnaVez() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_viejo", "token_nuevo")),
        )
        val helix = HelixBusquedaFalso(
            respuestaCanales = { token, _, _ ->
                if (token == "token_viejo") {
                    ResultadoHelix.NoAutorizado
                } else {
                    ResultadoHelix.Ok(PaginaCanalesBusqueda(listOf(canal("1", "midudev", enVivo = true)), null))
                }
            },
            respuestaCategorias = { token, _, _ ->
                if (token == "token_viejo") {
                    ResultadoHelix.NoAutorizado
                } else {
                    ResultadoHelix.Ok(PaginaCategorias(listOf(categoria("10", "Programación")), null))
                }
            },
        )
        val repo = RepositorioBusqueda(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.buscar("midu") as ResultadoBusqueda.Ok

        assertEquals(2, proveedor.solicitudesToken)
        assertEquals(2, helix.llamadasCanales)
        assertEquals(2, helix.llamadasCategorias)
        assertEquals(listOf("midudev"), resultado.canales.map { it.login })
        assertEquals(listOf("10"), resultado.categorias.map { it.id })
    }

    @Test
    fun error401DosVecesDevuelveSesionCaducada() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_1", "token_2", "token_3")),
        )
        val helix = HelixBusquedaFalso(
            respuestaCanales = { _, _, _ -> ResultadoHelix.NoAutorizado },
            respuestaCategorias = { _, _, _ -> ResultadoHelix.NoAutorizado },
        )
        val repo = RepositorioBusqueda(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.buscar("twitch")

        assertEquals(ResultadoBusqueda.SesionCaducada, resultado)
        assertEquals(2, proveedor.solicitudesToken)
        assertEquals(2, helix.llamadasCanales)
        assertEquals(2, helix.llamadasCategorias)
    }

    @Test
    fun error401PersistenteEnUnaSolaBusquedaDevuelveResultadosDeLaOtra() = runTest {
        val proveedor1 = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_1", "token_2")),
        )
        val helix401Canales = HelixBusquedaFalso(
            respuestaCanales = { _, _, _ -> ResultadoHelix.NoAutorizado },
            respuestaCategorias = { _, _, _ ->
                ResultadoHelix.Ok(PaginaCategorias(listOf(categoria("509658", "Just Chatting")), null))
            },
        )
        val res1 = RepositorioBusqueda(proveedor1, helix401Canales).buscar("just") as ResultadoBusqueda.Ok
        assertTrue(res1.canales.isEmpty())
        assertEquals(listOf("509658"), res1.categorias.map { it.id })
        assertEquals(2, proveedor1.solicitudesToken)
        assertEquals(2, helix401Canales.llamadasCanales)
        assertEquals(1, helix401Canales.llamadasCategorias)

        val proveedor2 = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_1", "token_2")),
        )
        val helix401Categorias = HelixBusquedaFalso(
            respuestaCanales = { _, _, _ ->
                ResultadoHelix.Ok(PaginaCanalesBusqueda(listOf(canal("1", "ibai", enVivo = true)), null))
            },
            respuestaCategorias = { _, _, _ -> ResultadoHelix.NoAutorizado },
        )
        val res2 = RepositorioBusqueda(proveedor2, helix401Categorias).buscar("ibai") as ResultadoBusqueda.Ok
        assertEquals(listOf("ibai"), res2.canales.map { it.login })
        assertTrue(res2.categorias.isEmpty())
        assertEquals(2, proveedor2.solicitudesToken)
        assertEquals(1, helix401Categorias.llamadasCanales)
        assertEquals(2, helix401Categorias.llamadasCategorias)
    }

    @Test
    fun sinSesionNoHacePeticiones() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.SinSesion(),
            tokens = ArrayDeque(listOf("no_usar")),
        )
        val helix = HelixBusquedaFalso(
            respuestaCanales = { _, _, _ -> error("No debe buscar canales sin sesión") },
            respuestaCategorias = { _, _, _ -> error("No debe buscar categorías sin sesión") },
        )
        val repo = RepositorioBusqueda(proveedorSesion = proveedor, fuenteHelix = helix)

        assertEquals(ResultadoBusqueda.SinSesion, repo.buscar("ibai"))
        assertEquals(0, proveedor.solicitudesToken)
        assertEquals(0, helix.llamadasCanales)
        assertEquals(0, helix.llamadasCategorias)
    }

    @Test
    fun ambasFallanDevuelveMensajeEnEspanol() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok", "token_ok")),
        )
        val helix429 = HelixBusquedaFalso(
            respuestaCanales = { _, _, _ -> ResultadoHelix.LimiteExcedido(15L) },
            respuestaCategorias = { _, _, _ -> ResultadoHelix.Error("500") },
        )
        val res429 = RepositorioBusqueda(proveedor, helix429).buscar("test")
        assertEquals(ResultadoBusqueda.Error(RepositorioBusqueda.MENSAJE_LIMITE_EXCEDIDO), res429)

        val helix500 = HelixBusquedaFalso(
            respuestaCanales = { _, _, _ -> ResultadoHelix.Error("500") },
            respuestaCategorias = { _, _, _ -> ResultadoHelix.Error("503") },
        )
        val res500 = RepositorioBusqueda(proveedor, helix500).buscar("test")
        assertEquals(ResultadoBusqueda.Error(RepositorioBusqueda.MENSAJE_ERROR_GENERICO), res500)
    }

    @Test
    fun siUnaFallaYLaOtraVieneVaciaDevuelveError() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok", "token_ok")),
        )
        val canalesFallaCategoriasVacias = HelixBusquedaFalso(
            respuestaCanales = { _, _, _ -> ResultadoHelix.Error("500") },
        )
        val res1 = RepositorioBusqueda(proveedor, canalesFallaCategoriasVacias).buscar("zzz")
        assertEquals(ResultadoBusqueda.Error(RepositorioBusqueda.MENSAJE_ERROR_GENERICO), res1)

        val categoriasLimiteCanalesVacios = HelixBusquedaFalso(
            respuestaCategorias = { _, _, _ -> ResultadoHelix.LimiteExcedido(10L) },
        )
        val res2 = RepositorioBusqueda(proveedor, categoriasLimiteCanalesVacios).buscar("zzz")
        assertEquals(ResultadoBusqueda.Error(RepositorioBusqueda.MENSAJE_LIMITE_EXCEDIDO), res2)
    }

    private fun canal(id: String, login: String, enVivo: Boolean) = CanalBusqueda(
        id = id,
        login = login,
        nombreVisible = login,
        avatarUrl = "https://img.example/$login.png",
        enVivo = enVivo,
        titulo = if (enVivo) "En vivo" else "",
        categoria = if (enVivo) "Just Chatting" else "",
    )

    private fun categoria(id: String, nombre: String) = Categoria(
        id = id,
        nombre = nombre,
        caratulaUrl = "https://img.example/cat-$id.jpg",
    )

    private class SesionFalsa(
        override val estadoActual: EstadoSesion,
        private val tokens: ArrayDeque<String?>,
    ) : ProveedorSesionBusqueda {
        var solicitudesToken: Int = 0
            private set

        override suspend fun tokenVigente(): String? {
            solicitudesToken++
            return if (tokens.isEmpty()) null else tokens.removeFirst()
        }
    }

    private class HelixBusquedaFalso(
        private val respuestaCanales: suspend (String, String, String?) -> ResultadoHelix<PaginaCanalesBusqueda> = { _, _, _ ->
            ResultadoHelix.Ok(PaginaCanalesBusqueda(emptyList(), null))
        },
        private val respuestaCategorias: suspend (String, String, String?) -> ResultadoHelix<PaginaCategorias> = { _, _, _ ->
            ResultadoHelix.Ok(PaginaCategorias(emptyList(), null))
        },
    ) : FuenteBusquedaHelix {
        var llamadasCanales: Int = 0
            private set
        var llamadasCategorias: Int = 0
            private set

        override suspend fun buscarCanales(
            accessToken: String,
            consulta: String,
            cursor: String?,
        ): ResultadoHelix<PaginaCanalesBusqueda> {
            llamadasCanales++
            return respuestaCanales(accessToken, consulta, cursor)
        }

        override suspend fun buscarCategorias(
            accessToken: String,
            consulta: String,
            cursor: String?,
        ): ResultadoHelix<PaginaCategorias> {
            llamadasCategorias++
            return respuestaCategorias(accessToken, consulta, cursor)
        }
    }
}
