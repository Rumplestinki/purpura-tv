package dev.purpura.tv.datos.canal

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.helix.DirectoProgramado
import dev.purpura.tv.datos.helix.PaginaClips
import dev.purpura.tv.datos.helix.PaginaVods
import dev.purpura.tv.datos.helix.PerfilCanal
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.helix.Vod
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RepositorioCanalTest {

    @Test
    fun cargaPerfilVodsYClipsEnParalelo() = runTest {
        val proveedor = SesionCanalFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val perfilIniciado = CompletableDeferred<Unit>()
        val vodsIniciado = CompletableDeferred<Unit>()
        val clipsIniciado = CompletableDeferred<Unit>()

        val helix = HelixCanalFalso(
            respuestaPerfil = { _, _ ->
                perfilIniciado.complete(Unit)
                vodsIniciado.await()
                clipsIniciado.await()
                ResultadoHelix.Ok(perfilEjemplo())
            },
            respuestaVods = { _, _, _ ->
                vodsIniciado.complete(Unit)
                perfilIniciado.await()
                clipsIniciado.await()
                ResultadoHelix.Ok(PaginaVods(listOf(vodEjemplo("v1")), "cursor_v1"))
            },
            respuestaClips = { _, _, _ ->
                clipsIniciado.complete(Unit)
                perfilIniciado.await()
                vodsIniciado.await()
                ResultadoHelix.Ok(PaginaClips(listOf(clipEjemplo("c1")), "cursor_c1"))
            },
        )
        val repo = RepositorioCanal(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargarCanal("83232866") as ResultadoCanal.Ok

        assertEquals("83232866", resultado.perfil.id)
        val vods = resultado.vods as ResultadoListaCanal.Ok
        assertEquals(listOf("v1"), vods.elementos.map { it.id })
        assertEquals("cursor_v1", vods.cursorSiguiente)
        val clips = resultado.clips as ResultadoListaCanal.Ok
        assertEquals(listOf("c1"), clips.elementos.map { it.id })
        assertEquals("cursor_c1", clips.cursorSiguiente)
    }

    @Test
    fun fallaClipsConservaPerfilYVods() = runTest {
        val proveedor = SesionCanalFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val helix = HelixCanalFalso(
            respuestaPerfil = { _, _ -> ResultadoHelix.Ok(perfilEjemplo()) },
            respuestaVods = { _, _, _ ->
                ResultadoHelix.Ok(PaginaVods(listOf(vodEjemplo("v1")), null))
            },
            respuestaClips = { _, _, _ -> ResultadoHelix.Error("Error HTTP 500") },
        )
        val repo = RepositorioCanal(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargarCanal("83232866") as ResultadoCanal.Ok

        assertEquals("Canal Ejemplo", resultado.perfil.nombreVisible)
        val vods = resultado.vods as ResultadoListaCanal.Ok
        assertEquals(listOf("v1"), vods.elementos.map { it.id })
        assertTrue(resultado.clips is ResultadoListaCanal.Error)
        assertEquals(
            RepositorioCanal.MENSAJE_ERROR_CLIPS,
            (resultado.clips as ResultadoListaCanal.Error).mensaje,
        )
    }

    @Test
    fun error401RefrescaTokenYReintentaUnaVez() = runTest {
        val proveedor = SesionCanalFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_viejo", "token_nuevo")),
        )
        val helix = HelixCanalFalso(
            respuestaPerfil = { token, _ ->
                if (token == "token_viejo") ResultadoHelix.NoAutorizado else ResultadoHelix.Ok(perfilEjemplo())
            },
            respuestaVods = { token, _, _ ->
                if (token == "token_viejo") {
                    ResultadoHelix.NoAutorizado
                } else {
                    ResultadoHelix.Ok(PaginaVods(listOf(vodEjemplo("v1")), null))
                }
            },
            respuestaClips = { token, _, _ ->
                if (token == "token_viejo") {
                    ResultadoHelix.NoAutorizado
                } else {
                    ResultadoHelix.Ok(PaginaClips(listOf(clipEjemplo("c1")), null))
                }
            },
        )
        val repo = RepositorioCanal(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargarCanal("83232866")

        assertTrue(resultado is ResultadoCanal.Ok)
        assertEquals(2, proveedor.solicitudesToken)
        assertEquals(2, helix.llamadasPerfil)
        assertEquals(2, helix.llamadasVods)
        assertEquals(2, helix.llamadasClips)
    }

    @Test
    fun error401DosVecesDevuelveSesionCaducada() = runTest {
        val proveedor = SesionCanalFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_1", "token_2", "token_3")),
        )
        val helix = HelixCanalFalso(
            respuestaPerfil = { _, _ -> ResultadoHelix.NoAutorizado },
            respuestaVods = { _, _, _ -> ResultadoHelix.NoAutorizado },
            respuestaClips = { _, _, _ -> ResultadoHelix.NoAutorizado },
        )
        val repo = RepositorioCanal(proveedorSesion = proveedor, fuenteHelix = helix)

        val resultado = repo.cargarCanal("83232866")

        assertEquals(ResultadoCanal.SesionCaducada, resultado)
        assertEquals(2, proveedor.solicitudesToken)
        assertEquals(2, helix.llamadasPerfil)
        assertEquals(2, helix.llamadasVods)
        assertEquals(2, helix.llamadasClips)
    }

    @Test
    fun sinSesionNoHacePeticiones() = runTest {
        val proveedor = SesionCanalFalsa(
            estadoActual = EstadoSesion.SinSesion(),
            tokens = ArrayDeque(listOf("no_usar")),
        )
        val helix = HelixCanalFalso(
            respuestaPerfil = { _, _ -> error("No debe consultar perfil sin sesión") },
            respuestaVods = { _, _, _ -> error("No debe consultar VODs sin sesión") },
            respuestaClips = { _, _, _ -> error("No debe consultar clips sin sesión") },
        )
        val repo = RepositorioCanal(proveedorSesion = proveedor, fuenteHelix = helix)

        assertEquals(ResultadoCanal.SinSesion, repo.cargarCanal("83232866"))
        assertEquals(ResultadoListaCanal.SinSesion, repo.listarVods("83232866", "c1"))
        assertEquals(ResultadoListaCanal.SinSesion, repo.listarClips("83232866", "c1"))
        assertEquals(0, proveedor.solicitudesToken)
        assertEquals(0, helix.llamadasPerfil)
        assertEquals(0, helix.llamadasVods)
        assertEquals(0, helix.llamadasClips)
    }

    @Test
    fun calendario401RenuevaTokenYReintentaUnaVez() = runTest {
        val proveedor = SesionCanalFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_viejo", "token_nuevo")),
        )
        val directo = DirectoProgramado("p1", Instant.parse("2026-12-26T20:00:00Z"), null, "Título", "")
        val helix = helixSoloProximos { token ->
            if (token == "token_viejo") ResultadoHelix.NoAutorizado else ResultadoHelix.Ok(listOf(directo))
        }
        val repo = RepositorioCanal(proveedorSesion = proveedor, fuenteHelix = helix)

        assertEquals(ResultadoListaCanal.Ok(listOf(directo), null), repo.listarProximos("83232866"))
        assertEquals(2, proveedor.solicitudesToken)
        assertEquals(2, helix.llamadasProximos)
    }

    @Test
    fun calendarioConErrorOSinSesionDevuelveSuResultado() = runTest {
        val conectado = SesionCanalFalsa(
            estadoActual = EstadoSesion.Conectado(login = "usuario", userId = "12345"),
            tokens = ArrayDeque(listOf("token_ok")),
        )
        val sinSesion = SesionCanalFalsa(EstadoSesion.SinSesion(), ArrayDeque())
        val helix = helixSoloProximos { ResultadoHelix.Error("Error HTTP 500") }

        assertEquals(
            ResultadoListaCanal.Error(RepositorioCanal.MENSAJE_ERROR_PROXIMOS),
            RepositorioCanal(conectado, helix).listarProximos("83232866"),
        )
        assertEquals(
            ResultadoListaCanal.SinSesion,
            RepositorioCanal(sinSesion, helix).listarProximos("83232866"),
        )
        assertEquals(1, helix.llamadasProximos)
    }

    private fun helixSoloProximos(
        respuesta: suspend (String) -> ResultadoHelix<List<DirectoProgramado>>,
    ) = HelixCanalFalso(
        respuestaPerfil = { _, _ -> error("No debe consultar el perfil") },
        respuestaVods = { _, _, _ -> error("No debe consultar VODs") },
        respuestaClips = { _, _, _ -> error("No debe consultar clips") },
        respuestaProximos = respuesta,
    )

    private fun perfilEjemplo() = PerfilCanal(
        id = "83232866",
        login = "canal_ejemplo",
        nombreVisible = "Canal Ejemplo",
        descripcion = "Descripción de prueba",
        avatarUrl = null,
        bannerUrl = null,
        creadoEn = "2020-01-01T00:00:00Z",
        titulo = "Título",
        categoria = "Just Chatting",
        enVivo = false,
        espectadores = 0,
        seguidores = 5000,
    )

    private fun vodEjemplo(id: String) = Vod(
        id = id,
        titulo = "VOD $id",
        miniaturaUrl = null,
        duracion = "1:00:00",
        fecha = "2026-03-10T18:00:00Z",
        vistas = 100,
    )

    private fun clipEjemplo(id: String) = Clip(
        id = id,
        titulo = "Clip $id",
        miniaturaUrl = null,
        duracionSegundos = 30,
        vistas = 50,
        creador = "creador",
        fecha = "2026-03-10T18:00:00Z",
    )

    private class SesionCanalFalsa(
        override val estadoActual: EstadoSesion,
        private val tokens: ArrayDeque<String?>,
    ) : ProveedorSesionCanal {
        var solicitudesToken: Int = 0
            private set

        override suspend fun tokenVigente(): String? {
            solicitudesToken++
            return if (tokens.isEmpty()) null else tokens.removeFirst()
        }

        override suspend fun renovarToken(tokenRechazado: String): String? = tokenVigente()
    }

    private class HelixCanalFalso(
        private val respuestaPerfil: suspend (String, String) -> ResultadoHelix<PerfilCanal>,
        private val respuestaVods: suspend (String, String, String?) -> ResultadoHelix<PaginaVods>,
        private val respuestaClips: suspend (String, String, String?) -> ResultadoHelix<PaginaClips>,
        private val respuestaProximos: suspend (String) -> ResultadoHelix<List<DirectoProgramado>> = {
            error("cargarCanal no debe pedir el calendario")
        },
    ) : FuenteCanalHelix {
        var llamadasPerfil: Int = 0
            private set
        var llamadasVods: Int = 0
            private set
        var llamadasClips: Int = 0
            private set
        var llamadasProximos: Int = 0
            private set

        override suspend fun listarProximos(
            accessToken: String,
            idCanal: String,
        ): ResultadoHelix<List<DirectoProgramado>> {
            llamadasProximos++
            return respuestaProximos(accessToken)
        }

        override suspend fun obtenerCanal(accessToken: String, idCanal: String): ResultadoHelix<PerfilCanal> {
            llamadasPerfil++
            return respuestaPerfil(accessToken, idCanal)
        }

        override suspend fun listarVods(
            accessToken: String,
            idCanal: String,
            cursor: String?,
        ): ResultadoHelix<PaginaVods> {
            llamadasVods++
            return respuestaVods(accessToken, idCanal, cursor)
        }

        override suspend fun listarClips(
            accessToken: String,
            idCanal: String,
            cursor: String?,
        ): ResultadoHelix<PaginaClips> {
            llamadasClips++
            return respuestaClips(accessToken, idCanal, cursor)
        }
    }
}
