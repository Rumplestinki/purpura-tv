package dev.purpura.tv.ui.canal

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.canal.RepositorioCanal
import dev.purpura.tv.datos.canal.ResultadoCanal
import dev.purpura.tv.datos.canal.ResultadoListaCanal
import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.helix.DirectoProgramado
import dev.purpura.tv.datos.helix.PerfilCanal
import dev.purpura.tv.datos.helix.Vod
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class CanalViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun configurar() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    @Test
    fun paginacionEnUltimosCuatroElementosNoPideDosVecesElMismoCursor() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val bloqueoPagina2 = CompletableDeferred<Unit>()
        val cursoresPedidos = mutableListOf<String?>()
        val vodsIniciales = (1..8).map { vod("v$it") }

        val viewModel = CanalViewModel(
            idCanal = "83232866",
            estadoSesion = sesion,
            cargarCanalEnRepositorio = {
                ResultadoCanal.Ok(
                    perfil = perfil(),
                    vods = ResultadoListaCanal.Ok(vodsIniciales, cursorSiguiente = "cursor_p2"),
                    clips = ResultadoListaCanal.Ok(listOf(clip("c1")), cursorSiguiente = null),
                )
            },
            listarVodsEnRepositorio = { _, cursor ->
                cursoresPedidos.add(cursor)
                bloqueoPagina2.await()
                ResultadoListaCanal.Ok(
                    elementos = listOf(vod("v9"), vod("v10")),
                    cursorSiguiente = "cursor_p2",
                )
            },
            listarClipsEnRepositorio = { _, _ -> ResultadoListaCanal.Ok(emptyList(), null) },
            listarProximosEnRepositorio = { ResultadoListaCanal.Ok(emptyList(), null) },
        )

        runCurrent()

        // Antes de los últimos 4 elementos (tamaño 8 -> umbral índice 4) no pagina
        viewModel.alEnfocarVod(3)
        runCurrent()
        assertTrue(cursoresPedidos.isEmpty())

        // Al llegar a los últimos 4 elementos dispara exactamente una petición
        viewModel.alEnfocarVod(4)
        viewModel.alEnfocarVod(5)
        viewModel.alEnfocarVod(7)
        runCurrent()

        assertEquals(listOf("cursor_p2"), cursoresPedidos)
        val cargando = viewModel.estado.value.vods as EstadoListaCanal.Lista<Vod>
        assertTrue(cargando.cargandoMas)

        // Al completar, si la API devolviera el mismo cursor no debe volver a pedirlo
        bloqueoPagina2.complete(Unit)
        runCurrent()

        val listaFinal = viewModel.estado.value.vods as EstadoListaCanal.Lista<Vod>
        assertFalse(listaFinal.cargandoMas)
        assertEquals(10, listaFinal.elementos.size)

        viewModel.alEnfocarVod(9)
        runCurrent()
        assertEquals(listOf("cursor_p2"), cursoresPedidos)
    }

    @Test
    fun pestanasVaciasEmitenEstadoVacio() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val viewModel = CanalViewModel(
            idCanal = "83232866",
            estadoSesion = sesion,
            cargarCanalEnRepositorio = {
                ResultadoCanal.Ok(
                    perfil = perfil(),
                    vods = ResultadoListaCanal.Ok(emptyList(), cursorSiguiente = null),
                    clips = ResultadoListaCanal.Ok(emptyList(), cursorSiguiente = null),
                )
            },
            listarVodsEnRepositorio = { _, _ -> ResultadoListaCanal.Ok(emptyList(), null) },
            listarClipsEnRepositorio = { _, _ -> ResultadoListaCanal.Ok(emptyList(), null) },
            listarProximosEnRepositorio = { ResultadoListaCanal.Ok(emptyList(), null) },
        )

        runCurrent()

        assertTrue(viewModel.estado.value.perfil is EstadoPerfilCanal.Cargado)
        assertEquals(EstadoListaCanal.Vacio, viewModel.estado.value.vods)
        assertEquals(EstadoListaCanal.Vacio, viewModel.estado.value.clips)
    }

    @Test
    fun errorEnClipsNoAfectaPerfilNiVodsYPermiteReintentarClips() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val viewModel = CanalViewModel(
            idCanal = "83232866",
            estadoSesion = sesion,
            cargarCanalEnRepositorio = {
                ResultadoCanal.Ok(
                    perfil = perfil(),
                    vods = ResultadoListaCanal.Ok(listOf(vod("v1")), cursorSiguiente = null),
                    clips = ResultadoListaCanal.Error("Error clips"),
                )
            },
            listarVodsEnRepositorio = { _, _ -> ResultadoListaCanal.Ok(emptyList(), null) },
            listarClipsEnRepositorio = { _, _ ->
                ResultadoListaCanal.Ok(listOf(clip("c1")), cursorSiguiente = null)
            },
            listarProximosEnRepositorio = { ResultadoListaCanal.Ok(emptyList(), null) },
        )

        runCurrent()
        assertTrue(viewModel.estado.value.perfil is EstadoPerfilCanal.Cargado)
        assertTrue(viewModel.estado.value.vods is EstadoListaCanal.Lista)
        assertEquals(EstadoListaCanal.Error("Error clips"), viewModel.estado.value.clips)

        viewModel.seleccionarPestana(PestanaCanal.Clips)
        assertEquals(PestanaCanal.Clips, viewModel.estado.value.pestanaActiva)

        viewModel.reintentarClips()
        runCurrent()
        val clips = viewModel.estado.value.clips as EstadoListaCanal.Lista<Clip>
        assertEquals(listOf("c1"), clips.elementos.map { it.id })
    }

    @Test
    fun clipsConSesionCaducadaMuestranElMensajeDeErrorDeClips() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val viewModel = CanalViewModel(
            idCanal = "83232866",
            estadoSesion = sesion,
            cargarCanalEnRepositorio = {
                ResultadoCanal.Ok(
                    perfil = perfil(),
                    vods = ResultadoListaCanal.Ok(listOf(vod("v1")), cursorSiguiente = null),
                    clips = ResultadoListaCanal.SesionCaducada,
                )
            },
            listarVodsEnRepositorio = { _, _ -> ResultadoListaCanal.Ok(emptyList(), null) },
            listarClipsEnRepositorio = { _, _ -> ResultadoListaCanal.Ok(emptyList(), null) },
            listarProximosEnRepositorio = { ResultadoListaCanal.Ok(emptyList(), null) },
        )

        runCurrent()
        viewModel.seleccionarPestana(PestanaCanal.Clips)

        val estado = viewModel.estado.value
        assertEquals(PestanaCanal.Clips, estado.pestanaActiva)
        assertEquals(EstadoListaCanal.Error(RepositorioCanal.MENSAJE_ERROR_CLIPS), estado.clips)
    }

    @Test
    fun paginaDeVodsFallidaSePuedeReintentarAlMoverElFoco() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val cursoresPedidos = mutableListOf<String?>()
        var fallar = true
        val viewModel = CanalViewModel(
            idCanal = "83232866",
            estadoSesion = sesion,
            cargarCanalEnRepositorio = {
                ResultadoCanal.Ok(
                    perfil = perfil(),
                    vods = ResultadoListaCanal.Ok((1..8).map { vod("v$it") }, cursorSiguiente = "cursor_p2"),
                    clips = ResultadoListaCanal.Ok((1..8).map { clip("c$it") }, cursorSiguiente = "cursor_c2"),
                )
            },
            listarVodsEnRepositorio = { _, cursor ->
                cursoresPedidos.add(cursor)
                if (fallar) {
                    ResultadoListaCanal.Error("fallo vods")
                } else {
                    ResultadoListaCanal.Ok(listOf(vod("v9")), cursorSiguiente = null)
                }
            },
            listarClipsEnRepositorio = { _, cursor ->
                cursoresPedidos.add("clip:$cursor")
                if (fallar) {
                    ResultadoListaCanal.Error("fallo clips")
                } else {
                    ResultadoListaCanal.Ok(listOf(clip("c9")), cursorSiguiente = null)
                }
            },
            listarProximosEnRepositorio = { ResultadoListaCanal.Ok(emptyList(), null) },
        )
        runCurrent()

        viewModel.alEnfocarVod(7)
        viewModel.alEnfocarClip(7)
        runCurrent()
        assertEquals(listOf<String?>("cursor_p2", "clip:cursor_c2"), cursoresPedidos)
        assertEquals("fallo vods", (viewModel.estado.value.vods as EstadoListaCanal.Lista<Vod>).errorPaginacion)

        fallar = false
        viewModel.alEnfocarVod(6)
        viewModel.alEnfocarClip(6)
        runCurrent()

        assertEquals(
            listOf<String?>("cursor_p2", "clip:cursor_c2", "cursor_p2", "clip:cursor_c2"),
            cursoresPedidos,
        )
        assertEquals(9, (viewModel.estado.value.vods as EstadoListaCanal.Lista<Vod>).elementos.size)
        assertEquals(9, (viewModel.estado.value.clips as EstadoListaCanal.Lista<Clip>).elementos.size)
    }

    @Test
    fun formateoFechasManejaIsoValidoEInvalido() {
        assertTrue(formatearFechaCortaCanal("2026-03-10T18:30:00Z").contains("2026"))
        assertTrue(formatearFechaLargaCanal("2015-02-19T14:30:00Z").contains("2015"))
        assertEquals("", formatearFechaCortaCanal(""))
        assertEquals("", formatearFechaLargaCanal("fecha-rota"))
    }

    @Test
    fun calendarioLentoNoRetrasaElCanalYLuegoMuestraProximos() = runTest(testDispatcher) {
        val respuesta = CompletableDeferred<ResultadoListaCanal<DirectoProgramado>>()
        val viewModel = crearViewModelConProximos { respuesta.await() }

        runCurrent()
        comprobarCanalCargado(viewModel)
        assertEquals(EstadoListaCanal.Cargando, viewModel.estado.value.proximos)
        assertFalse(viewModel.estado.value.mostrarProximos)

        respuesta.complete(ResultadoListaCanal.Ok(listOf(proximo("p1")), null))
        runCurrent()
        assertEquals(EstadoListaCanal.Lista(listOf(proximo("p1"))), viewModel.estado.value.proximos)
        assertTrue(viewModel.estado.value.mostrarProximos)
    }

    @Test
    fun falloDelCalendarioNoTocaPerfilVideosNiClips() = runTest(testDispatcher) {
        val fallos = listOf(
            ResultadoListaCanal.Error("fallo calendario"),
            ResultadoListaCanal.SesionCaducada,
            ResultadoListaCanal.SinSesion,
        )
        fallos.forEach { fallo ->
            val viewModel = crearViewModelConProximos { fallo }

            runCurrent()

            comprobarCanalCargado(viewModel)
            assertTrue(viewModel.estado.value.proximos is EstadoListaCanal.Error)
            assertFalse(viewModel.estado.value.mostrarProximos)
        }
    }

    @Test
    fun canalSinCalendarioNoMuestraProximos() = runTest(testDispatcher) {
        val viewModel = crearViewModelConProximos { ResultadoListaCanal.Ok(emptyList(), null) }

        runCurrent()

        assertEquals(EstadoListaCanal.Vacio, viewModel.estado.value.proximos)
        assertFalse(viewModel.estado.value.mostrarProximos)
    }

    @Test
    fun cambioDeSesionLimpiaYRecargaElCalendario() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        var peticiones = 0
        val viewModel = crearViewModelConProximos(sesion) {
            peticiones++
            ResultadoListaCanal.Ok(listOf(proximo("p$peticiones")), null)
        }
        runCurrent()
        assertTrue(viewModel.estado.value.mostrarProximos)

        sesion.value = EstadoSesion.SinSesion()
        runCurrent()
        assertEquals(EstadoListaCanal.Cargando, viewModel.estado.value.proximos)

        sesion.value = EstadoSesion.Conectado(login = "otro", userId = "200")
        runCurrent()
        assertEquals(EstadoListaCanal.Lista(listOf(proximo("p2"))), viewModel.estado.value.proximos)
    }

    private fun crearViewModelConProximos(
        sesion: MutableStateFlow<EstadoSesion> = MutableStateFlow(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        ),
        listarProximos: suspend (String) -> ResultadoListaCanal<DirectoProgramado>,
    ) = CanalViewModel(
        idCanal = "83232866",
        estadoSesion = sesion,
        cargarCanalEnRepositorio = {
            ResultadoCanal.Ok(
                perfil = perfil(),
                vods = ResultadoListaCanal.Ok(listOf(vod("v1")), cursorSiguiente = null),
                clips = ResultadoListaCanal.Ok(listOf(clip("c1")), cursorSiguiente = null),
            )
        },
        listarVodsEnRepositorio = { _, _ -> ResultadoListaCanal.Ok(emptyList(), null) },
        listarClipsEnRepositorio = { _, _ -> ResultadoListaCanal.Ok(emptyList(), null) },
        listarProximosEnRepositorio = listarProximos,
    )

    private fun comprobarCanalCargado(viewModel: CanalViewModel) {
        val estado = viewModel.estado.value
        assertEquals(EstadoPerfilCanal.Cargado(perfil()), estado.perfil)
        assertEquals(EstadoListaCanal.Lista(listOf(vod("v1"))), estado.vods)
        assertEquals(EstadoListaCanal.Lista(listOf(clip("c1"))), estado.clips)
    }

    private fun proximo(id: String) = DirectoProgramado(
        id = id,
        inicio = Instant.parse("2026-12-26T20:00:00Z"),
        fin = null,
        titulo = "Directo $id",
        categoria = "Just Chatting",
    )

    private fun perfil() = PerfilCanal(
        id = "83232866",
        login = "canal_ejemplo",
        nombreVisible = "Canal Ejemplo",
        descripcion = "Descripción",
        avatarUrl = null,
        bannerUrl = null,
        creadoEn = "2020-01-01T00:00:00Z",
        titulo = "Título",
        categoria = "Just Chatting",
        enVivo = false,
        espectadores = 0,
        seguidores = 1000,
    )

    private fun vod(id: String) = Vod(
        id = id,
        titulo = "VOD $id",
        miniaturaUrl = null,
        duracion = "10:00",
        fecha = "2026-03-10T18:00:00Z",
        vistas = 500,
    )

    private fun clip(id: String) = Clip(
        id = id,
        titulo = "Clip $id",
        miniaturaUrl = null,
        duracionSegundos = 30,
        vistas = 200,
        creador = "autor",
        fecha = "2026-03-10T18:00:00Z",
    )

    @Test
    fun sinConexionDaErrorNoSinSesionYAlConectarCarga() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.SinConexion)
        var reintentos = 0
        val viewModel = crearViewModelSinConexion(sesion) { reintentos++ }
        runCurrent()

        assertEquals(
            EstadoPerfilCanal.Error(GestorSesion.MENSAJE_SIN_CONEXION),
            viewModel.estado.value.perfil,
        )

        viewModel.reintentar()
        assertEquals(1, reintentos)

        sesion.value = EstadoSesion.Conectado(login = "usuario", userId = "100")
        runCurrent()
        assertTrue(viewModel.estado.value.perfil is EstadoPerfilCanal.Cargado)
    }

    @Test
    fun sinConexionNoBorraElCanalYaCargado() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Conectado(login = "usuario", userId = "100"))
        val viewModel = crearViewModelSinConexion(sesion) {}
        runCurrent()
        val antes = viewModel.estado.value
        assertTrue(antes.perfil is EstadoPerfilCanal.Cargado)

        sesion.value = EstadoSesion.SinConexion
        runCurrent()

        assertEquals(antes, viewModel.estado.value)
    }

    private fun crearViewModelSinConexion(
        sesion: MutableStateFlow<EstadoSesion>,
        reintentarConexion: () -> Unit,
    ) = CanalViewModel(
        idCanal = "83232866",
        estadoSesion = sesion,
        cargarCanalEnRepositorio = {
            ResultadoCanal.Ok(
                perfil = perfil(),
                vods = ResultadoListaCanal.Ok(listOf(vod("v1")), cursorSiguiente = null),
                clips = ResultadoListaCanal.Ok(listOf(clip("c1")), cursorSiguiente = null),
            )
        },
        listarVodsEnRepositorio = { _, _ -> ResultadoListaCanal.Ok(emptyList(), null) },
        listarClipsEnRepositorio = { _, _ -> ResultadoListaCanal.Ok(emptyList(), null) },
        listarProximosEnRepositorio = { ResultadoListaCanal.Ok(emptyList(), null) },
        reintentarConexion = reintentarConexion,
    )
}
