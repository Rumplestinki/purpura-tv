package dev.purpura.tv.ui.mosaico

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.busqueda.ResultadoBusqueda
import dev.purpura.tv.datos.helix.CanalBusqueda
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.player.mosaico.CanalMosaico
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AgregarMosaicoViewModelTest {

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
    fun seguidosOrdenadosPorEspectadoresYFiltraLosDelMosaicoSinMayusculas() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val viewModel = AgregarMosaicoViewModel(
            estadoSesion = sesion,
            cargarSeguidos = {
                EstadoSiguiendo.Listo(
                    enVivo = listOf(
                        directo("chico", espectadores = 50),
                        directo("Ibai", espectadores = 40_000),
                        directo("grande", espectadores = 12_000),
                        directo("mediano", espectadores = 3_500),
                    ),
                    recomendados = listOf(directo("recomendado", espectadores = 99_000)),
                )
            },
            buscar = { ResultadoBusqueda.Ok(emptyList(), emptyList()) },
            loginsIniciales = setOf("IBAI"),
        )

        runCurrent()

        val estado = viewModel.estado.value as EstadoAgregarMosaico.Lista
        assertFalse(estado.esBusqueda)
        assertEquals(
            listOf("grande", "mediano", "chico"),
            estado.canales.map { it.login },
        )
        assertEquals(listOf(12_000, 3_500, 50), estado.canales.map { it.espectadores })
    }

    @Test
    fun busquedaDevuelveSoloCanalesEnVivoSinCategoriasYFiltraLosDelMosaico() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val viewModel = AgregarMosaicoViewModel(
            estadoSesion = sesion,
            cargarSeguidos = { EstadoSiguiendo.Listo(emptyList(), emptyList()) },
            buscar = {
                ResultadoBusqueda.Ok(
                    canales = listOf(
                        canalBusqueda("1", "EnMosaico", enVivo = true),
                        canalBusqueda("2", "offline", enVivo = false),
                        canalBusqueda("3", "rubius", enVivo = true, categoria = "Just Chatting"),
                        canalBusqueda("4", "auronplay", enVivo = true, categoria = "Minecraft"),
                    ),
                    categorias = listOf(Categoria(id = "509658", nombre = "Just Chatting", caratulaUrl = null)),
                )
            },
            loginsIniciales = setOf("enmosaico"),
        )

        runCurrent()
        viewModel.actualizarConsulta("ru")
        advanceTimeBy(399)
        runCurrent()
        assertEquals(EstadoAgregarMosaico.NadieEnVivo, viewModel.estado.value)

        advanceTimeBy(1)
        runCurrent()

        val estado = viewModel.estado.value as EstadoAgregarMosaico.Lista
        assertTrue(estado.esBusqueda)
        assertEquals(listOf("rubius", "auronplay"), estado.canales.map { it.login })
        assertTrue(estado.canales.all { it.espectadores == null && it.esAvatar })
    }

    @Test
    fun menosDeDosLetrasVuelveASeguidosSinBuscar() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        var busquedas = 0
        val viewModel = AgregarMosaicoViewModel(
            estadoSesion = sesion,
            cargarSeguidos = {
                EstadoSiguiendo.Listo(
                    enVivo = listOf(directo("seguido1", espectadores = 500)),
                    recomendados = emptyList(),
                )
            },
            buscar = {
                busquedas++
                ResultadoBusqueda.Ok(
                    canales = listOf(canalBusqueda("1", "buscado", enVivo = true)),
                    categorias = emptyList(),
                )
            },
        )

        runCurrent()
        viewModel.actualizarConsulta("bu")
        advanceTimeBy(400)
        runCurrent()
        assertEquals(1, busquedas)
        assertEquals(
            listOf("buscado"),
            (viewModel.estado.value as EstadoAgregarMosaico.Lista).canales.map { it.login },
        )

        viewModel.actualizarConsulta("b")
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(1, busquedas)
        val estadoUno = viewModel.estado.value as EstadoAgregarMosaico.Lista
        assertFalse(estadoUno.esBusqueda)
        assertEquals(listOf("seguido1"), estadoUno.canales.map { it.login })

        viewModel.actualizarConsulta(" ")
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(1, busquedas)
        val estadoVacio = viewModel.estado.value as EstadoAgregarMosaico.Lista
        assertFalse(estadoVacio.esBusqueda)
        assertEquals(listOf("seguido1"), estadoVacio.canales.map { it.login })
    }

    @Test
    fun respuestaViejaDescartadaNoPisaBusquedaMasNueva() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val respuestaVieja = CompletableDeferred<ResultadoBusqueda>()
        val respuestaNueva = CompletableDeferred<ResultadoBusqueda>()
        val viewModel = AgregarMosaicoViewModel(
            estadoSesion = sesion,
            cargarSeguidos = { EstadoSiguiendo.Listo(emptyList(), emptyList()) },
            buscar = { consulta ->
                if (consulta == "vieja") {
                    withContext(NonCancellable) { respuestaVieja.await() }
                } else {
                    respuestaNueva.await()
                }
            },
        )

        runCurrent()
        viewModel.actualizarConsulta("vieja")
        advanceTimeBy(400)
        runCurrent()
        assertEquals(EstadoAgregarMosaico.Cargando, viewModel.estado.value)

        viewModel.actualizarConsulta("nueva")
        advanceTimeBy(400)
        runCurrent()

        respuestaNueva.complete(
            ResultadoBusqueda.Ok(
                canales = listOf(canalBusqueda("2", "canal_nuevo", enVivo = true)),
                categorias = emptyList(),
            ),
        )
        runCurrent()
        val trasNueva = viewModel.estado.value as EstadoAgregarMosaico.Lista
        assertEquals(listOf("canal_nuevo"), trasNueva.canales.map { it.login })

        // La respuesta vieja llega tarde y no debe sobrescribir el resultado actual.
        respuestaVieja.complete(
            ResultadoBusqueda.Ok(
                canales = listOf(canalBusqueda("1", "canal_viejo", enVivo = true)),
                categorias = emptyList(),
            ),
        )
        runCurrent()
        val final = viewModel.estado.value as EstadoAgregarMosaico.Lista
        assertEquals(listOf("canal_nuevo"), final.canales.map { it.login })
    }

    @Test
    fun estadosDeErrorYVaciosSeReflejanCorrectamente() = runTest(testDispatcher) {
        // Sin sesión
        val sesionSin = MutableStateFlow<EstadoSesion>(EstadoSesion.SinSesion())
        val vmSinSesion = AgregarMosaicoViewModel(
            estadoSesion = sesionSin,
            cargarSeguidos = { EstadoSiguiendo.Listo(emptyList(), emptyList()) },
            buscar = { ResultadoBusqueda.Ok(emptyList(), emptyList()) },
        )
        runCurrent()
        assertEquals(EstadoAgregarMosaico.SinSesion, vmSinSesion.estado.value)

        // Sesión caducada en seguidos
        val sesionConectada = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val vmCaducada = AgregarMosaicoViewModel(
            estadoSesion = sesionConectada,
            cargarSeguidos = { EstadoSiguiendo.SesionCaducada },
            buscar = { ResultadoBusqueda.SesionCaducada },
        )
        runCurrent()
        assertEquals(EstadoAgregarMosaico.SesionCaducada, vmCaducada.estado.value)

        // Sesión caducada en búsqueda
        vmCaducada.actualizarConsulta("ibai")
        advanceTimeBy(400)
        runCurrent()
        assertEquals(EstadoAgregarMosaico.SesionCaducada, vmCaducada.estado.value)

        // Error genérico en seguidos y en búsqueda
        val vmError = AgregarMosaicoViewModel(
            estadoSesion = sesionConectada,
            cargarSeguidos = { EstadoSiguiendo.Error("Fallo al cargar seguidos") },
            buscar = { ResultadoBusqueda.Error("Fallo al buscar") },
        )
        runCurrent()
        assertEquals(EstadoAgregarMosaico.Error("Fallo al cargar seguidos"), vmError.estado.value)

        vmError.actualizarConsulta("ibai")
        advanceTimeBy(400)
        runCurrent()
        assertEquals(EstadoAgregarMosaico.Error("Fallo al buscar"), vmError.estado.value)

        // Nadie en vivo (incluye el caso en que todos los seguidos ya están en el mosaico)
        val vmNadie = AgregarMosaicoViewModel(
            estadoSesion = sesionConectada,
            cargarSeguidos = {
                EstadoSiguiendo.Listo(
                    enVivo = listOf(directo("unico", espectadores = 100)),
                    recomendados = emptyList(),
                )
            },
            buscar = {
                ResultadoBusqueda.Ok(
                    canales = listOf(canalBusqueda("1", "apagado", enVivo = false)),
                    categorias = emptyList(),
                )
            },
            loginsIniciales = setOf("UNICO"),
        )
        runCurrent()
        assertEquals(EstadoAgregarMosaico.NadieEnVivo, vmNadie.estado.value)

        // Sin resultados al buscar (solo había canales offline)
        vmNadie.actualizarConsulta("apagado")
        advanceTimeBy(400)
        runCurrent()
        assertEquals(EstadoAgregarMosaico.SinResultados, vmNadie.estado.value)
    }

    @Test
    fun busquedaConTodosLosCanalesEnVivoYaEnMosaicoMuestraYaEnMosaicoYSiNoHayNingunoSinResultados() =
        runTest(testDispatcher) {
            val sesion = MutableStateFlow<EstadoSesion>(
                EstadoSesion.Conectado(login = "usuario", userId = "100"),
            )
            val viewModel = AgregarMosaicoViewModel(
                estadoSesion = sesion,
                cargarSeguidos = { EstadoSiguiendo.Listo(emptyList(), emptyList()) },
                buscar = { consulta ->
                    when (consulta) {
                        "ibai" -> ResultadoBusqueda.Ok(
                            canales = listOf(
                                canalBusqueda("1", "Ibai", enVivo = true),
                                canalBusqueda("2", "ibai_clips", enVivo = false),
                            ),
                            categorias = emptyList(),
                        )
                        else -> ResultadoBusqueda.Ok(
                            canales = emptyList(),
                            categorias = emptyList(),
                        )
                    }
                },
                loginsIniciales = setOf("ibai"),
            )

            runCurrent()
            viewModel.actualizarConsulta("ibai")
            advanceTimeBy(400)
            runCurrent()
            assertEquals(EstadoAgregarMosaico.YaEnMosaico, viewModel.estado.value)

            viewModel.actualizarConsulta("nadie")
            advanceTimeBy(400)
            runCurrent()
            assertEquals(EstadoAgregarMosaico.SinResultados, viewModel.estado.value)
        }

    @Test
    fun reintentarVuelveACargarEnSeguidosEnBusquedaYSinConexion() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        var intentosSeguidos = 0
        var intentosBusqueda = 0
        var reintentosRed = 0
        val viewModel = AgregarMosaicoViewModel(
            estadoSesion = sesion,
            cargarSeguidos = {
                intentosSeguidos++
                if (intentosSeguidos == 1) {
                    EstadoSiguiendo.Error("Error temporal")
                } else {
                    EstadoSiguiendo.Listo(
                        enVivo = listOf(directo("ibai", espectadores = 1_000)),
                        recomendados = emptyList(),
                    )
                }
            },
            buscar = {
                intentosBusqueda++
                if (intentosBusqueda == 1) {
                    ResultadoBusqueda.Error("Error búsqueda")
                } else {
                    ResultadoBusqueda.Ok(
                        canales = listOf(canalBusqueda("1", "rubius", enVivo = true)),
                        categorias = emptyList(),
                    )
                }
            },
            reintentarConexion = { reintentosRed++ },
        )

        runCurrent()
        assertEquals(EstadoAgregarMosaico.Error("Error temporal"), viewModel.estado.value)

        viewModel.reintentar()
        runCurrent()
        assertEquals(2, intentosSeguidos)
        assertEquals(
            listOf("ibai"),
            (viewModel.estado.value as EstadoAgregarMosaico.Lista).canales.map { it.login },
        )

        viewModel.actualizarConsulta("rub")
        advanceTimeBy(400)
        runCurrent()
        assertEquals(EstadoAgregarMosaico.Error("Error búsqueda"), viewModel.estado.value)

        viewModel.reintentar()
        runCurrent()
        assertEquals(2, intentosBusqueda)
        assertEquals(
            listOf("rubius"),
            (viewModel.estado.value as EstadoAgregarMosaico.Lista).canales.map { it.login },
        )

        // Sin conexión dispara reintentarConexion
        val sesionSinRed = MutableStateFlow<EstadoSesion>(EstadoSesion.SinConexion)
        val vmSinRed = AgregarMosaicoViewModel(
            estadoSesion = sesionSinRed,
            cargarSeguidos = { EstadoSiguiendo.Listo(emptyList(), emptyList()) },
            buscar = { ResultadoBusqueda.Ok(emptyList(), emptyList()) },
            reintentarConexion = { reintentosRed++ },
        )
        runCurrent()
        assertEquals(EstadoAgregarMosaico.Error(GestorSesion.MENSAJE_SIN_CONEXION), vmSinRed.estado.value)
        vmSinRed.reintentar()
        assertEquals(1, reintentosRed)
    }

    @Test
    fun dobleOkAgregaUnaSolaVezYAlReabrirPermiteAgregarOtro() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val viewModel = AgregarMosaicoViewModel(
            estadoSesion = sesion,
            cargarSeguidos = {
                EstadoSiguiendo.Listo(
                    enVivo = listOf(
                        directo("ibai", nombreVisible = "Ibai", espectadores = 5_000),
                        directo("rubius", nombreVisible = "Rubius", espectadores = 3_000),
                    ),
                    recomendados = emptyList(),
                )
            },
            buscar = { ResultadoBusqueda.Ok(emptyList(), emptyList()) },
        )
        runCurrent()

        val lista = (viewModel.estado.value as EstadoAgregarMosaico.Lista).canales
        val agregados = mutableListOf<CanalMosaico>()

        assertTrue(viewModel.seleccionarCanal(lista[0]) { agregados.add(it) })
        assertFalse(viewModel.seleccionarCanal(lista[0]) { agregados.add(it) })
        assertFalse(viewModel.seleccionarCanal(lista[1]) { agregados.add(it) })
        assertEquals(listOf(CanalMosaico("ibai", "Ibai")), agregados)

        viewModel.alCerrar()
        viewModel.alAbrir(loginsEnMosaico = setOf("ibai"))
        runCurrent()

        val nuevaLista = (viewModel.estado.value as EstadoAgregarMosaico.Lista).canales
        assertEquals(listOf("rubius"), nuevaLista.map { it.login })
        assertTrue(viewModel.seleccionarCanal(nuevaLista[0]) { agregados.add(it) })
        assertEquals(
            listOf(CanalMosaico("ibai", "Ibai"), CanalMosaico("rubius", "Rubius")),
            agregados,
        )
    }

    @Test
    fun cicloAbrirCargarCerrarReabrirLimpiaListaViejaYDisparaCargaNueva() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        val respuestas = listOf(
            CompletableDeferred<EstadoSiguiendo>(),
            CompletableDeferred<EstadoSiguiendo>(),
            CompletableDeferred<EstadoSiguiendo>(),
        )
        var cargasIniciadas = 0
        val viewModel = AgregarMosaicoViewModel(
            estadoSesion = sesion,
            cargarSeguidos = {
                val indice = cargasIniciadas++
                respuestas[indice].await()
            },
            buscar = { ResultadoBusqueda.Ok(emptyList(), emptyList()) },
        )

        // Primera apertura: init + alAbrir no duplican carga y arrancan en Cargando.
        runCurrent()
        viewModel.alAbrir(loginsEnMosaico = emptySet())
        runCurrent()
        assertEquals(EstadoAgregarMosaico.Cargando, viewModel.estado.value)
        assertEquals(1, cargasIniciadas)

        respuestas[0].complete(
            EstadoSiguiendo.Listo(
                enVivo = listOf(directo("viejo", espectadores = 1_000)),
                recomendados = emptyList(),
            ),
        )
        runCurrent()
        assertEquals(
            listOf("viejo"),
            (viewModel.estado.value as EstadoAgregarMosaico.Lista).canales.map { it.login },
        )

        // El usuario escribe algo antes de cerrar.
        viewModel.actualizarConsulta("ru")
        assertEquals("ru", viewModel.consulta.value)

        // Al cerrar: limpia estado transitorio y deja Cargando inmediatamente (no la lista vieja).
        viewModel.alCerrar()
        assertEquals(EstadoAgregarMosaico.Cargando, viewModel.estado.value)
        assertEquals("", viewModel.consulta.value)

        // Segunda apertura: parte en Cargando, sí dispara la carga nueva y termina en la lista nueva.
        viewModel.alAbrir(loginsEnMosaico = setOf("viejo"))
        assertEquals(EstadoAgregarMosaico.Cargando, viewModel.estado.value)
        runCurrent()
        assertEquals(2, cargasIniciadas)

        respuestas[1].complete(
            EstadoSiguiendo.Listo(
                enVivo = listOf(
                    directo("viejo", espectadores = 1_000),
                    directo("nuevo", espectadores = 2_000),
                ),
                recomendados = emptyList(),
            ),
        )
        runCurrent()
        val segundaLista = viewModel.estado.value as EstadoAgregarMosaico.Lista
        assertFalse(segundaLista.esBusqueda)
        assertEquals(listOf("nuevo"), segundaLista.canales.map { it.login })

        // Tercera apertura tras cerrar: mismo comportamiento limpio.
        viewModel.alCerrar()
        assertEquals(EstadoAgregarMosaico.Cargando, viewModel.estado.value)
        viewModel.alAbrir(loginsEnMosaico = emptySet())
        assertEquals(EstadoAgregarMosaico.Cargando, viewModel.estado.value)
        runCurrent()
        assertEquals(3, cargasIniciadas)

        respuestas[2].complete(
            EstadoSiguiendo.Listo(
                enVivo = listOf(directo("tercero", espectadores = 3_000)),
                recomendados = emptyList(),
            ),
        )
        runCurrent()
        assertEquals(
            listOf("tercero"),
            (viewModel.estado.value as EstadoAgregarMosaico.Lista).canales.map { it.login },
        )
    }

    @Test
    fun cambioDeSesionMientrasEstaCerradoNoPisaCargandoYAlReabrirCarga() = runTest(testDispatcher) {
        val sesion = MutableStateFlow<EstadoSesion>(
            EstadoSesion.Conectado(login = "usuario", userId = "100"),
        )
        var cargas = 0
        val viewModel = AgregarMosaicoViewModel(
            estadoSesion = sesion,
            cargarSeguidos = {
                cargas++
                EstadoSiguiendo.Listo(
                    enVivo = listOf(directo("canal_$cargas", espectadores = 1_000)),
                    recomendados = emptyList(),
                )
            },
            buscar = { ResultadoBusqueda.Ok(emptyList(), emptyList()) },
        )

        runCurrent()
        assertEquals(1, cargas)
        assertEquals(
            listOf("canal_1"),
            (viewModel.estado.value as EstadoAgregarMosaico.Lista).canales.map { it.login },
        )

        viewModel.alCerrar()
        assertEquals(EstadoAgregarMosaico.Cargando, viewModel.estado.value)

        // Cambio de sesión mientras está cerrado no debe cargar ni sacar de Cargando.
        sesion.value = EstadoSesion.SinConexion
        runCurrent()
        sesion.value = EstadoSesion.Conectado(login = "otro", userId = "200")
        runCurrent()
        assertEquals(1, cargas)
        assertEquals(EstadoAgregarMosaico.Cargando, viewModel.estado.value)

        // Al reabrir vuelve a cargar normalmente con la sesión vigente.
        viewModel.alAbrir(loginsEnMosaico = emptySet())
        runCurrent()
        assertEquals(2, cargas)
        assertEquals(
            listOf("canal_2"),
            (viewModel.estado.value as EstadoAgregarMosaico.Lista).canales.map { it.login },
        )
    }

    private fun directo(
        login: String,
        espectadores: Int,
        nombreVisible: String = login,
        categoria: String = "Just Chatting",
    ) = Directo(
        login = login,
        nombreVisible = nombreVisible,
        titulo = "Directo de $nombreVisible",
        categoria = categoria,
        espectadores = espectadores,
        miniaturaUrl = null,
        idCanal = login,
    )

    private fun canalBusqueda(
        id: String,
        login: String,
        enVivo: Boolean,
        categoria: String = "",
    ) = CanalBusqueda(
        id = id,
        login = login,
        nombreVisible = login,
        avatarUrl = null,
        enVivo = enVivo,
        titulo = "",
        categoria = categoria,
    )
}
