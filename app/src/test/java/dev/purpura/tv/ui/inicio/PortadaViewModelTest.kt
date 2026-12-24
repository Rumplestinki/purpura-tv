package dev.purpura.tv.ui.inicio

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.portada.EstadoPortada
import dev.purpura.tv.datos.portada.FalloPortada
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PortadaViewModelTest {

    private val despachador = StandardTestDispatcher()
    private val conectado = EstadoSesion.Conectado(login = "usuario", userId = "1")
    private val seguido = Directo("canal", "Canal", "Título", "Juego", 10)
    private val listo = EstadoSiguiendo.Listo(enVivo = listOf(seguido), recomendados = emptyList())
    private val error = EstadoPortada.Error(FalloPortada.SIN_RESPUESTA)

    private val portada = MutableStateFlow<EstadoPortada>(EstadoPortada.Cargando)
    private val siguiendo = MutableStateFlow<EstadoSiguiendo>(EstadoSiguiendo.Cargando)
    private val sesion = MutableStateFlow<EstadoSesion>(conectado)
    private val cargas = mutableListOf<List<String>>()
    private var alCargar: suspend () -> Unit = {}

    private fun crear() = PortadaViewModel(
        portada = portada,
        cargar = { seguidos ->
            cargas += seguidos.map { it.login }
            alCargar()
        },
        siguiendo = siguiendo,
        sesion = sesion,
    )

    @Before
    fun configurar() = Dispatchers.setMain(despachador)

    @After
    fun limpiar() = Dispatchers.resetMain()

    @Test
    fun `espera a saber quien esta en vivo`() = runTest(despachador) {
        val viewModel = crear()
        viewModel.establecerVisible(true)
        runCurrent()
        assertEquals(emptyList<List<String>>(), cargas)

        siguiendo.value = listo
        runCurrent()
        assertEquals(listOf(listOf("canal")), cargas)
    }

    @Test
    fun `si la lista de seguidos falla se pide sin ella`() = runTest(despachador) {
        val viewModel = crear()
        viewModel.establecerVisible(true)
        siguiendo.value = EstadoSiguiendo.Error("fallo")
        runCurrent()
        assertEquals(listOf(emptyList<String>()), cargas)
    }

    @Test
    fun `fuera de la vista no pide nada y al volver pide otra vez`() = runTest(despachador) {
        val viewModel = crear()
        siguiendo.value = listo
        runCurrent()
        assertEquals(0, cargas.size)

        viewModel.establecerVisible(true)
        runCurrent()
        viewModel.establecerVisible(false)
        siguiendo.value = EstadoSiguiendo.Listo(emptyList(), emptyList())
        runCurrent()
        assertEquals(1, cargas.size)

        viewModel.establecerVisible(true)
        runCurrent()
        assertEquals(2, cargas.size)
    }

    @Test
    fun `tras Reintentar el error se ve como carga hasta que termina`() = runTest(despachador) {
        portada.value = error
        siguiendo.value = listo
        val viewModel = crear()
        viewModel.establecerVisible(true)
        runCurrent()
        assertEquals(error, viewModel.estado.value)

        val respuesta = CompletableDeferred<Unit>()
        alCargar = { respuesta.await() }
        viewModel.reintentar()
        runCurrent()
        assertEquals(EstadoPortada.Cargando, viewModel.estado.value)
        assertEquals(2, cargas.size)

        respuesta.complete(Unit)
        runCurrent()
        assertEquals(error, viewModel.estado.value)
    }

    @Test
    fun `al cerrar la sesion se olvida la portada aunque Inicio no se vea`() = runTest(despachador) {
        crear()
        runCurrent()
        sesion.value = EstadoSesion.SinSesion()
        runCurrent()
        assertEquals(listOf(emptyList<String>()), cargas)
    }

    @Test
    fun `no se pide sin sesion ni cuando Siguiendo aun no sabe que entraste`() {
        assertNull(seguidosParaPortada(listo, EstadoSesion.SinConexion))
        assertNull(seguidosParaPortada(listo, EstadoSesion.Restaurando))
        assertNull(seguidosParaPortada(EstadoSiguiendo.SinSesion, conectado))
        assertNull(seguidosParaPortada(EstadoSiguiendo.Cargando, conectado))
        assertEquals(listOf(seguido), seguidosParaPortada(listo, conectado))
        assertEquals(emptyList<Directo>(), seguidosParaPortada(EstadoSiguiendo.SesionCaducada, conectado))
    }
}
