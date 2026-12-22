package dev.purpura.tv.datos.avisos

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class VigilanteDirectosTest {

    @Test
    fun noPideEnSegundoPlanoYDetienePeticionesAlSalirDePrimerPlano() = runTest {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Conectado("usuario", "u1"))
        val ultimos = MutableStateFlow<InstantaneaSeguidos?>(null)
        var peticiones = 0
        val vigilante = VigilanteDirectos(
            estadoSesion = sesion,
            ultimosSeguidos = ultimos,
            refrescarSeguidos = {
                peticiones++
                ultimos.value = InstantaneaSeguidos("u1", listOf(directo("a", 100)), testScheduler.currentTime)
            },
            activado = { true },
            ahoraMs = { testScheduler.currentTime },
            alcance = backgroundScope,
        )

        advanceTimeBy(10 * MINUTO_MS)
        runCurrent()
        assertEquals(0, peticiones)

        vigilante.alPasarAPrimerPlano()
        runCurrent()
        assertEquals(1, peticiones)

        vigilante.alPasarASegundoPlano()
        advanceTimeBy(10 * MINUTO_MS)
        runCurrent()
        assertEquals(1, peticiones)
    }

    @Test
    fun noPideSinSesionConectadoYArrancaAlConectarse() = runTest {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.SinSesion())
        val ultimos = MutableStateFlow<InstantaneaSeguidos?>(null)
        var peticiones = 0
        val vigilante = VigilanteDirectos(
            estadoSesion = sesion,
            ultimosSeguidos = ultimos,
            refrescarSeguidos = {
                peticiones++
                ultimos.value = InstantaneaSeguidos("u1", emptyList(), testScheduler.currentTime)
            },
            activado = { true },
            ahoraMs = { testScheduler.currentTime },
            alcance = backgroundScope,
        )

        vigilante.alPasarAPrimerPlano()
        advanceTimeBy(6 * MINUTO_MS)
        runCurrent()
        assertEquals(0, peticiones)

        sesion.value = EstadoSesion.Restaurando
        advanceTimeBy(4 * MINUTO_MS)
        runCurrent()
        assertEquals(0, peticiones)

        sesion.value = EstadoSesion.Conectado("usuario", "u1")
        runCurrent()
        assertEquals(1, peticiones)

        sesion.value = EstadoSesion.SinSesion()
        advanceTimeBy(6 * MINUTO_MS)
        runCurrent()
        assertEquals(1, peticiones)
    }

    @Test
    fun noPideCuandoAvisosEstanDesactivados() = runTest {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Conectado("usuario", "u1"))
        val ultimos = MutableStateFlow<InstantaneaSeguidos?>(null)
        var peticiones = 0
        val vigilante = VigilanteDirectos(
            estadoSesion = sesion,
            ultimosSeguidos = ultimos,
            refrescarSeguidos = { peticiones++ },
            activado = { false },
            ahoraMs = { testScheduler.currentTime },
            alcance = backgroundScope,
        )

        vigilante.alPasarAPrimerPlano()
        advanceTimeBy(10 * MINUTO_MS)
        runCurrent()

        assertEquals(0, peticiones)
    }

    @Test
    fun alReactivarLaSiguienteInstantaneaEsPuntoDePartida() = runTest {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Conectado("usuario", "u1"))
        val ultimos = MutableStateFlow<InstantaneaSeguidos?>(null)
        var activado = true
        val respuestas = ArrayDeque(
            listOf(
                listOf(directo("canal_a", 1_000)),
                listOf(directo("canal_a", 1_000), directo("canal_b", 2_000)),
                listOf(directo("canal_a", 1_000), directo("canal_b", 2_000), directo("canal_c", 3_000)),
            ),
        )
        var peticiones = 0
        val vigilante = VigilanteDirectos(
            estadoSesion = sesion,
            ultimosSeguidos = ultimos,
            refrescarSeguidos = {
                peticiones++
                val lista = respuestas.removeFirst()
                ultimos.value = InstantaneaSeguidos("u1", lista, testScheduler.currentTime)
            },
            activado = { activado },
            ahoraMs = { testScheduler.currentTime },
            alcance = backgroundScope,
        )
        val recibidos = mutableListOf<AvisoDirecto>()
        backgroundScope.launch { vigilante.avisos.collect { recibidos += it } }

        // t = 0: primera instantánea (punto de partida con canal_a)
        vigilante.alPasarAPrimerPlano()
        runCurrent()
        assertEquals(1, peticiones)
        assertTrue(recibidos.isEmpty())

        // Desactivamos antes del siguiente turno -> no pide y reinicia el detector
        activado = false
        advanceTimeBy(2 * MINUTO_MS)
        runCurrent()
        assertEquals(1, peticiones)
        assertTrue(recibidos.isEmpty())

        // Reactivamos -> la siguiente instantánea (con canal_b nuevo) sirve solo de punto de partida
        activado = true
        advanceTimeBy(2 * MINUTO_MS)
        runCurrent()
        assertEquals(2, peticiones)
        assertTrue(recibidos.isEmpty())

        // Siguiente turno -> canal_c sí avisa
        advanceTimeBy(2 * MINUTO_MS)
        runCurrent()
        assertEquals(3, peticiones)
        assertEquals(1, recibidos.size)
        assertEquals("canal_c", recibidos[0].directo.login)
        assertEquals(0, recibidos[0].otros)
    }

    @Test
    fun aprovechaInstantaneaRecienteSinVolverAPedirHastaQueCaduque() = runTest {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Conectado("usuario", "u1"))
        val ultimos = MutableStateFlow<InstantaneaSeguidos?>(
            InstantaneaSeguidos("u1", listOf(directo("canal_a", 1_000)), tomadaEnMs = 0L),
        )
        var peticiones = 0
        val vigilante = VigilanteDirectos(
            estadoSesion = sesion,
            ultimosSeguidos = ultimos,
            refrescarSeguidos = {
                peticiones++
                ultimos.value = InstantaneaSeguidos(
                    userId = "u1",
                    enVivo = listOf(directo("canal_a", 1_000), directo("canal_b", 2_500)),
                    tomadaEnMs = testScheduler.currentTime,
                )
            },
            activado = { true },
            ahoraMs = { testScheduler.currentTime },
            alcance = backgroundScope,
        )
        val recibidos = mutableListOf<AvisoDirecto>()
        backgroundScope.launch { vigilante.avisos.collect { recibidos += it } }

        // Entramos a los 30s con una instantánea tomada en t=0 (aún válida 90s más)
        advanceTimeBy(30_000L)
        vigilante.alPasarAPrimerPlano()
        runCurrent()
        assertEquals(0, peticiones)

        // A 1 ms de caducar sigue sin pedir
        advanceTimeBy(89_999L)
        runCurrent()
        assertEquals(0, peticiones)

        // Al cumplirse los 2 minutos exactos pide por primera vez
        advanceTimeBy(1L)
        runCurrent()
        assertEquals(1, peticiones)
        assertEquals(1, recibidos.size)
        assertEquals("canal_b", recibidos[0].directo.login)

        // A mitad del siguiente intervalo (t = 180s), otra pantalla publica una instantánea fresca
        advanceTimeBy(60_000L)
        ultimos.value = InstantaneaSeguidos(
            userId = "u1",
            enVivo = listOf(directo("canal_a", 1_000), directo("canal_b", 2_500)),
            tomadaEnMs = testScheduler.currentTime,
        )
        runCurrent()

        // En t = 240s (2 min desde la petición anterior, pero solo 60s desde la instantánea de otra pantalla) NO pide
        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(1, peticiones)

        // En t = 300s (2 min desde la instantánea fresca de t = 180s) vuelve a pedir
        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(2, peticiones)
    }

    @Test
    fun sigueTrasErrorDeRedYReintentaEnElSiguienteTurno() = runTest {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Conectado("usuario", "u1"))
        val ultimos = MutableStateFlow<InstantaneaSeguidos?>(null)
        var intentos = 0
        val vigilante = VigilanteDirectos(
            estadoSesion = sesion,
            ultimosSeguidos = ultimos,
            refrescarSeguidos = {
                intentos++
                when (intentos) {
                    1 -> throw IOException("Sin conexión")
                    2 -> {
                        // Fallo silencioso (como RepositorioDirectos cuando Helix devuelve Error)
                    }
                    3 -> ultimos.value = InstantaneaSeguidos(
                        userId = "u1",
                        enVivo = listOf(directo("canal_a", 1_000)),
                        tomadaEnMs = testScheduler.currentTime,
                    )
                    else -> ultimos.value = InstantaneaSeguidos(
                        userId = "u1",
                        enVivo = listOf(directo("canal_a", 1_000), directo("canal_nuevo", 4_000)),
                        tomadaEnMs = testScheduler.currentTime,
                    )
                }
            },
            activado = { true },
            ahoraMs = { testScheduler.currentTime },
            alcance = backgroundScope,
        )
        val recibidos = mutableListOf<AvisoDirecto>()
        backgroundScope.launch { vigilante.avisos.collect { recibidos += it } }

        vigilante.alPasarAPrimerPlano()
        runCurrent()
        assertEquals(1, intentos)

        advanceTimeBy(2 * MINUTO_MS)
        runCurrent()
        assertEquals(2, intentos)

        advanceTimeBy(2 * MINUTO_MS)
        runCurrent()
        assertEquals(3, intentos)
        assertTrue(recibidos.isEmpty())

        advanceTimeBy(2 * MINUTO_MS)
        runCurrent()
        assertEquals(4, intentos)
        assertEquals(1, recibidos.size)
        assertEquals("canal_nuevo", recibidos[0].directo.login)
    }

    @Test
    fun avisoSinSuscriptorSePierdePorqueNoHayReplay() = runTest {
        val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Conectado("usuario", "u1"))
        val ultimos = MutableStateFlow<InstantaneaSeguidos?>(
            InstantaneaSeguidos("u1", listOf(directo("canal_a", 1_000)), tomadaEnMs = 0L),
        )
        val vigilante = VigilanteDirectos(
            estadoSesion = sesion,
            ultimosSeguidos = ultimos,
            refrescarSeguidos = {},
            activado = { true },
            ahoraMs = { testScheduler.currentTime },
            alcance = backgroundScope,
        )

        vigilante.alPasarAPrimerPlano()
        runCurrent()

        // Emitimos un directo nuevo sin nadie recogiendo avisos
        advanceTimeBy(MINUTO_MS)
        ultimos.value = InstantaneaSeguidos(
            userId = "u1",
            enVivo = listOf(directo("canal_a", 1_000), directo("canal_perdido", 5_000)),
            tomadaEnMs = testScheduler.currentTime,
        )
        runCurrent()

        val recibidos = mutableListOf<AvisoDirecto>()
        backgroundScope.launch { vigilante.avisos.collect { recibidos += it } }
        runCurrent()

        assertTrue(recibidos.isEmpty())
    }

    private fun directo(login: String, espectadores: Int) = Directo(
        login = login,
        nombreVisible = login,
        titulo = "Directo de $login",
        categoria = "Charlando",
        espectadores = espectadores,
        miniaturaUrl = null,
    )

    companion object {
        private const val MINUTO_MS = 60_000L
    }
}
