package dev.purpura.tv.datos.siguiendo

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.PaginaDirectos
import dev.purpura.tv.datos.helix.PerfilBreve
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.perfiles.PerfilesCanales
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositorioDirectosTest {

    @Test
    fun seguidosSeOrdenanPorEspectadoresYAgreganParametroCacheMiniatura() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val helix = HelixFalso(
            respuestaSeguidos = { _, _ ->
                ResultadoHelix.Ok(
                    PaginaDirectos(
                        directos = listOf(
                            directo("canal_bajo", 200, "https://img.example/bajo.jpg"),
                            directo("canal_alto", 5_400, "https://img.example/alto.jpg"),
                            directo("canal_medio", 1_200, null),
                        ),
                        cursorSiguiente = null,
                    ),
                )
            },
            respuestaPopulares = { _ ->
                ResultadoHelix.Ok(PaginaDirectos(emptyList(), null))
            },
        )
        val ahoraMs = 600_000L // epochMin = 10, bloque = 2
        val repo = RepositorioDirectos(
            proveedorSesion = proveedor,
            fuenteHelix = helix,
            ahoraMs = { ahoraMs },
        )

        val resultado = repo.cargar() as EstadoSiguiendo.Listo

        assertEquals(
            listOf("canal_alto", "canal_medio", "canal_bajo"),
            resultado.enVivo.map { it.login },
        )
        assertEquals("https://img.example/alto.jpg?t=2", resultado.enVivo[0].miniaturaUrl)
        assertNull(resultado.enVivo[1].miniaturaUrl)
        assertEquals("https://img.example/bajo.jpg?t=2", resultado.enVivo[2].miniaturaUrl)
    }

    @Test
    fun recomendadosExcluyenCanalesQueYaEstanEnVivo() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val helix = HelixFalso(
            respuestaSeguidos = { _, _ ->
                ResultadoHelix.Ok(
                    PaginaDirectos(
                        directos = listOf(
                            directo("ibai", 40_000),
                            directo("midudev", 4_000),
                        ),
                        cursorSiguiente = null,
                    ),
                )
            },
            respuestaPopulares = { _ ->
                ResultadoHelix.Ok(
                    PaginaDirectos(
                        directos = listOf(
                            directo("Ibai", 40_000),
                            directo("spreen", 30_000),
                            directo("midudev", 4_000),
                            directo("rivers_gg", 15_000),
                            directo("spreen", 29_900),
                        ),
                        cursorSiguiente = null,
                    ),
                )
            },
        )
        val repo = RepositorioDirectos(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargar() as EstadoSiguiendo.Listo

        assertEquals(listOf("ibai", "midudev"), resultado.enVivo.map { it.login })
        assertEquals(listOf("spreen", "rivers_gg"), resultado.recomendados.map { it.login })
    }

    @Test
    fun fallaSoloPopularesDevuelveListoConRecomendadosVacio() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val helix = HelixFalso(
            respuestaSeguidos = { _, _ ->
                ResultadoHelix.Ok(PaginaDirectos(listOf(directo("chess", 12_000)), null))
            },
            respuestaPopulares = { _ ->
                ResultadoHelix.Error("Error HTTP 500")
            },
        )
        val repo = RepositorioDirectos(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargar() as EstadoSiguiendo.Listo

        assertEquals(listOf("chess"), resultado.enVivo.map { it.login })
        assertTrue(resultado.recomendados.isEmpty())
    }

    @Test
    fun peticionesSeEjecutanEnParalelo() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val seguidosInicio = CompletableDeferred<Unit>()
        val popularesInicio = CompletableDeferred<Unit>()
        val helix = HelixFalso(
            respuestaSeguidos = { _, _ ->
                seguidosInicio.complete(Unit)
                popularesInicio.await()
                ResultadoHelix.Ok(PaginaDirectos(listOf(directo("uno", 100)), null))
            },
            respuestaPopulares = { _ ->
                popularesInicio.complete(Unit)
                seguidosInicio.await()
                ResultadoHelix.Ok(PaginaDirectos(listOf(directo("dos", 200)), null))
            },
        )
        val repo = RepositorioDirectos(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargar() as EstadoSiguiendo.Listo

        assertEquals(listOf("uno"), resultado.enVivo.map { it.login })
        assertEquals(listOf("dos"), resultado.recomendados.map { it.login })
    }

    @Test
    fun error401RefrescaTokenYReintentaUnaVezHastaListo() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_viejo", "token_nuevo")),
        )
        val helix = HelixFalso(
            respuestaSeguidos = { token, _ ->
                if (token == "token_viejo") {
                    ResultadoHelix.NoAutorizado
                } else {
                    ResultadoHelix.Ok(PaginaDirectos(listOf(directo("canal1", 900)), null))
                }
            },
            respuestaPopulares = { token ->
                if (token == "token_viejo") {
                    ResultadoHelix.NoAutorizado
                } else {
                    ResultadoHelix.Ok(PaginaDirectos(listOf(directo("canal2", 500)), null))
                }
            },
        )
        val repo = RepositorioDirectos(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargar() as EstadoSiguiendo.Listo

        assertEquals(2, proveedor.solicitudesToken)
        assertEquals(2, helix.llamadasSeguidos)
        assertEquals(2, helix.llamadasPopulares)
        assertEquals(listOf("canal1"), resultado.enVivo.map { it.login })
        assertEquals(listOf("canal2"), resultado.recomendados.map { it.login })
    }

    @Test
    fun error401DosVecesDevuelveSesionCaducadaSinSeguirReintentando() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_1", "token_2", "token_3")),
        )
        val helix = HelixFalso(
            respuestaSeguidos = { _, _ -> ResultadoHelix.NoAutorizado },
            respuestaPopulares = { _ -> ResultadoHelix.NoAutorizado },
        )
        val repo = RepositorioDirectos(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargar()

        assertEquals(EstadoSiguiendo.SesionCaducada, resultado)
        assertEquals(2, proveedor.solicitudesToken)
        assertEquals(2, helix.llamadasSeguidos)
        assertEquals(2, helix.llamadasPopulares)
    }

    @Test
    fun sinSesionDevuelveSinSesionSinHacerPeticiones() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.SinSesion(),
            tokens = ArrayDeque(listOf("no_debe_usarse")),
        )
        val helix = HelixFalso(
            respuestaSeguidos = { _, _ -> error("No debe llamar a seguidos") },
            respuestaPopulares = { _ -> error("No debe llamar a populares") },
        )
        val repo = RepositorioDirectos(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargar()

        assertEquals(EstadoSiguiendo.SinSesion, resultado)
        assertEquals(0, proveedor.solicitudesToken)
        assertEquals(0, helix.llamadasSeguidos)
        assertEquals(0, helix.llamadasPopulares)
    }

    @Test
    fun error429DevuelveEstadoErrorConMensajeClaroEnEspanol() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val helix = HelixFalso(
            respuestaSeguidos = { _, _ -> ResultadoHelix.LimiteExcedido(reintentarEnSeg = 30L) },
            respuestaPopulares = { _ -> ResultadoHelix.Ok(PaginaDirectos(emptyList(), null)) },
        )
        val repo = RepositorioDirectos(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargar() as EstadoSiguiendo.Error

        assertEquals(RepositorioDirectos.MENSAJE_LIMITE_EXCEDIDO, resultado.mensaje)
        assertFalse(resultado.mensaje.contains("{"))
    }

    @Test
    fun error401PersistenteSoloEnPopularesDevuelveListoConRecomendadosVacio() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_1", "token_2")),
        )
        val helix = HelixFalso(
            respuestaSeguidos = { _, _ ->
                ResultadoHelix.Ok(PaginaDirectos(listOf(directo("canal_vivo", 2_500)), null))
            },
            respuestaPopulares = { _ -> ResultadoHelix.NoAutorizado },
        )
        val repo = RepositorioDirectos(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargar() as EstadoSiguiendo.Listo

        assertEquals(listOf("canal_vivo"), resultado.enVivo.map { it.login })
        assertTrue(resultado.recomendados.isEmpty())
        assertEquals(2, proveedor.solicitudesToken)
        assertEquals(1, helix.llamadasSeguidos)
        assertEquals(2, helix.llamadasPopulares)
    }

    @Test
    fun error401PersistenteEnSeguidosDevuelveSesionCaducada() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_1", "token_2")),
        )
        val helix = HelixFalso(
            respuestaSeguidos = { _, _ -> ResultadoHelix.NoAutorizado },
            respuestaPopulares = { _ ->
                ResultadoHelix.Ok(PaginaDirectos(listOf(directo("popular", 9_000)), null))
            },
        )
        val repo = RepositorioDirectos(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargar()

        assertEquals(EstadoSiguiendo.SesionCaducada, resultado)
        assertEquals(2, proveedor.solicitudesToken)
        assertEquals(2, helix.llamadasSeguidos)
        assertEquals(1, helix.llamadasPopulares)
    }

    @Test
    fun parametroCacheMiniaturaApareceUnaSolaVezEnLaUrl() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val helix = HelixFalso(
            respuestaSeguidos = { _, _ ->
                ResultadoHelix.Ok(
                    PaginaDirectos(
                        directos = listOf(
                            directo("normal", 300, "https://img.example/normal.jpg"),
                            directo("con_query", 200, "https://img.example/q.jpg?w=440"),
                            directo("con_t", 100, "https://img.example/t.jpg?t=99"),
                        ),
                        cursorSiguiente = null,
                    ),
                )
            },
            respuestaPopulares = { _ ->
                ResultadoHelix.Ok(PaginaDirectos(emptyList(), null))
            },
        )
        val repo = RepositorioDirectos(
            proveedorSesion = proveedor,
            fuenteHelix = helix,
            ahoraMs = { 600_000L },
        )

        val resultado = repo.cargar() as EstadoSiguiendo.Listo
        val patronParametroT = Regex("[?&]t=")

        assertEquals("https://img.example/normal.jpg?t=2", resultado.enVivo[0].miniaturaUrl)
        assertEquals("https://img.example/q.jpg?w=440&t=2", resultado.enVivo[1].miniaturaUrl)
        assertEquals("https://img.example/t.jpg?t=99", resultado.enVivo[2].miniaturaUrl)
        resultado.enVivo.forEach { directo ->
            val url = requireNotNull(directo.miniaturaUrl)
            assertEquals(1, patronParametroT.findAll(url).count())
        }
    }

    private fun repoPaginado(
        paginas: (String?) -> ResultadoHelix<PaginaDirectos>,
        cursoresPedidos: MutableList<String?>,
    ): RepositorioDirectos {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val fuente = object : FuenteDirectosHelix {
            override suspend fun directosSeguidos(
                accessToken: String,
                userId: String,
                cursor: String?,
            ): ResultadoHelix<PaginaDirectos> {
                cursoresPedidos += cursor
                return paginas(cursor)
            }

            override suspend fun directosPopulares(accessToken: String) =
                ResultadoHelix.Ok(PaginaDirectos(emptyList(), null))
        }
        return RepositorioDirectos(proveedorSesion = proveedor, fuenteHelix = fuente)
    }

    private fun pagina(n: Int, siguiente: String?) =
        ResultadoHelix.Ok(PaginaDirectos(listOf(directo("canal$n", 1000 - n)), siguiente))

    @Test
    fun pideLasPaginasSiguientesHastaQueNoHayaCursor() = runTest {
        val pedidos = mutableListOf<String?>()
        val repo = repoPaginado(
            paginas = { cursor ->
                when (cursor) {
                    null -> pagina(1, "c2")
                    "c2" -> pagina(2, "c3")
                    else -> pagina(3, null)
                }
            },
            cursoresPedidos = pedidos,
        )

        val resultado = repo.cargar() as EstadoSiguiendo.Listo

        assertEquals(listOf("canal1", "canal2", "canal3"), resultado.enVivo.map { it.login })
        assertEquals(listOf(null, "c2", "c3"), pedidos)
    }

    @Test
    fun conMenosDeUnaPaginaNoHacePeticionesDeMas() = runTest {
        val pedidos = mutableListOf<String?>()
        val repo = repoPaginado(paginas = { pagina(1, null) }, cursoresPedidos = pedidos)

        repo.cargar()

        assertEquals(listOf<String?>(null), pedidos)
    }

    @Test
    fun noPideMasDeCincoPaginas() = runTest {
        val pedidos = mutableListOf<String?>()
        val repo = repoPaginado(
            paginas = { cursor -> pagina(pedidos.size, "c${pedidos.size + 1}") },
            cursoresPedidos = pedidos,
        )

        val resultado = repo.cargar() as EstadoSiguiendo.Listo

        assertEquals(RepositorioDirectos.MAX_PAGINAS_SEGUIDOS, pedidos.size)
        assertEquals(5, resultado.enVivo.size)
    }

    @Test
    fun cursorRepetidoCortaElBucle() = runTest {
        val pedidos = mutableListOf<String?>()
        val repo = repoPaginado(
            paginas = { cursor -> if (cursor == null) pagina(1, "c2") else pagina(pedidos.size, "c2") },
            cursoresPedidos = pedidos,
        )

        val resultado = repo.cargar() as EstadoSiguiendo.Listo

        assertEquals(listOf(null, "c2"), pedidos)
        assertEquals(2, resultado.enVivo.size)
    }

    @Test
    fun falloEnPaginaPosteriorMuestraLoYaCargado() = runTest {
        val pedidos = mutableListOf<String?>()
        val repo = repoPaginado(
            paginas = { cursor -> if (cursor == null) pagina(1, "c2") else ResultadoHelix.Error("boom") },
            cursoresPedidos = pedidos,
        )

        val resultado = repo.cargar() as EstadoSiguiendo.Listo

        assertEquals(listOf("canal1"), resultado.enVivo.map { it.login })
        assertFalse(resultado.completo)
        // Sin publicar: una lista a medias haría avisar después de directos que ya estaban.
        assertNull(repo.ultimosSeguidos.value)
    }

    @Test
    fun conTodasLasPaginasLaListaEsCompletaYSePublica() = runTest {
        val repo = repoPaginado(
            paginas = { cursor -> if (cursor == null) pagina(1, "c2") else pagina(2, null) },
            cursoresPedidos = mutableListOf(),
        )

        val resultado = repo.cargar() as EstadoSiguiendo.Listo

        assertTrue(resultado.completo)
        assertEquals(resultado.enVivo, repo.ultimosSeguidos.value?.enVivo)
    }

    @Test
    fun falloEnPrimeraPaginaSigueSiendoError() = runTest {
        val repo = repoPaginado(
            paginas = { ResultadoHelix.Error("boom") },
            cursoresPedidos = mutableListOf(),
        )

        assertTrue(repo.cargar() is EstadoSiguiendo.Error)
        assertNull(repo.ultimosSeguidos.value)
    }

    @Test
    fun cargarActualizaUltimosSeguidosAlTerminarEnListoSinCambiarRetorno() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "u42"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val helix = HelixFalso(
            respuestaSeguidos = { _, _ ->
                ResultadoHelix.Ok(
                    PaginaDirectos(
                        directos = listOf(
                            directo("canal_bajo", 200, "https://img.example/bajo.jpg"),
                            directo("canal_alto", 5_400, "https://img.example/alto.jpg"),
                        ),
                        cursorSiguiente = null,
                    ),
                )
            },
            respuestaPopulares = { _ ->
                ResultadoHelix.Ok(PaginaDirectos(listOf(directo("popular", 9_000)), null))
            },
        )
        val ahoraMs = 600_000L
        val repo = RepositorioDirectos(
            proveedorSesion = proveedor,
            fuenteHelix = helix,
            ahoraMs = { ahoraMs },
        )

        val resultado = repo.cargar() as EstadoSiguiendo.Listo
        val instantanea = repo.ultimosSeguidos.value

        assertEquals(listOf("canal_alto", "canal_bajo"), resultado.enVivo.map { it.login })
        assertEquals(listOf("popular"), resultado.recomendados.map { it.login })
        assertEquals("u42", instantanea?.userId)
        assertEquals(ahoraMs, instantanea?.tomadaEnMs)
        assertEquals(resultado.enVivo, instantanea?.enVivo)
    }

    @Test
    fun refrescarSeguidosNoPidePopularesYPublicaEnUltimosSeguidosConPaginacionYRenovacion401() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "u99"),
            tokens = ArrayDeque(listOf("token_viejo", "token_nuevo")),
        )
        val cursores = mutableListOf<String?>()
        var llamadasPopulares = 0
        val fuente = object : FuenteDirectosHelix {
            override suspend fun directosSeguidos(
                accessToken: String,
                userId: String,
                cursor: String?,
            ): ResultadoHelix<PaginaDirectos> {
                if (accessToken == "token_viejo") return ResultadoHelix.NoAutorizado
                cursores += cursor
                return when (cursor) {
                    null -> ResultadoHelix.Ok(PaginaDirectos(listOf(directo("uno", 300)), "c2"))
                    else -> ResultadoHelix.Ok(PaginaDirectos(listOf(directo("dos", 900)), null))
                }
            }

            override suspend fun directosPopulares(accessToken: String): ResultadoHelix<PaginaDirectos> {
                llamadasPopulares++
                return ResultadoHelix.Ok(PaginaDirectos(emptyList(), null))
            }
        }
        val ahoraMs = 1_200_000L
        val repo = RepositorioDirectos(
            proveedorSesion = proveedor,
            fuenteHelix = fuente,
            ahoraMs = { ahoraMs },
        )

        repo.refrescarSeguidos()

        val instantanea = repo.ultimosSeguidos.value
        assertEquals(0, llamadasPopulares)
        assertEquals(2, proveedor.solicitudesToken)
        assertEquals(listOf(null, "c2"), cursores)
        assertEquals("u99", instantanea?.userId)
        assertEquals(ahoraMs, instantanea?.tomadaEnMs)
        assertEquals(listOf("dos", "uno"), instantanea?.enVivo?.map { it.login })
    }

    @Test
    fun refrescarSeguidosNoPublicaNadaSiFalla() = runTest {
        val proveedor = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "u1"),
            tokens = ArrayDeque(listOf("token_ok", "token_ok")),
        )
        var fallar = false
        val helix = HelixFalso(
            respuestaSeguidos = { _, _ ->
                if (fallar) {
                    ResultadoHelix.Error("Fallo de red")
                } else {
                    ResultadoHelix.Ok(PaginaDirectos(listOf(directo("previo", 500)), null))
                }
            },
            respuestaPopulares = { _ -> error("No debe pedir populares") },
        )
        var reloj = 600_000L
        val repo = RepositorioDirectos(
            proveedorSesion = proveedor,
            fuenteHelix = helix,
            ahoraMs = { reloj },
        )

        repo.refrescarSeguidos()
        val previa = repo.ultimosSeguidos.value
        assertEquals(listOf("previo"), previa?.enVivo?.map { it.login })

        fallar = true
        reloj = 900_000L
        repo.refrescarSeguidos()

        assertEquals(previa, repo.ultimosSeguidos.value)
        assertEquals(0, helix.llamadasPopulares)
    }

    @Test
    fun cargarPoneFotoYSocioEnLasDosListasConUnaSolaPeticion() = runTest {
        val lotes = mutableListOf<List<String>>()
        val repo = repoConPerfiles(
            perfilesFalsos {
                lotes += it
                perfilesDe(it)
            },
        )

        val resultado = repo.cargar() as EstadoSiguiendo.Listo

        assertEquals(listOf(listOf("1", "2")), lotes)
        assertEquals("foto-1", resultado.enVivo.single().avatarUrl)
        assertEquals("foto-2", resultado.recomendados.single().avatarUrl)
        assertTrue((resultado.enVivo + resultado.recomendados).all { it.esPartner })
    }

    @Test
    fun siLosPerfilesFallanOTardanLasListasSalenSinFoto() = runTest {
        val fallos = listOf<suspend () -> ResultadoHelix<Map<String, PerfilBreve>>>(
            { ResultadoHelix.Error("fallo") },
            { ResultadoHelix.NoAutorizado },
            { ResultadoHelix.LimiteExcedido(30) },
            { awaitCancellation() },
        )
        val esperado = repoConPerfiles(null).cargar() as EstadoSiguiendo.Listo
        assertEquals(1, esperado.enVivo.size)

        for (fallo in fallos) {
            assertEquals(esperado, repoConPerfiles(perfilesFalsos { fallo() }).cargar())
        }
    }

    @Test
    fun refrescarSeguidosUsaSoloLasFotosGuardadas() = runTest {
        var peticiones = 0
        val perfiles = perfilesFalsos {
            peticiones++
            perfilesDe(it)
        }
        val repo = repoConPerfiles(perfiles)

        repo.refrescarSeguidos()
        assertEquals(0, peticiones)
        assertNull(repo.ultimosSeguidos.value?.enVivo?.single()?.avatarUrl)

        perfiles.obtener("token_ok", listOf("1"))
        repo.refrescarSeguidos()
        assertEquals(1, peticiones)
        assertEquals("foto-1", repo.ultimosSeguidos.value?.enVivo?.single()?.avatarUrl)
    }

    private fun repoConPerfiles(perfiles: PerfilesCanales?) = RepositorioDirectos(
        proveedorSesion = SesionFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok", "token_ok")),
        ),
        fuenteHelix = HelixFalso(
            respuestaSeguidos = { _, _ ->
                ResultadoHelix.Ok(PaginaDirectos(listOf(directo("seguido", 10).copy(idCanal = "1")), null))
            },
            respuestaPopulares = { _ ->
                ResultadoHelix.Ok(PaginaDirectos(listOf(directo("popular", 20).copy(idCanal = "2")), null))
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
        miniaturaUrl: String? = "https://img.example/$login.jpg",
    ) = Directo(
        login = login,
        nombreVisible = login,
        titulo = "Directo de $login",
        categoria = "Charlando",
        espectadores = espectadores,
        miniaturaUrl = miniaturaUrl,
    )

    private class SesionFalsa(
        override val estadoActual: EstadoSesion,
        private val tokens: ArrayDeque<String?>,
    ) : ProveedorSesionDirectos {
        var solicitudesToken: Int = 0
            private set

        override suspend fun tokenVigente(): String? {
            solicitudesToken++
            return if (tokens.isEmpty()) null else tokens.removeFirst()
        }

        override suspend fun renovarToken(tokenRechazado: String): String? = tokenVigente()
    }

    private class HelixFalso(
        private val respuestaSeguidos: suspend (String, String) -> ResultadoHelix<PaginaDirectos>,
        private val respuestaPopulares: suspend (String) -> ResultadoHelix<PaginaDirectos>,
    ) : FuenteDirectosHelix {
        var llamadasSeguidos: Int = 0
            private set
        var llamadasPopulares: Int = 0
            private set

        override suspend fun directosSeguidos(
            accessToken: String,
            userId: String,
            cursor: String?,
        ): ResultadoHelix<PaginaDirectos> {
            llamadasSeguidos++
            return respuestaSeguidos(accessToken, userId)
        }

        override suspend fun directosPopulares(
            accessToken: String,
        ): ResultadoHelix<PaginaDirectos> {
            llamadasPopulares++
            return respuestaPopulares(accessToken)
        }
    }
}
