package dev.purpura.tv.ui.explorar

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.catalogo.CategoriaCatalogo
import dev.purpura.tv.datos.catalogo.CursorCatalogo
import dev.purpura.tv.datos.catalogo.FiltrosDisponibles
import dev.purpura.tv.datos.catalogo.PaginaCatalogo
import dev.purpura.tv.datos.explorar.ResultadoExplorar
import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.CompletableDeferred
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
            ahoraMs = { 0L },
            estadoSesion = estadoSesion,
            cargarCategorias = { _, punto ->
                val cursor = punto?.cursorHelix
                cursoresSolicitados.add(cursor)
                if (cursor == null) {
                    ResultadoExplorar.Ok(
                        paginaCategorias(
                            listOf(
                                categoria("1", "Just Chatting"),
                                categoria("2", "League of Legends"),
                            ),
                            "cursor-pagina-2",
                        ),
                    )
                } else {
                    ResultadoExplorar.Ok(
                        paginaCategorias(
                            listOf(
                                categoria("2", "League of Legends"),
                                categoria("3", "VALORANT"),
                                categoria("4", "Minecraft"),
                            ),
                            null,
                        ),
                    )
                }
            },
            cargarDirectos = { _, _ ->
                ResultadoExplorar.Ok(paginaDirectos(emptyList(), null))
            },
        )

        runCurrent()
        val inicial = viewModel.categorias.estado.value as EstadoLista.Listo
        assertEquals(listOf("1", "2"), inicial.elementos.map { it.id })
        assertTrue(inicial.hayMasPaginas)

        val emisiones = mutableListOf<EstadoLista<CategoriaCatalogo>>()
        val colector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.categorias.estado.collect { emisiones.add(it) }
        }
        emisiones.clear()

        viewModel.categorias.cargarMas()
        runCurrent()

        val finalEstado = viewModel.categorias.estado.value as EstadoLista.Listo
        assertEquals(listOf(null, "cursor-pagina-2"), cursoresSolicitados)
        assertEquals(listOf("1", "2", "3", "4"), finalEstado.elementos.map { it.id })
        assertFalse(finalEstado.hayMasPaginas)
        assertFalse(finalEstado.cargandoMas)
        assertFalse(emisiones.any { it is EstadoLista.Cargando })

        // No vuelve a pedir si ya no hay más cursor
        viewModel.categorias.cargarMas()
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
            ahoraMs = { 0L },
            estadoSesion = estadoSesion,
            cargarCategorias = { _, punto ->
                val cursor = punto?.cursorHelix
                if (cursor == null) {
                    ResultadoExplorar.Ok(
                        paginaCategorias(
                            listOf(categoria("1", "Just Chatting")),
                            "cursor-2",
                        ),
                    )
                } else {
                    ResultadoExplorar.Error("Error temporal")
                }
            },
            cargarDirectos = { _, _ ->
                ResultadoExplorar.Ok(paginaDirectos(emptyList(), null))
            },
        )

        runCurrent()
        viewModel.categorias.cargarMas()
        runCurrent()

        val estado = viewModel.categorias.estado.value as EstadoLista.Listo
        assertEquals(listOf("1"), estado.elementos.map { it.id })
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
            ahoraMs = { 0L },
            estadoSesion = estadoSesion,
            cargarCategorias = { _, _ ->
                ResultadoExplorar.Ok(paginaCategorias(listOf(categoriaElegida), null))
            },
            cargarDirectos = { filtro, _ ->
                assertEquals("509658", filtro.idCategoria)
                ResultadoExplorar.Ok(
                    paginaDirectos(
                        listOf(directo("ibai", 40_000)),
                        null,
                    ),
                )
            },
        )

        runCurrent()
        viewModel.abrirCategoria(categoriaElegida)
        runCurrent()

        assertEquals(categoriaElegida, viewModel.categoriaSeleccionada.value)
        val estadoCategoria = viewModel.canalesCategoria.estado.value as EstadoLista.Listo
        assertEquals(listOf("ibai"), estadoCategoria.elementos.map { it.login })

        viewModel.cerrarCategoria()
        assertNull(viewModel.categoriaSeleccionada.value)
        assertEquals(RetornoFoco.Tarjeta("509658"), viewModel.retornoFoco.value)

        viewModel.consumirRetornoFoco()
        assertNull(viewModel.retornoFoco.value)
    }

    @Test
    fun cerrarCategoriaPublicaIdDeFocoAntesDeLimpiarSeleccionYCambiarDestinoLoBorra() = runTest(testDispatcher) {
        val estadoSesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val primera = categoria("1", "Just Chatting")
        val segunda = categoria("2", "League of Legends")
        val viewModel = ExplorarViewModel(
            ahoraMs = { 0L },
            estadoSesion = estadoSesion,
            cargarCategorias = { _, _ ->
                ResultadoExplorar.Ok(paginaCategorias(listOf(primera, segunda), null))
            },
            cargarDirectos = { _, _ ->
                ResultadoExplorar.Ok(paginaDirectos(emptyList(), null))
            },
        )

        runCurrent()
        viewModel.abrirCategoria(segunda)
        runCurrent()

        var idAlCerrarSeleccion: RetornoFoco? = null
        val colector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.categoriaSeleccionada.collect { seleccionada ->
                if (seleccionada == null) {
                    idAlCerrarSeleccion = viewModel.retornoFoco.value
                }
            }
        }

        viewModel.cerrarCategoria()

        assertNull(viewModel.categoriaSeleccionada.value)
        assertEquals(RetornoFoco.Tarjeta("2"), viewModel.retornoFoco.value)
        assertEquals(RetornoFoco.Tarjeta("2"), idAlCerrarSeleccion)

        viewModel.limpiarSeleccionAlCambiarDestino()
        assertNull(viewModel.retornoFoco.value)
        assertNull(viewModel.categoriaSeleccionada.value)

        // Tras cambiar de destino, un cierre posterior no recupera la categoría anterior
        viewModel.cerrarCategoria()
        assertNull(viewModel.retornoFoco.value)

        colector.cancel()
    }

    @Test
    fun sinSesionEmiteEstadoSinSesionSinConsultar() = runTest(testDispatcher) {
        val estadoSesion = MutableStateFlow<EstadoSesion>(EstadoSesion.SinSesion())
        var llamadas = 0
        val viewModel = ExplorarViewModel(
            ahoraMs = { 0L },
            estadoSesion = estadoSesion,
            cargarCategorias = { _, _ ->
                llamadas++
                ResultadoExplorar.Ok(paginaCategorias(emptyList(), null))
            },
            cargarDirectos = { _, _ ->
                llamadas++
                ResultadoExplorar.Ok(paginaDirectos(emptyList(), null))
            },
        )

        runCurrent()

        assertEquals(EstadoLista.SinSesion, viewModel.categorias.estado.value)
        assertEquals(0, llamadas)
    }

    private fun categoria(id: String, nombre: String) = CategoriaCatalogo(
        id = id,
        nombre = nombre,
        caratulaUrl = "https://img.example/$id.jpg",
    )

    private fun punto(cursor: String?) =
        cursor?.let { CursorCatalogo(it, emptySet(), FiltrosDisponibles.TODOS) }

    private fun paginaCategorias(categorias: List<CategoriaCatalogo>, siguiente: String?) =
        PaginaCatalogo(categorias, punto(siguiente), FiltrosDisponibles.TODOS)

    private fun paginaDirectos(directos: List<Directo>, siguiente: String?) =
        PaginaCatalogo(directos, punto(siguiente), FiltrosDisponibles.TODOS)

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
            ahoraMs = { 0L },
            estadoSesion = sesion,
            cargarCategorias = { _, _ ->
                ResultadoExplorar.Ok(paginaCategorias(listOf(categoria("1", "Just Chatting")), null))
            },
            cargarDirectos = { _, _ -> ResultadoExplorar.Ok(paginaDirectos(emptyList(), null)) },
            reintentarConexion = { reintentos++ },
        )
        runCurrent()

        assertEquals(EstadoLista.Error(GestorSesion.MENSAJE_SIN_CONEXION), viewModel.categorias.estado.value)

        viewModel.reintentar()
        assertEquals(1, reintentos)

        sesion.value = EstadoSesion.Conectado(login = "usuario", userId = "100")
        runCurrent()
        assertTrue(viewModel.categorias.estado.value is EstadoLista.Listo)
    }

    @Test
    fun sinConexionNoBorraLasCategoriasYaCargadas() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Conectado(login = "usuario", userId = "100"))
        val viewModel = ExplorarViewModel(
            ahoraMs = { 0L },
            estadoSesion = sesion,
            cargarCategorias = { _, _ ->
                ResultadoExplorar.Ok(paginaCategorias(listOf(categoria("1", "Just Chatting")), null))
            },
            cargarDirectos = { _, _ -> ResultadoExplorar.Ok(paginaDirectos(emptyList(), null)) },
        )
        runCurrent()
        val antes = viewModel.categorias.estado.value

        sesion.value = EstadoSesion.SinConexion
        runCurrent()

        assertEquals(antes, viewModel.categorias.estado.value)
        assertTrue(antes is EstadoLista.Listo)
    }

    /** Explorar con reloj y respuestas que cada prueba cambia a mano. */
    private inner class Escenario(paginas: Map<String?, PaginaCatalogo<CategoriaCatalogo>>) {
        val minuto = 60_000L
        var ahora = 0L
        var respuesta: suspend (String?) -> ResultadoExplorar<PaginaCatalogo<CategoriaCatalogo>> =
            { ResultadoExplorar.Ok(paginas.getValue(it)) }
        var directos: ResultadoExplorar<PaginaCatalogo<Directo>> = ResultadoExplorar.Ok(paginaDirectos(emptyList(), null))
        val pedidas = mutableListOf<String?>()
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Conectado(login = "usuario", userId = "100"))
        val viewModel = ExplorarViewModel(
            ahoraMs = { ahora },
            estadoSesion = sesion,
            cargarCategorias = { _, punto ->
                val cursor = punto?.cursorHelix
                pedidas.add(cursor)
                respuesta(cursor)
            },
            cargarDirectos = { _, _ -> directos },
        )

        fun ids() = (viewModel.categorias.estado.value as EstadoLista.Listo).elementos.map { it.id }
    }

    private fun pagina(vararg ids: String, siguiente: String? = null) =
        paginaCategorias(ids.map { categoria(it, "Categoría $it") }, siguiente)

    @Test
    fun alVolverSoloActualizaSiPasaron15MinutosYSinPasarPorCargando() = runTest(testDispatcher) {
        val escenario = Escenario(mapOf(null to pagina("1", "2", "3")))
        val viewModel = escenario.viewModel
        runCurrent()
        val emisiones = mutableListOf<EstadoLista<CategoriaCatalogo>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.categorias.estado.collect { emisiones.add(it) }
        }
        escenario.respuesta = { ResultadoExplorar.Ok(pagina("3", "4", "1")) }

        escenario.ahora = 5 * escenario.minuto
        viewModel.alAbrirPantalla()
        runCurrent()
        assertEquals(1, escenario.pedidas.size)

        escenario.ahora = 20 * escenario.minuto
        viewModel.alAbrirPantalla()
        runCurrent()
        assertEquals(listOf("3", "4", "1"), escenario.ids())
        assertFalse(emisiones.any { it is EstadoLista.Cargando })

        // La antigüedad se cuenta desde la última actualización.
        escenario.ahora = 25 * escenario.minuto
        viewModel.alAbrirPantalla()
        runCurrent()
        assertEquals(2, escenario.pedidas.size)
    }

    @Test
    fun siFallaLaActualizacionConservaLaListaYLoIntentaLaProximaVez() = runTest(testDispatcher) {
        val escenario = Escenario(mapOf(null to pagina("1", "2")))
        runCurrent()
        escenario.ahora = 20 * escenario.minuto

        listOf(ResultadoExplorar.Error("x"), ResultadoExplorar.SesionCaducada).forEach { fallo ->
            escenario.respuesta = { fallo }
            escenario.viewModel.alAbrirPantalla()
            runCurrent()
            assertEquals(listOf("1", "2"), escenario.ids())
        }

        escenario.respuesta = { ResultadoExplorar.Ok(pagina("2", "1")) }
        escenario.viewModel.alAbrirPantalla()
        runCurrent()
        assertEquals(listOf("2", "1"), escenario.ids())
    }

    @Test
    fun alActualizarRecargaTodasLasPaginasYLaEnfocadaSigueEnSuPuesto() = runTest(testDispatcher) {
        val escenario = Escenario(
            mapOf(null to pagina("1", "2", siguiente = "b"), "b" to pagina("3", "4", siguiente = "c")),
        )
        val viewModel = escenario.viewModel
        runCurrent()
        viewModel.categorias.cargarMas()
        runCurrent()
        viewModel.categorias.claveEnfocada = "3"
        val nuevas = mapOf(null to pagina("3", "5", siguiente = "b"), "b" to pagina("1", "2", siguiente = "d"))
        escenario.respuesta = { ResultadoExplorar.Ok(nuevas.getValue(it)) }
        escenario.pedidas.clear()

        escenario.ahora = 20 * escenario.minuto
        viewModel.alAbrirPantalla()
        runCurrent()

        assertEquals(listOf(null, "b"), escenario.pedidas)
        assertEquals(listOf("5", "1", "3", "2"), escenario.ids())
        escenario.respuesta = { ResultadoExplorar.Ok(pagina("6")) }
        viewModel.categorias.cargarMas()
        runCurrent()
        assertEquals("d", escenario.pedidas.last())
    }

    @Test
    fun cargarMasTienePrioridadSobreLaActualizacionEnSilencio() = runTest(testDispatcher) {
        val escenario = Escenario(mapOf(null to pagina("1", "2", siguiente = "b"), "b" to pagina("3")))
        runCurrent()
        val deSiempre = escenario.respuesta
        val nuncaLlega = CompletableDeferred<ResultadoExplorar<PaginaCatalogo<CategoriaCatalogo>>>()
        escenario.respuesta = { nuncaLlega.await() }
        escenario.ahora = 20 * escenario.minuto
        escenario.viewModel.alAbrirPantalla()
        runCurrent()

        escenario.respuesta = deSiempre
        escenario.viewModel.categorias.cargarMas()
        runCurrent()
        nuncaLlega.complete(ResultadoExplorar.Ok(pagina("9")))
        runCurrent()

        assertEquals(listOf("1", "2", "3"), escenario.ids())
    }

    @Test
    fun siAlVolverNoHabiaRedActualizaAlReconectar() = runTest(testDispatcher) {
        val escenario = Escenario(mapOf(null to pagina("1", "2")))
        runCurrent()
        val conectado = escenario.sesion.value
        escenario.ahora = 20 * escenario.minuto
        escenario.sesion.value = EstadoSesion.SinConexion
        runCurrent()
        escenario.viewModel.alAbrirPantalla()
        runCurrent()
        assertEquals(1, escenario.pedidas.size)

        escenario.respuesta = { ResultadoExplorar.Ok(pagina("2", "1")) }
        escenario.sesion.value = conectado
        runCurrent()
        assertEquals(listOf("2", "1"), escenario.ids())
    }

    @Test
    fun laCategoriaAbiertaTambienSeActualizaYConservaElDirectoEnfocado() = runTest(testDispatcher) {
        val escenario = Escenario(mapOf(null to pagina("1")))
        val viewModel = escenario.viewModel
        fun logins() = (viewModel.canalesCategoria.estado.value as EstadoLista.Listo).elementos.map { it.login }
        fun directos(vararg logins: String) =
            ResultadoExplorar.Ok(paginaDirectos(logins.map { directo(it, 10) }, null))
        runCurrent()
        escenario.directos = directos("a", "b", "c")
        viewModel.abrirCategoria(categoria("1", "Categoría 1"))
        runCurrent()
        viewModel.canalesCategoria.claveEnfocada = "b"
        escenario.directos = directos("c", "d", "e")

        escenario.ahora = 5 * escenario.minuto
        viewModel.alAbrirCategoria()
        runCurrent()
        assertEquals(listOf("a", "b", "c"), logins())

        escenario.ahora = 180 * escenario.minuto
        viewModel.alAbrirCategoria()
        runCurrent()
        assertEquals(listOf("c", "b", "d", "e"), logins())
    }

    @Test
    fun cargarMasNoCuentaComoCambioDeOrden() {
        assertFalse(cambioElOrden(listOf("1", "2"), listOf("1", "2", "3")))
        assertTrue(cambioElOrden(listOf("1", "2"), listOf("2", "1", "3")))
        assertTrue(cambioElOrden(listOf("1", "2"), listOf("1")))
    }
}
