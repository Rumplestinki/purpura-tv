package dev.purpura.tv.ui.explorar

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.explorar.ResultadoExplorar
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.PaginaCategorias
import dev.purpura.tv.datos.helix.PaginaDirectos
import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExplorarViewModelTest {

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
    fun paginacionAgregaCategoriasSinDuplicadosYSinVolverACargando() = runTest(testDispatcher) {
        val estadoSesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val cursoresSolicitados = mutableListOf<String?>()
        val viewModel = ExplorarViewModel(
            estadoSesion = estadoSesion,
            cargarCategorias = { cursor ->
                cursoresSolicitados.add(cursor)
                if (cursor == null) {
                    ResultadoExplorar.Ok(
                        PaginaCategorias(
                            categorias = listOf(
                                categoria("1", "Just Chatting"),
                                categoria("2", "League of Legends"),
                            ),
                            cursorSiguiente = "cursor-pagina-2",
                        ),
                    )
                } else {
                    ResultadoExplorar.Ok(
                        PaginaCategorias(
                            categorias = listOf(
                                categoria("2", "League of Legends"),
                                categoria("3", "VALORANT"),
                                categoria("4", "Minecraft"),
                            ),
                            cursorSiguiente = null,
                        ),
                    )
                }
            },
            cargarDirectosCategoria = { _, _ ->
                ResultadoExplorar.Ok(PaginaDirectos(emptyList(), null))
            },
        )

        runCurrent()
        val inicial = viewModel.estado.value as EstadoExplorar.Listo
        assertEquals(listOf("1", "2"), inicial.categorias.map { it.id })
        assertTrue(inicial.hayMasPaginas)

        val emisiones = mutableListOf<EstadoExplorar>()
        val colector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.estado.collect { emisiones.add(it) }
        }
        emisiones.clear()

        viewModel.cargarMasCategorias()
        runCurrent()

        val finalEstado = viewModel.estado.value as EstadoExplorar.Listo
        assertEquals(listOf(null, "cursor-pagina-2"), cursoresSolicitados)
        assertEquals(listOf("1", "2", "3", "4"), finalEstado.categorias.map { it.id })
        assertFalse(finalEstado.hayMasPaginas)
        assertFalse(finalEstado.cargandoMas)
        assertFalse(emisiones.any { it is EstadoExplorar.Cargando })

        // No vuelve a pedir si ya no hay más cursor
        viewModel.cargarMasCategorias()
        runCurrent()
        assertEquals(2, cursoresSolicitados.size)

        colector.cancel()
    }

    @Test
    fun errorEnPaginacionMantieneCategoriasCargadas() = runTest(testDispatcher) {
        val estadoSesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val viewModel = ExplorarViewModel(
            estadoSesion = estadoSesion,
            cargarCategorias = { cursor ->
                if (cursor == null) {
                    ResultadoExplorar.Ok(
                        PaginaCategorias(
                            categorias = listOf(categoria("1", "Just Chatting")),
                            cursorSiguiente = "cursor-2",
                        ),
                    )
                } else {
                    ResultadoExplorar.Error("Error temporal")
                }
            },
            cargarDirectosCategoria = { _, _ ->
                ResultadoExplorar.Ok(PaginaDirectos(emptyList(), null))
            },
        )

        runCurrent()
        viewModel.cargarMasCategorias()
        runCurrent()

        val estado = viewModel.estado.value as EstadoExplorar.Listo
        assertEquals(listOf("1"), estado.categorias.map { it.id })
        assertFalse(estado.cargandoMas)
        assertTrue(estado.hayMasPaginas)
    }

    @Test
    fun abrirYCerrarCategoriaCargaDirectosYMarcaRestauracionDeFoco() = runTest(testDispatcher) {
        val estadoSesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val categoriaElegida = categoria("509658", "Just Chatting")
        val viewModel = ExplorarViewModel(
            estadoSesion = estadoSesion,
            cargarCategorias = {
                ResultadoExplorar.Ok(PaginaCategorias(listOf(categoriaElegida), null))
            },
            cargarDirectosCategoria = { idCategoria, _ ->
                assertEquals("509658", idCategoria)
                ResultadoExplorar.Ok(
                    PaginaDirectos(
                        directos = listOf(directo("ibai", 40_000)),
                        cursorSiguiente = null,
                    ),
                )
            },
        )

        runCurrent()
        viewModel.abrirCategoria(categoriaElegida)
        runCurrent()

        assertEquals(categoriaElegida, viewModel.categoriaSeleccionada.value)
        val estadoCategoria = viewModel.estadoCategoria.value as EstadoCategoriaDirectos.Listo
        assertEquals(listOf("ibai"), estadoCategoria.directos.map { it.login })

        viewModel.cerrarCategoria()
        assertNull(viewModel.categoriaSeleccionada.value)
        assertEquals("509658", viewModel.idCategoriaParaRestaurarFoco.value)

        viewModel.consumirRestauracionFoco()
        assertNull(viewModel.idCategoriaParaRestaurarFoco.value)
    }

    @Test
    fun cerrarCategoriaPublicaIdDeFocoAntesDeLimpiarSeleccionYCambiarDestinoLoBorra() = runTest(testDispatcher) {
        val estadoSesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val primera = categoria("1", "Just Chatting")
        val segunda = categoria("2", "League of Legends")
        val viewModel = ExplorarViewModel(
            estadoSesion = estadoSesion,
            cargarCategorias = {
                ResultadoExplorar.Ok(PaginaCategorias(listOf(primera, segunda), null))
            },
            cargarDirectosCategoria = { _, _ ->
                ResultadoExplorar.Ok(PaginaDirectos(emptyList(), null))
            },
        )

        runCurrent()
        viewModel.abrirCategoria(segunda)
        runCurrent()

        var idAlCerrarSeleccion: String? = null
        val colector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.categoriaSeleccionada.collect { seleccionada ->
                if (seleccionada == null) {
                    idAlCerrarSeleccion = viewModel.idCategoriaParaRestaurarFoco.value
                }
            }
        }

        viewModel.cerrarCategoria()

        assertNull(viewModel.categoriaSeleccionada.value)
        assertEquals("2", viewModel.idCategoriaParaRestaurarFoco.value)
        assertEquals("2", idAlCerrarSeleccion)

        viewModel.limpiarSeleccionAlCambiarDestino()
        assertNull(viewModel.idCategoriaParaRestaurarFoco.value)
        assertNull(viewModel.categoriaSeleccionada.value)

        // Tras cambiar de destino, un cierre posterior no recupera la categoría anterior
        viewModel.cerrarCategoria()
        assertNull(viewModel.idCategoriaParaRestaurarFoco.value)

        colector.cancel()
    }

    @Test
    fun sinSesionEmiteEstadoSinSesionSinConsultar() = runTest(testDispatcher) {
        val estadoSesion = MutableStateFlow<EstadoSesion>(EstadoSesion.SinSesion())
        var llamadas = 0
        val viewModel = ExplorarViewModel(
            estadoSesion = estadoSesion,
            cargarCategorias = {
                llamadas++
                ResultadoExplorar.Ok(PaginaCategorias(emptyList(), null))
            },
            cargarDirectosCategoria = { _, _ ->
                llamadas++
                ResultadoExplorar.Ok(PaginaDirectos(emptyList(), null))
            },
        )

        runCurrent()

        assertEquals(EstadoExplorar.SinSesion, viewModel.estado.value)
        assertEquals(0, llamadas)
    }

    private fun categoria(id: String, nombre: String) = Categoria(
        id = id,
        nombre = nombre,
        caratulaUrl = "https://img.example/$id.jpg",
    )

    private fun directo(login: String, espectadores: Int) = Directo(
        login = login,
        nombreVisible = login,
        titulo = "Título",
        categoria = "Just Chatting",
        espectadores = espectadores,
    )

    @Test
    fun sinConexionDaErrorYNoSinSesionYAlConectarCarga() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.SinConexion)
        var reintentos = 0
        val viewModel = ExplorarViewModel(
            estadoSesion = sesion,
            cargarCategorias = {
                ResultadoExplorar.Ok(PaginaCategorias(listOf(categoria("1", "Just Chatting")), null))
            },
            cargarDirectosCategoria = { _, _ -> ResultadoExplorar.Ok(PaginaDirectos(emptyList(), null)) },
            reintentarConexion = { reintentos++ },
        )
        runCurrent()

        assertEquals(EstadoExplorar.Error(GestorSesion.MENSAJE_SIN_CONEXION), viewModel.estado.value)

        viewModel.reintentarCategorias()
        assertEquals(1, reintentos)

        sesion.value = EstadoSesion.Conectado(login = "usuario", userId = "100")
        runCurrent()
        assertTrue(viewModel.estado.value is EstadoExplorar.Listo)
    }

    @Test
    fun sinConexionNoBorraLasCategoriasYaCargadas() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Conectado(login = "usuario", userId = "100"))
        val viewModel = ExplorarViewModel(
            estadoSesion = sesion,
            cargarCategorias = {
                ResultadoExplorar.Ok(PaginaCategorias(listOf(categoria("1", "Just Chatting")), null))
            },
            cargarDirectosCategoria = { _, _ -> ResultadoExplorar.Ok(PaginaDirectos(emptyList(), null)) },
        )
        runCurrent()
        val antes = viewModel.estado.value

        sesion.value = EstadoSesion.SinConexion
        runCurrent()

        assertEquals(antes, viewModel.estado.value)
        assertTrue(antes is EstadoExplorar.Listo)
    }
}
