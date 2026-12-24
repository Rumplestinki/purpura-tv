package dev.purpura.tv.ui.siguiendo

import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.seguidos.AHORA
import dev.purpura.tv.datos.seguidos.EstadoSeguidos
import dev.purpura.tv.datos.seguidos.FuenteFalsa
import dev.purpura.tv.datos.seguidos.RepositorioCanalesSeguidos
import dev.purpura.tv.datos.seguidos.SesionFalsa
import dev.purpura.tv.datos.seguidos.canal
import dev.purpura.tv.datos.seguidos.directo
import dev.purpura.tv.datos.seguidos.pagina
import dev.purpura.tv.datos.seguidos.video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SeguidosViewModelTest {

    private val principal = StandardTestDispatcher()
    private var ahora = AHORA

    @Before
    fun configurar() {
        Dispatchers.setMain(principal)
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun fuenteConDosCanales() = FuenteFalsa(
        respuestaCanales = { _, _ -> pagina(canal(1), canal(2)) },
        respuestaVideos = { _, id ->
            ResultadoHelix.Ok(listOf(video("v$id", id.toInt(), AHORA.minusSeconds(100L * id.toLong()))))
        },
    )

    private fun viewModel(
        fuente: FuenteFalsa,
        caratulas: suspend (List<String>) -> Map<String, String?> = { emptyMap() },
    ): SeguidosViewModel {
        val repositorio = RepositorioCanalesSeguidos(
            proveedorSesion = SesionFalsa(),
            fuente = fuente,
            ahoraMs = { ahora.toEpochMilli() },
            despachador = Dispatchers.Unconfined,
        )
        return SeguidosViewModel(
            repositorio = repositorio,
            caratulas = caratulas,
            ahoraMs = { ahora.toEpochMilli() },
            despachador = Dispatchers.Unconfined,
        )
    }

    @Test
    fun resumenPideLosVideosUnaVezAunqueSeAbraDeNuevo() = runTest(principal) {
        val fuente = fuenteConDosCanales()
        val viewModel = viewModel(fuente)
        viewModel.alCambiarEnVivo(listOf(directo("canal1", 10)))

        viewModel.alAbrirPestana(PestanaSiguiendo.RESUMEN)
        runCurrent()
        val pedidosLaPrimeraVez = fuente.canalesPedidos.size
        viewModel.alAbrirPestana(PestanaSiguiendo.RESUMEN)
        viewModel.alAbrirPestana(PestanaSiguiendo.VIDEOS)
        runCurrent()

        assertTrue(viewModel.videos.value is EstadoSeguidos.Lista)
        assertTrue(pedidosLaPrimeraVez > 0)
        assertEquals(pedidosLaPrimeraVez, fuente.canalesPedidos.size)
    }

    @Test
    fun pasadosQuinceMinutosLosVideosSePidenDeNuevo() = runTest(principal) {
        val fuente = fuenteConDosCanales()
        val viewModel = viewModel(fuente)
        viewModel.alCambiarEnVivo(listOf(directo("canal1", 10)))
        viewModel.alAbrirPestana(PestanaSiguiendo.VIDEOS)
        runCurrent()
        val pedidos = fuente.canalesPedidos.size

        ahora = ahora.plusSeconds(EDAD_MAXIMA_LISTA_MS / 1_000 + 1)
        viewModel.alAbrirPestana(PestanaSiguiendo.VIDEOS)
        runCurrent()

        assertTrue(fuente.canalesPedidos.size > pedidos)
    }

    @Test
    fun enVivoNoPideVideosNiProximos() = runTest(principal) {
        val fuente = fuenteConDosCanales()
        val viewModel = viewModel(fuente)
        viewModel.alCambiarEnVivo(listOf(directo("canal1", 10)))

        viewModel.alAbrirPestana(PestanaSiguiendo.EN_VIVO)
        viewModel.alAbrirPestana(PestanaSiguiendo.CANALES)
        viewModel.alAbrirPestana(PestanaSiguiendo.CATEGORIAS)
        runCurrent()

        assertTrue(fuente.canalesPedidos.isEmpty())
    }

    @Test
    fun alCambiarEnVivoSeLeenLosCanales() = runTest(principal) {
        val viewModel = viewModel(fuenteConDosCanales())

        viewModel.alCambiarEnVivo(listOf(directo("canal2", 50)))
        runCurrent()

        val canales = (viewModel.canales.value as EstadoSeguidos.Lista).elementos
        assertEquals(listOf("2", "1"), canales.map { it.canal.id })
        assertTrue(canales.first().enVivo)
    }

    @Test
    fun enVivoSeOrdenaFueraDelHiloPrincipalYGuardaLaListaDeOrigen() = runTest(principal) {
        val viewModel = viewModel(fuenteConDosCanales())
        assertNull(viewModel.enVivoOrdenado.value)
        val origen = listOf(directo("a", 5), directo("b", 50))

        viewModel.alCambiarEnVivo(origen)
        runCurrent()

        val ordenado = viewModel.enVivoOrdenado.value!!
        assertTrue(ordenado.origen === origen)
        assertEquals(listOf("b", "a"), ordenado.ordenado.map { it.login })
    }

    @Test
    fun lasCategoriasSalenConSuCaratulaYSoloPidenLasQueFaltan() = runTest(principal) {
        val pedidas = mutableListOf<List<String>>()
        val viewModel = viewModel(fuenteConDosCanales()) { ids ->
            pedidas += ids
            ids.associateWith { "https://img/$it.jpg" }
        }

        viewModel.alCambiarEnVivo(listOf(directo("canal1", 10, "Just Chatting", "10")))
        runCurrent()
        val primera = (viewModel.categorias.value as EstadoSeguidos.Lista).elementos.single()
        // Llega la siguiente actualización: una categoría ya conocida y otra nueva.
        viewModel.alCambiarEnVivo(
            listOf(directo("canal1", 12, "Just Chatting", "10"), directo("canal2", 5, "Minecraft", "20")),
        )
        runCurrent()

        assertEquals("https://img/10.jpg", primera.caratulaUrl)
        assertEquals(listOf(listOf("10"), listOf("20")), pedidas)
        assertEquals(2, (viewModel.categorias.value as EstadoSeguidos.Lista).elementos.size)
    }

    @Test
    fun sinNadieEnVivoNoHayCategorias() = runTest(principal) {
        val viewModel = viewModel(fuenteConDosCanales())

        viewModel.alCambiarEnVivo(emptyList())
        runCurrent()

        assertEquals(EstadoSeguidos.Vacio, viewModel.categorias.value)
    }

    @Test
    fun laPestanaAbiertaSeRecuerda() = runTest(principal) {
        val viewModel = viewModel(fuenteConDosCanales())

        viewModel.alAbrirPestana(PestanaSiguiendo.CANALES)

        assertEquals(PestanaSiguiendo.CANALES, viewModel.pestanaGuardada)
    }
}
