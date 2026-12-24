package dev.purpura.tv.datos.seguidos

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.CanalSeguido
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.DirectoProgramado
import dev.purpura.tv.datos.helix.PerfilBreve
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.perfiles.PerfilesCanales
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Test
import java.time.Instant

class RepositorioCanalesSeguidosTest {

    private var ahora = AHORA

    private fun repo(
        sesion: SesionFalsa = SesionFalsa(),
        fuente: FuenteFalsa,
        perfiles: PerfilesCanales? = null,
    ) = RepositorioCanalesSeguidos(
        proveedorSesion = sesion,
        fuente = fuente,
        perfiles = perfiles,
        ahoraMs = { ahora.toEpochMilli() },
        despachador = Dispatchers.Unconfined,
    )

    private fun fuenteCon(canales: List<CanalSeguido>) = FuenteFalsa(
        respuestaCanales = { _, _ -> pagina(*canales.toTypedArray()) },
        // Cada canal tiene un video, tanto más nuevo cuanto mayor es su número.
        respuestaVideos = { _, id ->
            ResultadoHelix.Ok(listOf(video("v$id", id.toInt(), AHORA.minusSeconds(10_000L - id.toLong()))))
        },
    )

    private fun <T> EstadoSeguidos<T>.elementos(): List<T> = (this as EstadoSeguidos.Lista<T>).elementos

    // --- Canales -----------------------------------------------------------------------------

    @Test
    fun canalesPideTodasLasPaginasConSuCursor() = runTest {
        val fuente = FuenteFalsa(
            respuestaCanales = { _, cursor ->
                when (cursor) {
                    null -> pagina(canal(1), canal(2), cursor = "p2")
                    "p2" -> pagina(canal(3), canal(2), cursor = "p3")
                    else -> pagina(canal(4))
                }
            },
        )
        val repo = repo(fuente = fuente)

        repo.cargarCanales(emptyList())

        assertEquals(listOf(null, "p2", "p3"), fuente.cursoresPedidos)
        assertEquals(setOf("1", "2", "3", "4"), repo.canales.value.elementos().map { it.canal.id }.toSet())
        assertEquals(4, repo.canales.value.elementos().size)
    }

    @Test
    fun canalesSeDetieneEnDiezPaginas() = runTest {
        var n = 0
        val fuente = FuenteFalsa(respuestaCanales = { _, _ -> pagina(canal(++n), cursor = "sigue$n") })
        val repo = repo(fuente = fuente)

        repo.cargarCanales(emptyList())

        assertEquals(10, fuente.cursoresPedidos.size)
        assertEquals(10, repo.canales.value.elementos().size)
    }

    @Test
    fun canalesOrdenaEnVivoPorEspectadoresYElRestoPorNombreSinAcentos() = runTest {
        val canales = listOf(
            canal(1, "Zeta"),
            canal(2, "Álvaro"),
            canal(3, "beta"),
            canal(4, "Éric"),
            canal(5, "Oscar"),
            canal(6, "ángel"),
        )
        val repo = repo(fuente = fuenteCon(canales))

        repo.cargarCanales(listOf(directo("canal3", 500), directo("CANAL1", 900)))

        val lista = repo.canales.value.elementos()
        assertEquals(listOf("Zeta", "beta", "Álvaro", "ángel", "Éric", "Oscar"), lista.map { it.canal.nombreVisible })
        assertEquals(listOf(true, true, false, false, false, false), lista.map { it.enVivo })
        assertEquals(listOf(900, 500, 0, 0, 0, 0), lista.map { it.espectadores })
    }

    @Test
    fun canalesPonenLaFotoDelCanal() = runTest {
        val perfiles = PerfilesCanales(
            fuente = { _, ids ->
                ResultadoHelix.Ok(ids.associateWith { PerfilBreve("canal$it", "foto-$it", esPartner = false) })
            },
            alcance = backgroundScope,
        )
        val repo = repo(fuente = fuenteCon(canalesDel(1..2)), perfiles = perfiles)

        repo.cargarCanales(emptyList())

        assertEquals(setOf("foto-1", "foto-2"), repo.canales.value.elementos().mapNotNull { it.avatarUrl }.toSet())
    }

    @Test
    fun cuentaQueNoSigueANadieDaVacioEnLasTresListasSinPedirNada() = runTest {
        val fuente = fuenteCon(emptyList())
        val repo = repo(fuente = fuente)

        repo.cargarCanales(emptyList())
        repo.cargarVideos(emptyList())
        repo.cargarProximos(emptyList())

        assertEquals(EstadoSeguidos.Vacio, repo.canales.value)
        assertEquals(EstadoSeguidos.Vacio, repo.videos.value)
        assertEquals(EstadoSeguidos.Vacio, repo.proximos.value)
        assertTrue(fuente.canalesPedidos.isEmpty())
    }

    @Test
    fun sinSesionNoPideNada() = runTest {
        val fuente = fuenteCon(canalesDel(1..3))
        val repo = repo(sesion = SesionFalsa(estado = EstadoSesion.SinSesion()), fuente = fuente)

        repo.cargarCanales(emptyList())
        repo.cargarVideos(emptyList())

        assertEquals(EstadoSeguidos.SinSesion, repo.canales.value)
        assertEquals(EstadoSeguidos.SinSesion, repo.videos.value)
        assertTrue(fuente.cursoresPedidos.isEmpty())
    }

    @Test
    fun listaDeCanalesQueFallaDaError() = runTest {
        val fuente = FuenteFalsa(respuestaCanales = { _, _ -> ResultadoHelix.Error("red") })
        val repo = repo(fuente = fuente)

        repo.cargarCanales(emptyList())

        assertEquals(EstadoSeguidos.Error(RepositorioCanalesSeguidos.MENSAJE_ERROR_GENERICO), repo.canales.value)
    }

    @Test
    fun segundaPaginaConLimiteConservaLaPrimeraYNoSeGuardaEnCache() = runTest {
        val fuente = FuenteFalsa(
            respuestaCanales = { _, cursor ->
                if (cursor == null) pagina(canal(1), cursor = "p2") else ResultadoHelix.LimiteExcedido(5)
            },
        )
        val repo = repo(fuente = fuente)

        repo.cargarCanales(emptyList())
        assertEquals(1, repo.canales.value.elementos().size)
        repo.cargarCanales(emptyList())

        // La lista a medias no se guardó: la segunda carga vuelve a pedir.
        assertEquals(listOf(null, "p2", null, "p2"), fuente.cursoresPedidos)
    }

    // --- Videos ------------------------------------------------------------------------------

    @Test
    fun videosSePidenEnTandasDeVeinteConCuatroALaVez() = runTest {
        val fuente = fuenteCon(canalesDel(1..45)).apply { esperaMs = 100 }
        val repo = repo(fuente = fuente)

        repo.cargarVideos(emptyList())
        assertEquals(20, fuente.canalesPedidos.size)
        assertEquals(4, fuente.simultaneasMaximas)
        assertTrue((repo.videos.value as EstadoSeguidos.Lista<VideoSeguido>).hayMas)

        repo.cargarMasVideos()
        assertEquals(40, fuente.canalesPedidos.size)

        repo.cargarMasVideos()
        assertEquals(45, fuente.canalesPedidos.size)
        assertEquals(45, fuente.canalesPedidos.toSet().size)
        val final = repo.videos.value as EstadoSeguidos.Lista<VideoSeguido>
        assertEquals(45, final.elementos.size)
        assertFalse(final.hayMas)
        assertEquals(4, fuente.simultaneasMaximas)
    }

    @Test
    fun videosEligeLosCanalesEnVivoPrimeroYLuegoLosSeguidosMasRecientemente() = runTest {
        val fuente = fuenteCon(canalesDel(1..30))
        val repo = repo(fuente = fuente)

        repo.cargarVideos(listOf(directo("canal2", 10)))

        // canal2 es de los más antiguos, pero está en vivo; el resto, del 30 hacia abajo.
        assertEquals("2", fuente.canalesPedidos.first())
        assertEquals((30 downTo 12).map(Int::toString), fuente.canalesPedidos.drop(1))
    }

    @Test
    fun videosSeMezclanDelMasNuevoAlMasViejo() = runTest {
        val tiempos = mapOf("1" to listOf(9L), "2" to listOf(8L), "3" to listOf(10L, 5L))
        val fuente = FuenteFalsa(
            respuestaCanales = { _, _ -> pagina(canal(1), canal(2), canal(3)) },
            respuestaVideos = { _, id ->
                ResultadoHelix.Ok(
                    tiempos.getValue(id).map { video("v$id-$it", id.toInt(), AHORA.minusSeconds(100 - it)) },
                )
            },
        )
        val repo = repo(fuente = fuente)

        repo.cargarVideos(emptyList())

        assertEquals(
            listOf("v3-10", "v1-9", "v2-8", "v3-5"),
            repo.videos.value.elementos().map { it.video.vod.id },
        )
    }

    @Test
    fun cargarMasNoMueveLoQueYaSeMostroYLosNuevosVanDetras() = runTest {
        val fuente = FuenteFalsa(
            respuestaCanales = { _, _ -> pagina(*canalesDel(1..25).toTypedArray()) },
            // Los canales de la segunda tanda (1..5) tienen videos más nuevos que los de la primera.
            respuestaVideos = { _, id ->
                val n = id.toLong()
                val creado = if (n <= 5) AHORA.plusSeconds(1_000 + n) else AHORA.minusSeconds(1_000 - n)
                ResultadoHelix.Ok(listOf(video("v$id", n.toInt(), creado)))
            },
        )
        val repo = repo(fuente = fuente)

        repo.cargarVideos(emptyList())
        val primera = repo.videos.value.elementos()
        assertEquals(20, primera.size)

        repo.cargarMasVideos()
        val completa = repo.videos.value.elementos()

        assertEquals(primera, completa.take(20))
        assertEquals(listOf("v5", "v4", "v3", "v2", "v1"), completa.drop(20).map { it.video.vod.id })
    }

    @Test
    fun videosYaMostradosNoSeRepitenSiLlegaOtraVez() = runTest {
        val fuente = FuenteFalsa(
            respuestaCanales = { _, _ -> pagina(*canalesDel(1..25).toTypedArray()) },
            respuestaVideos = { _, _ -> ResultadoHelix.Ok(listOf(video("igual", 1, AHORA))) },
        )
        val repo = repo(fuente = fuente)

        repo.cargarVideos(emptyList())
        repo.cargarMasVideos()

        assertEquals(1, repo.videos.value.elementos().size)
    }

    @Test
    fun videosConFotoDelCanal() = runTest {
        val perfiles = PerfilesCanales(
            fuente = { _, ids ->
                ResultadoHelix.Ok(ids.associateWith { PerfilBreve("canal$it", "foto-$it", esPartner = false) })
            },
            alcance = backgroundScope,
        )
        val repo = repo(fuente = fuenteCon(canalesDel(1..2)), perfiles = perfiles)

        repo.cargarVideos(emptyList())

        assertEquals(listOf("foto-2", "foto-1"), repo.videos.value.elementos().map { it.avatarUrl })
    }

    @Test
    fun canalQueFallaSeSaltaYLosDemasSeMuestran() = runTest {
        val fuente = fuenteCon(canalesDel(1..5))
        val buena = fuente.respuestaVideos
        fuente.respuestaVideos = { token, id ->
            if (id == "3") ResultadoHelix.Error("roto") else buena(token, id)
        }
        val repo = repo(fuente = fuente)

        repo.cargarVideos(emptyList())

        assertEquals(listOf("v5", "v4", "v2", "v1"), repo.videos.value.elementos().map { it.video.vod.id })
    }

    @Test
    fun siTodosLosCanalesFallanEsError() = runTest {
        val fuente = fuenteCon(canalesDel(1..30))
        fuente.respuestaVideos = { _, _ -> ResultadoHelix.Error("roto") }
        val repo = repo(fuente = fuente)

        repo.cargarVideos(emptyList())

        assertEquals(EstadoSeguidos.Error(RepositorioCanalesSeguidos.MENSAJE_ERROR_VIDEOS), repo.videos.value)
        // No sigue pidiendo tanda tras tanda cuando toda una tanda falla.
        assertEquals(20, fuente.canalesPedidos.size)
    }

    @Test
    fun canalesSinVideosSiguenConLaSiguienteTandaYSiNoHayNingunoEsVacio() = runTest {
        val fuente = fuenteCon(canalesDel(1..30))
        fuente.respuestaVideos = { _, id ->
            ResultadoHelix.Ok(if (id == "2") listOf(video("solo", 2, AHORA)) else emptyList())
        }
        val repo = repo(fuente = fuente)

        repo.cargarVideos(emptyList())
        assertEquals(listOf("solo"), repo.videos.value.elementos().map { it.video.vod.id })
        assertEquals(30, fuente.canalesPedidos.size)

        fuente.respuestaVideos = { _, _ -> ResultadoHelix.Ok(emptyList()) }
        ahora = ahora.plusSeconds(3_600)
        repo.cargarVideos(emptyList())
        assertEquals(EstadoSeguidos.Vacio, repo.videos.value)
    }

    @Test
    fun unCuatrocientosUnoRenuevaElTokenUnaSolaVez() = runTest {
        val fuente = fuenteCon(canalesDel(1..5))
        val canalesOk = fuente.respuestaCanales
        val videosOk = fuente.respuestaVideos
        fuente.respuestaCanales = { token, cursor ->
            if (token == "viejo") ResultadoHelix.NoAutorizado else canalesOk(token, cursor)
        }
        fuente.respuestaVideos = { token, id ->
            if (token == "viejo") ResultadoHelix.NoAutorizado else videosOk(token, id)
        }
        val sesion = SesionFalsa(token = "viejo", renovados = ArrayDeque(listOf("nuevo")))
        val repo = repo(sesion = sesion, fuente = fuente)

        repo.cargarVideos(emptyList())

        assertEquals(1, sesion.renovaciones)
        assertEquals(5, repo.videos.value.elementos().size)
    }

    @Test
    fun siElTokenRenovadoTambienFallaLaSesionSeDaPorCaducada() = runTest {
        val fuente = fuenteCon(canalesDel(1..5))
        fuente.respuestaVideos = { _, _ -> ResultadoHelix.NoAutorizado }
        val sesion = SesionFalsa(renovados = ArrayDeque(listOf("nuevo", "otro")))
        val repo = repo(sesion = sesion, fuente = fuente)

        repo.cargarVideos(emptyList())

        assertEquals(1, sesion.renovaciones)
        assertEquals(EstadoSeguidos.SinSesion, repo.videos.value)
    }

    @Test
    fun unLimiteAMitadDeLaTandaLaDetieneYConservaLoYaPedido() = runTest {
        val fuente = fuenteCon(canalesDel(1..30))
        val buena = fuente.respuestaVideos
        var llamadas = 0
        fuente.respuestaVideos = { token, id ->
            if (++llamadas > 6) ResultadoHelix.LimiteExcedido(30) else buena(token, id)
        }
        val repo = repo(fuente = fuente)

        repo.cargarVideos(emptyList())

        val lista = repo.videos.value as EstadoSeguidos.Lista<VideoSeguido>
        assertEquals(6, lista.elementos.size)
        assertTrue(fuente.canalesPedidos.size < 20)
        assertTrue(lista.hayMas)
    }

    @Test
    fun unLimiteSinNadaQueEnsenarEsError() = runTest {
        val fuente = fuenteCon(canalesDel(1..5))
        fuente.respuestaVideos = { _, _ -> ResultadoHelix.LimiteExcedido(30) }
        val repo = repo(fuente = fuente)

        repo.cargarVideos(emptyList())

        assertEquals(
            EstadoSeguidos.Error(RepositorioCanalesSeguidos.MENSAJE_LIMITE_EXCEDIDO),
            repo.videos.value,
        )
    }

    @Test
    fun cambiarDeCuentaVaciaCachesYListas() = runTest {
        val fuente = fuenteCon(canalesDel(1..3))
        val sesion = SesionFalsa(estado = conectado("100"))
        val repo = repo(sesion = sesion, fuente = fuente)

        repo.cargarVideos(emptyList())
        repo.cargarVideos(emptyList())
        assertEquals(3, fuente.canalesPedidos.size) // la segunda salió de la caché

        sesion.estado = conectado("200")
        fuente.respuestaCanales = { _, _ -> pagina(canal(9)) }
        fuente.respuestaVideos = { _, id -> ResultadoHelix.Ok(listOf(video("nuevo$id", id.toInt(), AHORA))) }
        repo.cargarCanales(emptyList())
        assertEquals(EstadoSeguidos.Cargando, repo.videos.value)

        repo.cargarVideos(emptyList())
        assertEquals(listOf("nuevo9"), repo.videos.value.elementos().map { it.video.vod.id })
    }

    @Test
    fun cerrarSesionDejaLasListasSinSesion() = runTest {
        val sesion = SesionFalsa()
        val repo = repo(sesion = sesion, fuente = fuenteCon(canalesDel(1..3)))
        repo.cargarVideos(emptyList())

        sesion.estado = EstadoSesion.SinSesion()
        repo.cargarVideos(emptyList())

        assertEquals(EstadoSeguidos.SinSesion, repo.videos.value)
        assertEquals(EstadoSeguidos.SinSesion, repo.proximos.value)
    }

    @Test
    fun laCacheDeVideosDuraQuinceMinutos() = runTest {
        val fuente = fuenteCon(canalesDel(1..3))
        val repo = repo(fuente = fuente)

        repo.cargarVideos(emptyList())
        ahora = ahora.plusSeconds(14 * 60)
        repo.cargarVideos(emptyList())
        assertEquals(3, fuente.canalesPedidos.size)

        ahora = ahora.plusSeconds(2 * 60)
        repo.cargarVideos(emptyList())
        assertEquals(6, fuente.canalesPedidos.size)
    }

    @Test
    fun laListaDeCanalesSeCacheaTreintaMinutos() = runTest {
        val fuente = fuenteCon(canalesDel(1..3))
        val repo = repo(fuente = fuente)

        repo.cargarCanales(emptyList())
        ahora = ahora.plusSeconds(29 * 60)
        repo.cargarCanales(emptyList())
        assertEquals(1, fuente.cursoresPedidos.size)

        ahora = ahora.plusSeconds(2 * 60)
        repo.cargarCanales(emptyList())
        assertEquals(2, fuente.cursoresPedidos.size)
    }

    @Test
    fun cerrarLaPantallaCancelaLasPeticionesYDejaLaListaComoEstaba() = runTest {
        val fuente = fuenteCon(canalesDel(1..3))
        val repo = repo(fuente = fuente)
        repo.cargarVideos(emptyList())
        val antes = repo.videos.value
        var canceladas = 0
        fuente.respuestaVideos = { _, _ ->
            try {
                awaitCancellation()
            } finally {
                canceladas++
            }
        }
        ahora = ahora.plusSeconds(3_600)

        val trabajo = launch { repo.cargarVideos(emptyList()) }
        runCurrent()
        trabajo.cancel()
        trabajo.join()

        assertEquals(3, canceladas)
        assertEquals(antes, repo.videos.value)
    }

    // --- Próximos ----------------------------------------------------------------------------

    private fun repoConProximos(
        programados: Map<String, List<DirectoProgramado>>,
        canales: Int = programados.size,
    ): Pair<RepositorioCanalesSeguidos, FuenteFalsa> {
        val fuente = fuenteCon(canalesDel(1..canales))
        fuente.respuestaProximos = { _, id -> ResultadoHelix.Ok(programados[id].orEmpty()) }
        return repo(fuente = fuente) to fuente
    }

    @Test
    fun proximosDescartaPasadosYLosDeMasDeSieteDiasYOrdenaPorCercania() = runTest {
        val (repo, _) = repoConProximos(
            mapOf(
                "1" to listOf(
                    programado("pasado", AHORA.minusSeconds(60)),
                    programado("ya-empezo", AHORA),
                    programado("en-3-dias", AHORA.plusSeconds(3 * 86_400)),
                    programado("a-8-dias", AHORA.plusSeconds(8 * 86_400)),
                ),
                "2" to listOf(
                    programado("en-1-hora", AHORA.plusSeconds(3_600)),
                    programado("justo-7-dias", AHORA.plusSeconds(7 * 86_400)),
                ),
            ),
        )

        repo.cargarProximos(emptyList())

        val lista = repo.proximos.value.elementos()
        assertEquals(listOf("en-1-hora", "en-3-dias", "justo-7-dias"), lista.map { it.programado.id })
        assertEquals(listOf("2", "1", "2"), lista.map { it.idCanal })
        assertEquals("Canal 2", lista.first().nombreCanal)
    }

    @Test
    fun proximosSeLimitaAVeinte() = runTest {
        val (repo, _) = repoConProximos(
            mapOf("1" to (1..30).map { programado("p$it", AHORA.plusSeconds(it * 3_600L)) }),
        )

        repo.cargarProximos(emptyList())

        val ids = repo.proximos.value.elementos().map { it.programado.id }
        assertEquals((1..20).map { "p$it" }, ids)
    }

    @Test
    fun sinNadaQueEnsenarSePidenComoMaximoCincoTandas() = runTest {
        val (repo, fuente) = repoConProximos(emptyMap(), canales = 300)

        repo.cargarProximos(emptyList())

        assertEquals(EstadoSeguidos.Vacio, repo.proximos.value)
        assertEquals(100, fuente.canalesPedidos.size)
    }

    @Test
    fun cargarMasSinNovedadesTambienTieneTopeYConservaLaListaConHayMas() = runTest {
        // Solo el canal 300 (primera tanda) tiene próximos; los otros 299 no tienen nada.
        val (repo, fuente) = repoConProximos(
            mapOf("300" to listOf(programado("p300", AHORA.plusSeconds(3_600)))),
            canales = 300,
        )
        repo.cargarProximos(emptyList())
        assertEquals(20, fuente.canalesPedidos.size)

        repo.cargarMasProximos()

        assertEquals(120, fuente.canalesPedidos.size)
        val lista = repo.proximos.value as EstadoSeguidos.Lista<ProximoSeguido>
        assertEquals(listOf("p300"), lista.elementos.map { it.programado.id })
        assertTrue(lista.hayMas)
    }

    @Test
    fun laInsigniaDeSocioLlegaACanalesVideosYProximos() = runTest {
        val perfiles = PerfilesCanales(
            fuente = { _, ids ->
                ResultadoHelix.Ok(ids.associateWith { PerfilBreve("canal$it", "foto-$it", esPartner = it == "1") })
            },
            alcance = backgroundScope,
        )
        val fuente = fuenteCon(canalesDel(1..2))
        fuente.respuestaProximos = { _, id -> ResultadoHelix.Ok(listOf(programado("p$id", AHORA.plusSeconds(3_600)))) }
        val repo = repo(fuente = fuente, perfiles = perfiles)

        repo.cargarCanales(emptyList())
        repo.cargarVideos(emptyList())
        repo.cargarProximos(emptyList())

        assertEquals(setOf("1"), repo.canales.value.elementos().filter { it.esPartner }.map { it.canal.id }.toSet())
        assertEquals(listOf(false, true), repo.videos.value.elementos().map { it.esPartner })
        assertEquals(listOf(false, true), repo.proximos.value.elementos().map { it.esPartner })
    }

    @Test
    fun proximosSinNingunoEsVacio() = runTest {
        val (repo, _) = repoConProximos(emptyMap(), canales = 3)

        repo.cargarProximos(emptyList())

        assertEquals(EstadoSeguidos.Vacio, repo.proximos.value)
    }

    @Test
    fun proximosSaltaElCanalQueFalla() = runTest {
        val (repo, fuente) = repoConProximos(mapOf("2" to listOf(programado("p2", AHORA.plusSeconds(3_600)))), canales = 3)
        val buena = fuente.respuestaProximos
        fuente.respuestaProximos = { token, id -> if (id == "3") ResultadoHelix.Error("roto") else buena(token, id) }

        repo.cargarProximos(emptyList())

        assertEquals(listOf("p2"), repo.proximos.value.elementos().map { it.programado.id })
    }

    @Test
    fun proximosEsErrorSoloSiNingunCanalContesta() = runTest {
        val (repo, fuente) = repoConProximos(emptyMap(), canales = 3)
        fuente.respuestaProximos = { _, _ -> ResultadoHelix.Error("roto") }

        repo.cargarProximos(emptyList())

        assertEquals(EstadoSeguidos.Error(RepositorioCanalesSeguidos.MENSAJE_ERROR_PROXIMOS), repo.proximos.value)
    }

    @Test
    fun proximosUsaTandasDeVeinteConCuatroALaVez() = runTest {
        // Los canales 45 (primera tanda) y 25 (segunda) tienen próximos.
        val (repo, fuente) = repoConProximos(
            mapOf(
                "45" to listOf(programado("p45", AHORA.plusSeconds(3_600))),
                "25" to listOf(programado("p25", AHORA.plusSeconds(7_200))),
            ),
            canales = 45,
        )
        fuente.esperaMs = 50

        repo.cargarProximos(emptyList())
        assertEquals(20, fuente.canalesPedidos.size)
        assertEquals(4, fuente.simultaneasMaximas)

        repo.cargarMasProximos()
        assertEquals(40, fuente.canalesPedidos.size)
        assertEquals(listOf("p45", "p25"), repo.proximos.value.elementos().map { it.programado.id })
    }

    @Test
    fun proximosCanceladosPasadosYLejanosNoSalenDePuntaAPunta() = runTest {
        // Un directo cancelado ya lo quita ClienteHelix; aquí se comprueba de punta a punta.
        val cuerpo = requireNotNull(javaClass.classLoader?.getResourceAsStream("helix/calendario.json"))
            .use { String(it.readBytes()) }
        val servidor = MockWebServer()
        servidor.enqueue(MockResponse(code = 200, body = cuerpo))
        servidor.start()
        try {
            val cliente = ClienteHelix(
                cliente = OkHttpClient(),
                clientId = "id-de-prueba",
                baseHelix = servidor.url("/helix/"),
                relojSegundos = { Instant.parse("2026-12-22T12:00:00Z").epochSecond },
            )
            val real = fuenteSeguidosDe(cliente)
            val fuente = FuenteFalsa(respuestaCanales = { _, _ -> pagina(canal(1)) })
            val repo = RepositorioCanalesSeguidos(
                proveedorSesion = SesionFalsa(),
                fuente = object : FuenteSeguidosHelix by fuente {
                    override suspend fun proximos(accessToken: String, idCanal: String) =
                        real.proximos(accessToken, idCanal)
                },
                ahoraMs = { AHORA.toEpochMilli() },
            )

            repo.cargarProximos(emptyList())

            // Fuera: el cancelado, los terminados o ya empezados y el que cae a más de 7 días.
            assertEquals(listOf("sin-fin-ni-categoria"), repo.proximos.value.elementos().map { it.programado.id })
        } finally {
            servidor.close()
        }
    }
}
