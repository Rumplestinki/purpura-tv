package dev.purpura.tv.ui.buscar

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.busqueda.ResultadoBusqueda
import dev.purpura.tv.datos.helix.CanalBusqueda
import dev.purpura.tv.datos.helix.Categoria
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BuscarViewModelTest {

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
    fun debounceTresTeclasRapidasEjecutaUnaSolaBusqueda() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val consultas = mutableListOf<String>()
        val almacen = AlmacenRecientesMemoria()
        val viewModel = BuscarViewModel(
            estadoSesion = sesion,
            buscarEnRepositorio = { consulta ->
                consultas.add(consulta)
                ResultadoBusqueda.Ok(
                    canales = listOf(canal("1", "ibai", enVivo = true)),
                    categorias = emptyList(),
                )
            },
            almacenRecientes = almacen,
        )

        runCurrent()
        viewModel.actualizarConsulta("ib")
        advanceTimeBy(150)
        viewModel.actualizarConsulta("iba")
        advanceTimeBy(150)
        viewModel.actualizarConsulta("ibai")
        advanceTimeBy(399)
        runCurrent()

        assertTrue(consultas.isEmpty())

        advanceTimeBy(1)
        runCurrent()

        assertEquals(listOf("ibai"), consultas)
        val estado = viewModel.estado.value as EstadoBusqueda.Resultados
        assertEquals(listOf("ibai"), estado.canales.map { it.login })
        assertEquals(listOf("ibai"), viewModel.recientes.value)
    }

    @Test
    fun cambiarConsultaCancelaBusquedaAnteriorEnCurso() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val bloqueoPrimera = CompletableDeferred<Unit>()
        var primeraCancelada = false
        val almacen = AlmacenRecientesMemoria()
        val viewModel = BuscarViewModel(
            estadoSesion = sesion,
            buscarEnRepositorio = { consulta ->
                if (consulta == "primera") {
                    try {
                        bloqueoPrimera.await()
                    } catch (e: CancellationException) {
                        primeraCancelada = true
                        throw e
                    }
                    ResultadoBusqueda.Ok(
                        canales = listOf(canal("1", "viejo", enVivo = true)),
                        categorias = emptyList(),
                    )
                } else {
                    ResultadoBusqueda.Ok(
                        canales = listOf(canal("2", "nuevo", enVivo = true)),
                        categorias = listOf(categoria("509658", "Just Chatting")),
                    )
                }
            },
            almacenRecientes = almacen,
        )

        runCurrent()
        viewModel.actualizarConsulta("primera")
        advanceTimeBy(400)
        runCurrent()
        assertEquals(EstadoBusqueda.Cargando, viewModel.estado.value)

        viewModel.actualizarConsulta("segunda")
        runCurrent()
        assertTrue(primeraCancelada)

        advanceTimeBy(400)
        runCurrent()
        val estado = viewModel.estado.value as EstadoBusqueda.Resultados
        assertEquals(listOf("nuevo"), estado.canales.map { it.login })
        assertEquals(listOf("509658"), estado.categorias.map { it.id })
    }

    @Test
    fun menosDeDosCaracteresVuelveAInicialSinBuscar() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        var llamadas = 0
        val viewModel = BuscarViewModel(
            estadoSesion = sesion,
            buscarEnRepositorio = {
                llamadas++
                ResultadoBusqueda.Ok(emptyList(), emptyList())
            },
            almacenRecientes = AlmacenRecientesMemoria(),
        )

        runCurrent()
        viewModel.actualizarConsulta("a")
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(EstadoBusqueda.Inicial, viewModel.estado.value)
        assertEquals(0, llamadas)

        viewModel.actualizarConsulta("  x  ")
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(EstadoBusqueda.Inicial, viewModel.estado.value)
        assertEquals(0, llamadas)

        viewModel.buscarAhora()
        runCurrent()
        assertEquals(EstadoBusqueda.Inicial, viewModel.estado.value)
        assertEquals(0, llamadas)
    }

    @Test
    fun recientesGuardaMaximoCincoSinDuplicados() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val almacen = AlmacenRecientesMemoria()
        val viewModel = BuscarViewModel(
            estadoSesion = sesion,
            buscarEnRepositorio = {
                ResultadoBusqueda.Ok(
                    canales = listOf(canal("1", "canal", enVivo = true)),
                    categorias = emptyList(),
                )
            },
            almacenRecientes = almacen,
        )

        runCurrent()
        listOf("uno", "dos", "tres", "cuatro", "cinco", "DOS", "seis").forEach { termino ->
            viewModel.seleccionarReciente(termino)
            runCurrent()
        }

        assertEquals(
            listOf("seis", "DOS", "cinco", "cuatro", "tres"),
            viewModel.recientes.value,
        )
        assertEquals(viewModel.recientes.value, almacen.cargar())
    }

    @Test
    fun sinResultadosYSinSesionEmitenEstadosEsperados() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val viewModel = BuscarViewModel(
            estadoSesion = sesion,
            buscarEnRepositorio = { ResultadoBusqueda.Ok(emptyList(), emptyList()) },
            almacenRecientes = AlmacenRecientesMemoria(),
        )

        runCurrent()
        viewModel.actualizarConsulta("zzzzz")
        advanceTimeBy(400)
        runCurrent()
        assertEquals(EstadoBusqueda.SinResultados, viewModel.estado.value)

        sesion.value = EstadoSesion.SinSesion()
        runCurrent()
        assertEquals(EstadoBusqueda.SinSesion, viewModel.estado.value)
    }

    @Test
    fun consultaEscritaMientrasRestauraBuscaUnaVezAlConectar() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Restaurando)
        val consultas = mutableListOf<String>()
        val viewModel = BuscarViewModel(
            estadoSesion = sesion,
            buscarEnRepositorio = { consulta ->
                consultas.add(consulta)
                ResultadoBusqueda.Ok(listOf(canal("1", "ibai", enVivo = true)), emptyList())
            },
            almacenRecientes = AlmacenRecientesMemoria(),
        )
        runCurrent()

        viewModel.actualizarConsulta("ibai")
        advanceTimeBy(500)
        runCurrent()
        assertTrue(consultas.isEmpty())

        sesion.value = EstadoSesion.Conectado(login = "usuario", userId = "100")
        runCurrent()
        assertEquals(listOf("ibai"), consultas)
        assertTrue(viewModel.estado.value is EstadoBusqueda.Resultados)

        // Un refresco de sesión con resultados en pantalla no repite la búsqueda.
        sesion.value = EstadoSesion.Conectado(login = "usuario", userId = "101")
        runCurrent()
        assertEquals(listOf("ibai"), consultas)
    }

    @Test
    fun recienteElegidoMientrasRestauraBuscaAlConectarYSinConsultaNoPide() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Restaurando)
        val consultas = mutableListOf<String>()
        val viewModel = BuscarViewModel(
            estadoSesion = sesion,
            buscarEnRepositorio = { consulta ->
                consultas.add(consulta)
                ResultadoBusqueda.Ok(listOf(canal("1", "ibai", enVivo = true)), emptyList())
            },
            almacenRecientes = AlmacenRecientesMemoria(listOf("ibai")),
        )
        runCurrent()
        viewModel.seleccionarReciente("ibai")
        runCurrent()
        sesion.value = EstadoSesion.Conectado(login = "usuario", userId = "100")
        runCurrent()
        assertEquals(listOf("ibai"), consultas)

        val sesionVacia = MutableStateFlow<EstadoSesion>(EstadoSesion.Restaurando)
        val otras = mutableListOf<String>()
        val vmVacio = BuscarViewModel(
            estadoSesion = sesionVacia,
            buscarEnRepositorio = { c ->
                otras.add(c)
                ResultadoBusqueda.Ok(emptyList(), emptyList())
            },
            almacenRecientes = AlmacenRecientesMemoria(),
        )
        runCurrent()
        sesionVacia.value = EstadoSesion.Conectado(login = "usuario", userId = "100")
        runCurrent()
        assertTrue(otras.isEmpty())
        assertEquals(EstadoBusqueda.Inicial, vmVacio.estado.value)
    }

    private fun canal(id: String, login: String, enVivo: Boolean) = CanalBusqueda(
        id = id,
        login = login,
        nombreVisible = login,
        avatarUrl = null,
        enVivo = enVivo,
        titulo = "",
        categoria = "",
    )

    private fun categoria(id: String, nombre: String) = Categoria(
        id = id,
        nombre = nombre,
        caratulaUrl = null,
    )

    private class AlmacenRecientesMemoria(
        inicial: List<String> = emptyList(),
    ) : AlmacenRecientes {
        private var datos: List<String> = inicial

        override fun cargar(): List<String> = datos

        override fun guardar(recientes: List<String>) {
            datos = recientes
        }
    }

    @Test
    fun sinConexionDaErrorNoSinSesionYAlConectarBusca() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.SinConexion)
        var reintentos = 0
        val viewModel = BuscarViewModel(
            estadoSesion = sesion,
            buscarEnRepositorio = {
                ResultadoBusqueda.Ok(canales = listOf(canal("1", "ibai", enVivo = true)), categorias = emptyList())
            },
            almacenRecientes = AlmacenRecientesMemoria(),
            reintentarConexion = { reintentos++ },
        )
        runCurrent()

        viewModel.actualizarConsulta("ibai")
        runCurrent()
        assertEquals(EstadoBusqueda.Error(GestorSesion.MENSAJE_SIN_CONEXION), viewModel.estado.value)

        viewModel.reintentar()
        assertEquals(1, reintentos)

        sesion.value = EstadoSesion.Conectado(login = "usuario", userId = "100")
        runCurrent()
        assertTrue(viewModel.estado.value is EstadoBusqueda.Resultados)
    }

    @Test
    fun sinConexionNoBorraLosResultadosQueYaEstabanEnPantalla() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Conectado(login = "usuario", userId = "100"))
        val viewModel = BuscarViewModel(
            estadoSesion = sesion,
            buscarEnRepositorio = {
                ResultadoBusqueda.Ok(canales = listOf(canal("1", "ibai", enVivo = true)), categorias = emptyList())
            },
            almacenRecientes = AlmacenRecientesMemoria(),
        )
        runCurrent()
        viewModel.actualizarConsulta("ibai")
        advanceTimeBy(500)
        runCurrent()
        val antes = viewModel.estado.value
        assertTrue(antes is EstadoBusqueda.Resultados)

        sesion.value = EstadoSesion.SinConexion
        runCurrent()

        assertEquals(antes, viewModel.estado.value)
    }
}
