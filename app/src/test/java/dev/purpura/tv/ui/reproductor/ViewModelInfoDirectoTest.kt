package dev.purpura.tv.ui.reproductor

import dev.purpura.tv.datos.directo.ResultadoInfoDirecto
import dev.purpura.tv.datos.helix.InfoDirectoHelix
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelInfoDirectoTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun preparar() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    @Test
    fun cargaInicialPublicaDatosDelDirectoYUsuario() = runTest(dispatcher) {
        val inicio = Instant.parse("2026-12-22T10:00:00Z")
        val peticiones = mutableListOf<Pair<String, Boolean>>()
        val vm = ViewModelInfoDirecto(
            obtenerInfo = { login, incluirUsuario ->
                peticiones.add(login to incluirUsuario)
                ResultadoInfoDirecto.Ok(
                    InfoDirectoHelix(
                        nombreVisible = "Ibai",
                        avatarUrl = "https://cdn.ejemplo.test/ibai.png",
                        titulo = "Especial de noche",
                        categoria = "Grand Theft Auto VI",
                        espectadores = 39904,
                        iniciadoEn = inicio,
                        enVivo = true,
                        usuarioCargado = true,
                        streamCargado = true,
                    ),
                )
            },
            ahoraMs = { testScheduler.currentTime },
        )

        vm.alCambiarCanal("Ibai", "ibai")
        // Antes de completar la red ya se muestra el nombre de respaldo sin datos ajenos.
        assertEquals("ibai", vm.estado.value.nombreVisible)
        assertNull(vm.estado.value.titulo)

        runCurrent()

        assertEquals(listOf("ibai" to true), peticiones)
        assertEquals(
            EstadoInfoDirecto(
                loginCanal = "ibai",
                nombreVisible = "Ibai",
                avatarUrl = "https://cdn.ejemplo.test/ibai.png",
                titulo = "Especial de noche",
                categoria = "Grand Theft Auto VI",
                espectadores = 39904,
                iniciadoEn = inicio,
            ),
            vm.estado.value,
        )
    }

    @Test
    fun cambioDeCanalLimpiaEnseguidaYDescartaRespuestaVieja() = runTest(dispatcher) {
        val respuestaCanalA = CompletableDeferred<ResultadoInfoDirecto>()
        val respuestaCanalB = CompletableDeferred<ResultadoInfoDirecto>()
        val vm = ViewModelInfoDirecto(
            obtenerInfo = { login, _ ->
                when (login) {
                    "canal_a" -> respuestaCanalA.await()
                    "canal_b" -> respuestaCanalB.await()
                    else -> ResultadoInfoDirecto.Error
                }
            },
            ahoraMs = { testScheduler.currentTime },
        )

        vm.alCambiarCanal("canal_a", "Canal A")
        runCurrent()

        // Cambia al canal B antes de que conteste el canal A.
        vm.alCambiarCanal("canal_b", "Canal B")
        assertEquals(
            EstadoInfoDirecto(
                loginCanal = "canal_b",
                nombreVisible = "Canal B",
            ),
            vm.estado.value,
        )
        runCurrent()

        // Llega tarde la respuesta del canal A: debe ignorarse por completo.
        respuestaCanalA.complete(
            ResultadoInfoDirecto.Ok(
                InfoDirectoHelix(
                    nombreVisible = "Canal A Real",
                    avatarUrl = "https://cdn.ejemplo.test/a.png",
                    titulo = "Titulo del canal A",
                    categoria = "Categoria A",
                    espectadores = 5000,
                    iniciadoEn = Instant.parse("2026-12-22T09:00:00Z"),
                    enVivo = true,
                    usuarioCargado = true,
                    streamCargado = true,
                ),
            ),
        )
        runCurrent()

        assertEquals("canal_b", vm.estado.value.loginCanal)
        assertEquals("Canal B", vm.estado.value.nombreVisible)
        assertNull(vm.estado.value.titulo)
        assertNull(vm.estado.value.avatarUrl)

        // Llega la respuesta del canal B.
        respuestaCanalB.complete(
            ResultadoInfoDirecto.Ok(
                InfoDirectoHelix(
                    nombreVisible = "Canal B Real",
                    avatarUrl = "https://cdn.ejemplo.test/b.png",
                    titulo = "Titulo del canal B",
                    categoria = "Just Chatting",
                    espectadores = 1234,
                    iniciadoEn = Instant.parse("2026-12-22T11:00:00Z"),
                    enVivo = true,
                    usuarioCargado = true,
                    streamCargado = true,
                ),
            ),
        )
        runCurrent()

        assertEquals("Canal B Real", vm.estado.value.nombreVisible)
        assertEquals("Titulo del canal B", vm.estado.value.titulo)
        assertEquals("https://cdn.ejemplo.test/b.png", vm.estado.value.avatarUrl)
        assertEquals(1234, vm.estado.value.espectadores)
    }

    @Test
    fun refrescoSoloCorreConControlesVisiblesYAlMostrarTras60sSinRepedirUsuario() = runTest(dispatcher) {
        val peticiones = mutableListOf<Pair<String, Boolean>>()
        var espectadoresActuales = 1000
        val inicio = Instant.parse("2026-12-22T10:00:00Z")
        val vm = ViewModelInfoDirecto(
            obtenerInfo = { login, incluirUsuario ->
                peticiones.add(login to incluirUsuario)
                ResultadoInfoDirecto.Ok(
                    InfoDirectoHelix(
                        nombreVisible = "IlloJuan",
                        avatarUrl = if (incluirUsuario) "https://cdn.ejemplo.test/illo.png" else null,
                        titulo = "Jugando",
                        categoria = "GTA VI",
                        espectadores = espectadoresActuales,
                        iniciadoEn = inicio,
                        enVivo = true,
                        usuarioCargado = incluirUsuario,
                        streamCargado = true,
                    ),
                )
            },
            ahoraMs = { testScheduler.currentTime },
        )

        vm.alCambiarCanal("illojuan", "IlloJuan")
        runCurrent()
        assertEquals(listOf("illojuan" to true), peticiones)
        assertEquals(1000, vm.estado.value.espectadores)

        // Con los controles ocultos pasan 3 minutos: cero refrescos.
        espectadoresActuales = 2500
        advanceTimeBy(180_000L)
        runCurrent()
        assertEquals(1, peticiones.size)

        // Al mostrar los controles tras más de 60 s, refresca de inmediato sin volver a pedir usuario.
        vm.alCambiarVisibilidadControles(true)
        runCurrent()
        assertEquals(listOf("illojuan" to true, "illojuan" to false), peticiones)
        assertEquals(2500, vm.estado.value.espectadores)
        assertEquals("https://cdn.ejemplo.test/illo.png", vm.estado.value.avatarUrl)

        // Tras 59 s todavía no toca otro refresco.
        espectadoresActuales = 3200
        advanceTimeBy(59_000L)
        runCurrent()
        assertEquals(2, peticiones.size)

        // Al llegar a los 60 s sí refresca (solo streams).
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(3, peticiones.size)
        assertEquals("illojuan" to false, peticiones.last())
        assertEquals(3200, vm.estado.value.espectadores)

        // Al ocultar controles se detiene el bucle.
        vm.alCambiarVisibilidadControles(false)
        espectadoresActuales = 9999
        advanceTimeBy(180_000L)
        runCurrent()
        assertEquals(3, peticiones.size)
        assertEquals(3200, vm.estado.value.espectadores)
    }

    @Test
    fun falloEnRefrescoConservaLoUltimoBueno() = runTest(dispatcher) {
        val inicio = Instant.parse("2026-12-22T10:00:00Z")
        var fallar = false
        val vm = ViewModelInfoDirecto(
            obtenerInfo = { _, incluirUsuario ->
                if (fallar) {
                    ResultadoInfoDirecto.Error
                } else {
                    ResultadoInfoDirecto.Ok(
                        InfoDirectoHelix(
                            nombreVisible = "Midudev",
                            avatarUrl = if (incluirUsuario) "https://cdn.ejemplo.test/midu.png" else null,
                            titulo = "Programando en directo",
                            categoria = "Software and Game Development",
                            espectadores = 4200,
                            iniciadoEn = inicio,
                            enVivo = true,
                            usuarioCargado = incluirUsuario,
                            streamCargado = true,
                        ),
                    )
                }
            },
            ahoraMs = { testScheduler.currentTime },
        )

        vm.alCambiarCanal("midudev", "midudev")
        runCurrent()

        val estadoBueno = vm.estado.value
        assertEquals("Programando en directo", estadoBueno.titulo)
        assertEquals(4200, estadoBueno.espectadores)

        fallar = true
        vm.alCambiarVisibilidadControles(true)
        advanceTimeBy(60_000L)
        runCurrent()

        // El fallo no borra ni altera los datos válidos anteriores.
        assertEquals(estadoBueno, vm.estado.value)
        vm.alCambiarVisibilidadControles(false)
    }

    @Test
    fun sinSesionDejaSoloNombreYRespaldo() = runTest(dispatcher) {
        val vm = ViewModelInfoDirecto(
            obtenerInfo = { _, _ -> ResultadoInfoDirecto.SinSesion },
            ahoraMs = { testScheduler.currentTime },
        )

        vm.alCambiarCanal("ibai", "Ibai")
        runCurrent()

        assertEquals(
            EstadoInfoDirecto(
                loginCanal = "ibai",
                nombreVisible = "Ibai",
            ),
            vm.estado.value,
        )
    }
}
