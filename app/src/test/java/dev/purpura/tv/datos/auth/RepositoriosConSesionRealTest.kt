package dev.purpura.tv.datos.auth

import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.ACCESO_VIEJO
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.RECHAZADO
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.TOKEN
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.TOKENS_NUEVOS
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.TOKENS_OK
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.TOKENS_VIEJOS
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.VALIDAR
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.VALIDO
import dev.purpura.tv.datos.auth.TwitchDePrueba.Respuesta
import dev.purpura.tv.datos.busqueda.RepositorioBusqueda
import dev.purpura.tv.datos.busqueda.ResultadoBusqueda
import dev.purpura.tv.datos.canal.RepositorioCanal
import dev.purpura.tv.datos.canal.ResultadoCanal
import dev.purpura.tv.datos.canal.ResultadoListaCanal
import dev.purpura.tv.datos.explorar.RepositorioExplorar
import dev.purpura.tv.datos.explorar.ResultadoExplorar
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.siguiendo.RepositorioDirectos
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import dev.purpura.tv.ui.siguiendo.SiguiendoViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los repositorios con un [GestorSesion] de verdad: qué pasa tras un 401 y qué pasa sin red. */
@OptIn(ExperimentalCoroutinesApi::class)
class RepositoriosConSesionRealTest {

    private val twitch = TwitchDePrueba()
    private val helix = ClienteHelix(twitch.http, TwitchDePrueba.CLIENTE, "http://twitch.prueba/helix/".toHttpUrl())
    private val almacen = AlmacenTokensMemoria(TOKENS_VIEJOS)
    private var ahora = 1L

    /** Sesión validada con 4 h por delante. */
    private suspend fun TestScope.gestorConectado(): GestorSesion {
        twitch.responder(VALIDAR, VALIDO)
        for ((ruta, recurso) in RECURSOS) {
            twitch.responder("/helix/$ruta", Respuesta.Http(200, leerRecurso("helix/$recurso.json")))
        }
        return GestorSesion(
            cliente = twitch.cliente { delay(it) },
            almacen = almacen,
            clientId = TwitchDePrueba.CLIENTE,
            scope = backgroundScope,
            dispatcherIo = UnconfinedTestDispatcher(testScheduler),
            ahoraMs = { ahora },
        ).also {
            it.restaurar()
            assertTrue(it.estado.value is EstadoSesion.Conectado)
        }
    }

    private fun helixRechazaElTokenViejo() {
        twitch.rechazadoEnHelix = ACCESO_VIEJO
        twitch.responder(TOKEN, TOKENS_OK)
    }

    private fun caducarSinRed() {
        ahora += CINCO_HORAS_MS
        twitch.responder(VALIDAR, Respuesta.SinRed)
        twitch.responder(TOKEN, Respuesta.SinRed)
    }

    private fun assertRenovadoUnaVez() {
        assertEquals(1, twitch.veces(TOKEN))
        assertEquals(TOKENS_NUEVOS, almacen.leer())
    }

    @Test
    fun directosTrasUn401RenuevaAunqueElTokenPareciaVigente() = runTest {
        val gestor = gestorConectado()
        helixRechazaElTokenViejo()

        assertTrue(RepositorioDirectos(gestor, helix).cargar() is EstadoSiguiendo.Listo)
        assertRenovadoUnaVez()
    }

    @Test
    fun explorarTrasUn401Renueva() = runTest {
        val gestor = gestorConectado()
        helixRechazaElTokenViejo()

        assertTrue(RepositorioExplorar(gestor, helix).categoriasTop() is ResultadoExplorar.Ok)
        assertRenovadoUnaVez()
    }

    @Test
    fun busquedaTrasUn401Renueva() = runTest {
        val gestor = gestorConectado()
        helixRechazaElTokenViejo()

        assertTrue(RepositorioBusqueda(gestor, helix).buscar("ibai") is ResultadoBusqueda.Ok)
        assertRenovadoUnaVez()
    }

    @Test
    fun busquedaEnVivoTrasUn401Renueva() = runTest {
        val gestor = gestorConectado()
        helixRechazaElTokenViejo()

        assertTrue(RepositorioBusqueda(gestor, helix).buscarCanalesEnVivo("ibai") is ResultadoBusqueda.Ok)
        assertRenovadoUnaVez()
    }

    @Test
    fun canalTrasUn401Renueva() = runTest {
        val gestor = gestorConectado()
        helixRechazaElTokenViejo()

        assertTrue(RepositorioCanal(gestor, helix).cargarCanal(ID_CANAL) is ResultadoCanal.Ok)
        assertRenovadoUnaVez()
    }

    @Test
    fun listaDelCanalTrasUn401Renueva() = runTest {
        val gestor = gestorConectado()
        helixRechazaElTokenViejo()

        assertTrue(RepositorioCanal(gestor, helix).listarVods(ID_CANAL) is ResultadoListaCanal.Ok)
        assertRenovadoUnaVez()
    }

    @Test
    fun tokenCaducadoSinRedEsUnErrorYNoSesionCaducada() = runTest {
        val gestor = gestorConectado()
        caducarSinRed()

        assertTrue(RepositorioDirectos(gestor, helix).cargar() is EstadoSiguiendo.Error)
        assertTrue(RepositorioExplorar(gestor, helix).categoriasTop() is ResultadoExplorar.Error)
        assertTrue(RepositorioBusqueda(gestor, helix).buscar("ibai") is ResultadoBusqueda.Error)
        assertTrue(RepositorioBusqueda(gestor, helix).buscarCanalesEnVivo("ibai") is ResultadoBusqueda.Error)
        assertTrue(RepositorioCanal(gestor, helix).cargarCanal(ID_CANAL) is ResultadoCanal.Error)
        assertTrue(RepositorioCanal(gestor, helix).listarVods(ID_CANAL) is ResultadoListaCanal.Error)
        assertTrue(gestor.estado.value is EstadoSesion.Conectado)
        assertEquals(TOKENS_VIEJOS, almacen.leer())
    }

    @Test
    fun rechazadoYSinRedAlRenovarEsUnErrorYNoSesionCaducada() = runTest {
        val gestor = gestorConectado()
        twitch.rechazadoEnHelix = ACCESO_VIEJO
        twitch.responder(TOKEN, Respuesta.SinRed)

        assertTrue(RepositorioDirectos(gestor, helix).cargar() is EstadoSiguiendo.Error)
        assertTrue(RepositorioExplorar(gestor, helix).categoriasTop() is ResultadoExplorar.Error)
        assertEquals(TOKENS_VIEJOS, almacen.leer())
    }

    @Test
    fun siTwitchRechazaLaRenovacionSiEsSesionCaducada() = runTest {
        val gestor = gestorConectado()
        twitch.rechazadoEnHelix = ACCESO_VIEJO
        twitch.responder(TOKEN, RECHAZADO)

        assertEquals(EstadoSiguiendo.SesionCaducada, RepositorioDirectos(gestor, helix).cargar())
        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)
        assertNull(almacen.leer())
    }

    @Test
    fun conectadoSinTokensGuardadosPideEntrarDeNuevo() = runTest {
        val gestor = gestorConectado()
        almacen.borrar()

        assertEquals(EstadoSiguiendo.SesionCaducada, RepositorioDirectos(gestor, helix).cargar())
        assertEquals(EstadoSesion.SinSesion(), gestor.estado.value)
    }

    @Test
    fun siguiendoConservaLaListaSiAlVolverNoHayRed() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val gestor = gestorConectado()
            val repositorio = RepositorioDirectos(gestor, helix)
            var recarga: CompletableDeferred<EstadoSiguiendo>? = null
            val viewModel = SiguiendoViewModel(
                estadoSesion = gestor.estado,
                cargarDirectos = { repositorio.cargar().also { recarga?.complete(it) } },
            )
            val lista = viewModel.estado.first { it is EstadoSiguiendo.Listo }
            val vistos = mutableListOf<EstadoSiguiendo>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.estado.collect { vistos += it }
            }
            caducarSinRed()

            recarga = CompletableDeferred()
            viewModel.alAbrirPantalla()
            assertTrue(recarga!!.await() is EstadoSiguiendo.Error)
            runCurrent()

            assertEquals(listOf(lista), vistos)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun leerRecurso(ruta: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(ruta)) { "Falta el recurso $ruta" }
            .bufferedReader().use { it.readText() }

    private companion object {
        const val ID_CANAL = "459331509"
        const val CINCO_HORAS_MS = 5 * 3_600_000L
        val RECURSOS = mapOf(
            "streams/followed" to "lista_vacia",
            "streams" to "populares",
            "games/top" to "categorias-top",
            "search/channels" to "busqueda-canales",
            "search/categories" to "busqueda-categorias",
            "users" to "canal-users",
            "channels" to "canal-info",
            "channels/followers" to "canal-seguidores",
            "videos" to "videos",
            "clips" to "clips",
        )
    }
}
