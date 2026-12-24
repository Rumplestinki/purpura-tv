package dev.purpura.tv.ui.explorar

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.catalogo.CategoriaCatalogo
import dev.purpura.tv.datos.catalogo.EtiquetaCatalogo
import dev.purpura.tv.datos.catalogo.FiltroCategorias
import dev.purpura.tv.datos.catalogo.FiltroDirectos
import dev.purpura.tv.datos.catalogo.FiltrosDisponibles
import dev.purpura.tv.datos.catalogo.GrupoCategorias
import dev.purpura.tv.datos.catalogo.IdiomaDirecto
import dev.purpura.tv.datos.catalogo.OrdenDirectos
import dev.purpura.tv.datos.catalogo.PaginaCatalogo
import dev.purpura.tv.datos.explorar.ResultadoExplorar
import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FiltrosExplorarViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val rpg = EtiquetaCatalogo("r", "RPG")
    private val shooter = EtiquetaCatalogo("s", "Shooter")

    private var ahora = 0L
    private var disponiblesCategorias = FiltrosDisponibles.TODOS
    private var disponiblesDirectos = FiltrosDisponibles.TODOS
    private var responderCategorias: suspend (FiltroCategorias) -> List<String> = { listOf("1", "2", "3") }
    private var etiquetas = listOf(rpg, shooter)
    private var vecesEtiquetas = 0
    private val filtrosCategorias = mutableListOf<List<String>>()
    private val filtrosDirectos = mutableListOf<FiltroDirectos>()
    private var idiomaGuardado: IdiomaDirecto? = null
    private val idiomasGuardados = mutableListOf<IdiomaDirecto?>()

    @Before
    fun configurar() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun crear(
        idioma: IdiomaDirecto? = null,
        categoriaPropia: CategoriaCatalogo? = null,
    ): ExplorarViewModel {
        idiomaGuardado = idioma
        return crearViewModel(categoriaPropia)
    }

    private fun crearViewModel(categoriaPropia: CategoriaCatalogo?) = ExplorarViewModel(
        estadoSesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Conectado(login = "usuario", userId = "100")),
        cargarCategorias = { filtro, _ ->
            filtrosCategorias += filtro.idsEtiquetas
            val ids = responderCategorias(filtro)
            ResultadoExplorar.Ok(PaginaCatalogo(ids.map(::categoria), null, disponiblesCategorias))
        },
        cargarDirectos = { filtro, _ ->
            filtrosDirectos += filtro
            ResultadoExplorar.Ok(PaginaCatalogo(listOf(directo("a"), directo("b")), null, disponiblesDirectos))
        },
        cargarEtiquetas = {
            vecesEtiquetas++
            etiquetas
        },
        ahoraMs = { ahora },
        leerIdioma = { idiomaGuardado },
        guardarIdioma = {
            idiomaGuardado = it
            idiomasGuardados += it
        },
        categoriaPropia = categoriaPropia,
    )

    private fun categoria(id: String) = CategoriaCatalogo(id = id, nombre = "Categoría $id", caratulaUrl = null)

    private fun directo(login: String) = Directo(
        login = login,
        nombreVisible = login,
        titulo = "Título",
        categoria = "Música",
        espectadores = 1,
    )

    private fun ExplorarViewModel.ids() =
        (categorias.estado.value as EstadoLista.Listo).elementos.map { it.id }

    @Test
    fun soloCargaLoQueSeVeYLasEtiquetasAlAbrirSuPanel() = runTest(testDispatcher) {
        val viewModel = crear()
        runCurrent()
        assertEquals(listOf(emptyList<String>()), filtrosCategorias)
        assertEquals(emptyList<FiltroDirectos>(), filtrosDirectos)
        assertEquals(0, vecesEtiquetas)

        viewModel.pedirEtiquetas()
        runCurrent()
        viewModel.pedirEtiquetas()
        runCurrent()
        assertEquals(listOf(rpg, shooter), viewModel.etiquetas.value)
        assertEquals(1, vecesEtiquetas)
    }

    @Test
    fun siLasEtiquetasNoLleganSeVuelvenAPedirLaProximaVez() = runTest(testDispatcher) {
        val viewModel = crear()
        etiquetas = emptyList()
        viewModel.pedirEtiquetas()
        runCurrent()
        assertEquals(emptyList<EtiquetaCatalogo>(), viewModel.etiquetas.value)

        etiquetas = listOf(rpg)
        viewModel.pedirEtiquetas()
        assertNull(viewModel.etiquetas.value)
        runCurrent()
        assertEquals(listOf(rpg), viewModel.etiquetas.value)
    }

    @Test
    fun unFiltroNuevoPasaPorCargandoYLoMismoNoRecarga() = runTest(testDispatcher) {
        val viewModel = crear()
        runCurrent()

        viewModel.elegirCategorias(EleccionCategorias(etiquetas = listOf(rpg, shooter)))
        assertEquals(EstadoLista.Cargando, viewModel.categorias.estado.value)
        runCurrent()
        viewModel.elegirCategorias(EleccionCategorias(etiquetas = listOf(shooter, rpg)))
        runCurrent()

        assertEquals(listOf(emptyList(), listOf("r", "s")), filtrosCategorias)
    }

    @Test
    fun siLlegaOtroFiltroLaRespuestaAnteriorNoSePinta() = runTest(testDispatcher) {
        val viewModel = crear()
        runCurrent()
        val lenta = CompletableDeferred<List<String>>()
        // Responde aunque se cancele, como una petición que ya estaba en vuelo.
        responderCategorias = { filtro ->
            if (filtro.idsEtiquetas == listOf("r")) withContext(NonCancellable) { lenta.await() } else listOf("7")
        }

        viewModel.elegirCategorias(EleccionCategorias(etiquetas = listOf(rpg)))
        runCurrent()
        viewModel.elegirCategorias(EleccionCategorias(etiquetas = listOf(shooter)))
        runCurrent()
        lenta.complete(listOf("9"))
        runCurrent()

        assertEquals(listOf("7"), viewModel.ids())
    }

    @Test
    fun recomendadoPonePrimeroLasCategoriasDeTusCanales() = runTest(testDispatcher) {
        val viewModel = crear()
        viewModel.actualizarCategoriasSeguidas(listOf("3"))
        runCurrent()
        assertEquals(listOf("1", "2", "3"), viewModel.ids())

        viewModel.elegirOrdenCategorias(OrdenCategorias.RECOMENDADO)
        runCurrent()
        assertEquals(listOf("3", "1", "2"), viewModel.ids())
    }

    @Test
    fun siTusCanalesLleganDespuesLaListaRecomendadaSeCorrigeSinCargando() = runTest(testDispatcher) {
        val viewModel = crear()
        viewModel.elegirOrdenCategorias(OrdenCategorias.RECOMENDADO)
        runCurrent()

        viewModel.actualizarCategoriasSeguidas(listOf("2"))
        assertTrue(viewModel.categorias.estado.value is EstadoLista.Listo)
        runCurrent()
        assertEquals(listOf("2", "1", "3"), viewModel.ids())
    }

    @Test
    fun losAccesosIrlYEsportsFiltranYCambianDePestana() = runTest(testDispatcher) {
        val viewModel = crear()
        runCurrent()

        viewModel.abrirAcceso(AccesoExplorar.ESPORTS, "")
        runCurrent()
        assertEquals(PestanaExplorar.CANALES, viewModel.pestana.value)
        assertEquals(listOf(FiltroDirectos(etiqueta = ETIQUETA_ESPORTS)), filtrosDirectos)

        viewModel.abrirAcceso(AccesoExplorar.IRL, "IRL")
        runCurrent()
        assertEquals(PestanaExplorar.CATEGORIAS, viewModel.pestana.value)
        assertEquals(listOf(GrupoCategorias.IRL.idEtiqueta), filtrosCategorias.last())
        assertEquals(2, filtrosCategorias.size)
    }

    @Test
    fun elAccesoDeMusicaAbreSuCategoriaYAlSalirElFocoVuelveAlBoton() = runTest(testDispatcher) {
        val viewModel = crear()
        runCurrent()

        viewModel.abrirAcceso(AccesoExplorar.MUSICA, "Música")
        runCurrent()
        assertEquals(ID_CATEGORIA_MUSICA, viewModel.categoriaSeleccionada.value?.id)
        assertEquals(ID_CATEGORIA_MUSICA, filtrosDirectos.single().idCategoria)

        viewModel.cerrarCategoria()
        assertEquals(RetornoFoco.AccesoMusica, viewModel.retornoFoco.value)
    }

    @Test
    fun unaCategoriaEmpiezaSinLaEtiquetaNiElOrdenDeLaPestana() = runTest(testDispatcher) {
        val viewModel = crear(idioma = IdiomaDirecto.ESPANOL)
        viewModel.abrirAcceso(AccesoExplorar.ESPORTS, "")
        viewModel.elegirOrdenCanales(OrdenDirectos.RECIENTES)
        runCurrent()

        viewModel.abrirCategoria(categoria("1"))
        runCurrent()
        val limpio = FiltroDirectos(idCategoria = "1", idioma = IdiomaDirecto.ESPANOL)
        assertEquals(limpio, filtrosDirectos.last())

        // Y tampoco hereda lo elegido en la categoría anterior.
        viewModel.elegirOrdenCanales(OrdenDirectos.MENOS_ESPECTADORES)
        viewModel.cerrarCategoria()
        viewModel.abrirCategoria(categoria("2"))
        runCurrent()
        assertEquals(limpio.copy(idCategoria = "2"), filtrosDirectos.last())
    }

    @Test
    fun loElegidoEnUnaCategoriaNoTocaLaPestanaNiLaRecarga() = runTest(testDispatcher) {
        val viewModel = crear()
        viewModel.abrirAcceso(AccesoExplorar.ESPORTS, "")
        runCurrent()
        val eleccion = viewModel.eleccionCanales.value
        val lista = viewModel.canales.estado.value
        viewModel.abrirCategoria(categoria("1"))
        runCurrent()

        viewModel.elegirCanales(EleccionCanales(etiqueta = "Drops", orden = OrdenDirectos.RECIENTES))
        runCurrent()
        assertEquals(FiltroDirectos("1", null, "Drops", OrdenDirectos.RECIENTES), filtrosDirectos.last())
        val pedidas = filtrosDirectos.size

        viewModel.cerrarCategoria()
        runCurrent()
        assertEquals(eleccion, viewModel.eleccionCanales.value)
        assertEquals(lista, viewModel.canales.estado.value)
        assertEquals(pedidas, filtrosDirectos.size)
    }

    @Test
    fun elIdiomaElegidoEnUnaCategoriaSeGuardaYPoneAlDiaLaPestana() = runTest(testDispatcher) {
        val viewModel = crear()
        viewModel.abrirAcceso(AccesoExplorar.ESPORTS, "")
        viewModel.abrirCategoria(categoria("1"))
        runCurrent()

        viewModel.elegirCanales(EleccionCanales(idioma = IdiomaDirecto.ESPANOL, etiqueta = "Drops"))
        runCurrent()
        assertEquals(listOf<IdiomaDirecto?>(IdiomaDirecto.ESPANOL), idiomasGuardados)

        viewModel.cerrarCategoria()
        runCurrent()
        assertEquals(
            FiltroDirectos(idioma = IdiomaDirecto.ESPANOL, etiqueta = ETIQUETA_ESPORTS),
            filtrosDirectos.last(),
        )
    }

    @Test
    fun alSalirDeUnaCategoriaLaListaFiltradaSigueSinRecargarse() = runTest(testDispatcher) {
        val viewModel = crear()
        viewModel.elegirCategorias(EleccionCategorias(etiquetas = listOf(rpg)))
        runCurrent()
        val antes = viewModel.categorias.estado.value

        viewModel.abrirCategoria(categoria("2"))
        runCurrent()
        viewModel.cerrarCategoria()
        runCurrent()

        assertEquals(antes, viewModel.categorias.estado.value)
        assertEquals(listOf(rpg), viewModel.eleccionCategorias.value.etiquetas)
        assertEquals(1, filtrosCategorias.count { it == listOf("r") })
    }

    @Test
    fun elIdiomaSeRecuerdaYSoloSeGuardaAlCambiar() = runTest(testDispatcher) {
        val viewModel = crear(idioma = IdiomaDirecto.ESPANOL)
        viewModel.seleccionarPestana(PestanaExplorar.CANALES)
        runCurrent()
        assertEquals(IdiomaDirecto.ESPANOL, filtrosDirectos.single().idioma)

        viewModel.elegirOrdenCanales(OrdenDirectos.MENOS_ESPECTADORES)
        assertEquals(emptyList<IdiomaDirecto?>(), idiomasGuardados)

        viewModel.quitarFiltrosCanales()
        assertEquals(listOf<IdiomaDirecto?>(null), idiomasGuardados)
        assertEquals(OrdenDirectos.MENOS_ESPECTADORES, viewModel.eleccionCanales.value.orden)
    }

    @Test
    fun conLaWebCaidaLaListaSaleIgualYSeSabeQueEsconder() = runTest(testDispatcher) {
        disponiblesCategorias = FiltrosDisponibles.NINGUNO
        val viewModel = crear()
        runCurrent()
        assertEquals(listOf("1", "2", "3"), viewModel.ids())
        assertEquals(FiltrosDisponibles.NINGUNO, viewModel.categorias.filtrosDisponibles.value)
        assertFalse(viewModel.webDisponible.value)

        viewModel.seleccionarPestana(PestanaExplorar.CANALES)
        runCurrent()
        assertTrue(viewModel.webDisponible.value)
    }

    @Test
    fun laActualizacionEnSilencioNoCambiaUnaListaFiltradaPorOtraSinFiltrar() = runTest(testDispatcher) {
        val viewModel = crear()
        viewModel.elegirCategorias(EleccionCategorias(etiquetas = listOf(rpg)))
        runCurrent()
        disponiblesCategorias = FiltrosDisponibles.NINGUNO
        responderCategorias = { listOf("8", "9") }

        ahora = CargadorLista.ANTIGUEDAD_MAXIMA_MS
        viewModel.alAbrirPantalla()
        runCurrent()

        assertEquals(listOf("1", "2", "3"), viewModel.ids())
        assertEquals(FiltrosDisponibles.TODOS, viewModel.categorias.filtrosDisponibles.value)
    }

    @Test
    fun laPaginaDeUnaCategoriaPideSusCanalesYDespuesUnaVezLosDatosDeLaCabecera() = runTest(testDispatcher) {
        val respuesta = CompletableDeferred<List<String>>()
        responderCategorias = { respuesta.await() }
        val viewModel = crear(idioma = IdiomaDirecto.ESPANOL, categoriaPropia = categoria("2").copy(nombre = "Dos"))
        assertEquals("2", viewModel.categoriaSeleccionada.value?.id)
        assertEquals(emptyList<List<String>>(), filtrosCategorias)
        runCurrent()

        // Los canales ya se ven aunque la lista de categorías no haya respondido.
        assertTrue(viewModel.canalesCategoria.estado.value is EstadoLista.Listo)
        assertEquals(listOf(FiltroDirectos("2", IdiomaDirecto.ESPANOL)), filtrosDirectos)
        assertEquals(1, filtrosCategorias.size)

        respuesta.complete(listOf("1", "2"))
        runCurrent()
        assertEquals("Categoría 2", viewModel.categoriaSeleccionada.value?.nombre)

        viewModel.alAbrirCategoria()
        viewModel.elegirOrdenCanales(OrdenDirectos.RECIENTES)
        runCurrent()
        assertEquals(1, filtrosCategorias.size)
        assertEquals(FiltroDirectos("2", IdiomaDirecto.ESPANOL, orden = OrdenDirectos.RECIENTES), filtrosDirectos.last())
    }

    @Test
    fun conLaWebCaidaLaPaginaDeUnaCategoriaNoPideLaListaDeCategorias() = runTest(testDispatcher) {
        disponiblesDirectos = FiltrosDisponibles.SOLO_IDIOMA
        val viewModel = crear(categoriaPropia = categoria("2"))
        runCurrent()

        assertTrue(viewModel.canalesCategoria.estado.value is EstadoLista.Listo)
        assertEquals(emptyList<List<String>>(), filtrosCategorias)
    }

    @Test
    fun alVolverAExplorarSeUsaElIdiomaElegidoEnLaPaginaDeUnaCategoria() = runTest(testDispatcher) {
        val viewModel = crear()
        viewModel.seleccionarPestana(PestanaExplorar.CANALES)
        runCurrent()

        idiomaGuardado = IdiomaDirecto.ESPANOL
        viewModel.alAbrirPantalla()
        runCurrent()

        assertEquals(IdiomaDirecto.ESPANOL, viewModel.eleccionCanales.value.idioma)
        assertEquals(IdiomaDirecto.ESPANOL, filtrosDirectos.last().idioma)
    }
}
