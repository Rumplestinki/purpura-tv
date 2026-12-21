package dev.purpura.tv.ui.siguiendo

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SiguiendoViewModelTest {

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
    fun transicionInicialDeCargandoAListo() = runTest(testDispatcher) {
        val estadoSesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val esperado = EstadoSiguiendo.Listo(
            enVivo = listOf(directo("canal_a", 1_500)),
            recomendados = listOf(directo("canal_b", 800)),
        )
        val viewModel = SiguiendoViewModel(
            estadoSesion = estadoSesion,
            cargarDirectos = { esperado },
        )

        assertEquals(EstadoSiguiendo.Cargando, viewModel.estado.value)

        runCurrent()

        assertEquals(esperado, viewModel.estado.value)
    }

    @Test
    fun cuandoLaSesionPasaDeSinSesionAConectadoRecargaDirectos() = runTest(testDispatcher) {
        val estadoSesion = MutableStateFlow<EstadoSesion>(EstadoSesion.SinSesion())
        var llamadas = 0
        val esperado = EstadoSiguiendo.Listo(
            enVivo = listOf(directo("canal_conectado", 3_000)),
            recomendados = emptyList(),
        )
        val viewModel = SiguiendoViewModel(
            estadoSesion = estadoSesion,
            cargarDirectos = {
                llamadas++
                esperado
            },
        )

        runCurrent()
        assertEquals(EstadoSiguiendo.SinSesion, viewModel.estado.value)
        assertEquals(0, llamadas)

        estadoSesion.value = EstadoSesion.Conectado(login = "usuario", userId = "42")
        runCurrent()

        assertEquals(1, llamadas)
        assertEquals(esperado, viewModel.estado.value)
    }

    @Test
    fun recargaPeriodicaActualizaDatosSinVolverAEmitirCargando() = runTest(testDispatcher) {
        val estadoSesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "77"),
        )
        val primeraCarga = EstadoSiguiendo.Listo(
            enVivo = listOf(directo("canal_1", 1_000)),
            recomendados = emptyList(),
        )
        val segundaCarga = EstadoSiguiendo.Listo(
            enVivo = listOf(directo("canal_1", 2_500)),
            recomendados = listOf(directo("canal_2", 900)),
        )
        var llamadas = 0
        val viewModel = SiguiendoViewModel(
            estadoSesion = estadoSesion,
            cargarDirectos = {
                llamadas++
                if (llamadas == 1) primeraCarga else segundaCarga
            },
        )

        runCurrent()
        assertEquals(primeraCarga, viewModel.estado.value)

        val emisiones = mutableListOf<EstadoSiguiendo>()
        val colector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.estado.collect { emisiones.add(it) }
        }
        emisiones.clear()

        viewModel.establecerVisible(true)
        advanceTimeBy(SiguiendoViewModel.INTERVALO_REFRESCO_MS)
        runCurrent()

        assertEquals(2, llamadas)
        assertEquals(segundaCarga, viewModel.estado.value)
        assertFalse(emisiones.any { it is EstadoSiguiendo.Cargando })

        viewModel.establecerVisible(false)
        advanceTimeBy(SiguiendoViewModel.INTERVALO_REFRESCO_MS * 3)
        runCurrent()

        assertEquals(2, llamadas)
        colector.cancel()
    }

    @Test
    fun errorEnRecargaEnSegundoPlanoMantieneDatosActuales() = runTest(testDispatcher) {
        val estadoSesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "77"),
        )
        val primeraCarga = EstadoSiguiendo.Listo(
            enVivo = listOf(directo("canal_1", 1_000)),
            recomendados = emptyList(),
        )
        var llamadas = 0
        val viewModel = SiguiendoViewModel(
            estadoSesion = estadoSesion,
            cargarDirectos = {
                llamadas++
                if (llamadas == 1) primeraCarga else EstadoSiguiendo.Error("Error temporal")
            },
        )

        runCurrent()
        assertEquals(primeraCarga, viewModel.estado.value)

        viewModel.establecerVisible(true)
        advanceTimeBy(SiguiendoViewModel.INTERVALO_REFRESCO_MS)
        runCurrent()

        assertEquals(2, llamadas)
        assertEquals(primeraCarga, viewModel.estado.value)

        viewModel.establecerVisible(false)
    }

    private fun directo(login: String, espectadores: Int) = Directo(
        login = login,
        nombreVisible = login,
        titulo = "Título",
        categoria = "Categoría",
        espectadores = espectadores,
    )
}
