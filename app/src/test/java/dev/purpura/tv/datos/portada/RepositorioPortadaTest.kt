package dev.purpura.tv.datos.portada

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.ClipConIdioma
import dev.purpura.tv.datos.helix.FiltrosDirectos
import dev.purpura.tv.datos.helix.PaginaCategorias
import dev.purpura.tv.datos.helix.PaginaDirectos
import dev.purpura.tv.datos.helix.PerfilBreve
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.perfiles.PerfilesCanales
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Locale
import kotlin.coroutines.EmptyCoroutineContext

@OptIn(ExperimentalCoroutinesApi::class)
class RepositorioPortadaTest {

    private val sesion = SesionFalsa()
    private val twitch = TwitchFalso()
    private var ahora = 1_800_000_000_000L
    private var zona: String? = "MX"
    private var etiquetaIdioma = "es-MX"

    private fun TestScope.repositorio() = RepositorioPortada(
        sesion = sesion,
        fuente = twitch,
        perfiles = PerfilesCanales(
            fuente = { _, ids ->
                twitch.peticiones += "perfiles"
                ResultadoHelix.Ok(ids.associateWith { PerfilBreve(twitch.loginDe(it), "foto-$it", true) })
            },
            alcance = backgroundScope,
            ahoraMs = { ahora },
        ),
        contexto = EmptyCoroutineContext,
        regionDeZona = { zona },
        locale = { Locale.forLanguageTag(etiquetaIdioma) },
        ahoraMs = { ahora },
    )

    private val RepositorioPortada.portada: Portada get() = (estado.value as EstadoPortada.Lista).portada
    private val Portada.ids: List<String> get() = filas.map { it.id }

    @Test
    fun laPortadaCompletaSaleEnOrdenYSinRepetirCanales() = runTest {
        val repo = repositorio()

        repo.cargar(SEGUIDOS)

        val portada = repo.portada
        assertEquals(
            listOf(
                "podrian-gustarte",
                "cercanos",
                "categorias",
                "drops",
                "categoria-1",
                "tema-CHARLA_E_IRL",
                "categoria-2",
                "tema-SHOOTERS_EN_EQUIPO",
                "categoria-3",
                "tema-INDIE",
                "tema-MOVIL",
                "tema-MESA_Y_CARTAS",
                "tendencia",
                "clips",
            ),
            portada.ids,
        )
        assertEquals(MotivoFila.DeTuPais("MX"), portada.filas[1].motivo)
        val logins = portada.filas.flatMap { it.logins }
        assertEquals(logins.size, logins.toSet().size)
        assertTrue(logins.none { it.startsWith("seguido") })
        assertTrue(portada.destacados.none { it.login.startsWith("seguido") })
        assertEquals(6, portada.destacados.size)
        val enFilasDeDirectos = portada.filas.filterIsInstance<FilaPortada.DeDirectos>().flatMap { it.logins }
        assertTrue(portada.destacados.none { it.login in enFilasDeDirectos })
        assertTrue(portada.filas.none { it.logins.size > 20 })
    }

    @Test
    fun todosLlevanFotoYSocioYMiniaturaFresca() = runTest {
        val repo = repositorio()

        repo.cargar(SEGUIDOS)

        val directos = repo.portada.destacados +
            repo.portada.filas.filterIsInstance<FilaPortada.DeDirectos>().flatMap { it.directos }
        assertTrue(directos.all { it.esPartner && it.avatarUrl == "foto-${it.idCanal}" })
        assertTrue(directos.all { it.miniaturaUrl.orEmpty().endsWith("?t=${ahora / 300_000}") })
    }

    @Test
    fun haceComoMuchoDiecisietePeticionesYCuatroParaLaPrimeraPantalla() = runTest {
        val repo = repositorio()
        var alPublicar = 0
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repo.estado.collect { if (it is EstadoPortada.Lista && alPublicar == 0) alPublicar = twitch.peticiones.size }
        }

        repo.cargar(SEGUIDOS)

        assertEquals(twitch.peticiones.toString(), 4, alPublicar)
        assertTrue(twitch.peticiones.toString(), twitch.peticiones.size <= 17)
    }

    @Test
    fun publicaPorPartesSinMoverLoPublicado() = runTest {
        val repo = repositorio()
        val estados = mutableListOf<EstadoPortada>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.estado.toList(estados) }

        repo.cargar(SEGUIDOS)

        val listas = estados.filterIsInstance<EstadoPortada.Lista>()
        assertEquals(listOf(true, true, false), listas.map { it.faltanFilas })
        assertEquals(listOf("podrian-gustarte", "cercanos"), listas.first().portada.ids)
        listas.zipWithNext { antes, despues ->
            assertEquals(antes.portada.filas, despues.portada.filas.take(antes.portada.filas.size))
        }
    }

    @Test
    fun sinPaisOConPocosSaleEnTuIdioma() = runTest {
        for (region in listOf("001", "JP", "PE")) {
            zona = region
            etiquetaIdioma = "es"
            val repo = repositorio()

            repo.cargar(SEGUIDOS)

            assertEquals(region, MotivoFila.EnTuIdioma("es"), repo.portada.filas[1].motivo)
        }
    }

    @Test
    fun cuentaNuevaQueNoSigueANadie() = runTest {
        val repo = repositorio()

        repo.cargar(emptyList())

        assertFalse("podrian-gustarte" in repo.portada.ids)
        assertEquals("cercanos", repo.portada.ids.first())
        assertTrue(repo.portada.ids.containsAll(listOf("categorias", "categoria-1", "tendencia", "clips")))
        assertEquals(6, repo.portada.destacados.size)
    }

    @Test
    fun siFallaUnaPeticionSoloFaltanSusFilas() = runTest {
        twitch.fallo = { peticion, _ -> if (peticion.startsWith("clips")) ResultadoHelix.Error("fallo") else null }
        val repo = repositorio()

        repo.cargar(SEGUIDOS)
        assertFalse("clips" in repo.portada.ids)
        assertTrue("tendencia" in repo.portada.ids)

        ahora += MINUTO
        twitch.fallo = { peticion, _ -> if (peticion == "categorias") ResultadoHelix.Error("fallo") else null }
        val otro = repositorio()
        otro.cargar(SEGUIDOS)
        assertTrue(otro.portada.ids.none { it.startsWith("tema-") })
        assertTrue("clips" in otro.portada.ids)
    }

    @Test
    fun sinRedEsErrorYDejaDePedirPronto() = runTest {
        twitch.fallo = { _, _ -> ResultadoHelix.Error("sin red") }
        val repo = repositorio()

        repo.cargar(SEGUIDOS)

        assertEquals(EstadoPortada.Error(FalloPortada.SIN_RESPUESTA), repo.estado.value)
        assertEquals(3, twitch.peticiones.size)
    }

    @Test
    fun el401RenuevaElTokenUnaSolaVez() = runTest {
        twitch.fallo = { _, token -> if (token == "viejo") ResultadoHelix.NoAutorizado else null }
        val repo = repositorio()

        repo.cargar(SEGUIDOS)

        assertEquals(listOf("viejo"), sesion.renovados)
        assertEquals("clips", repo.portada.ids.last())
    }

    @Test
    fun siElTokenNuevoTampocoValeLaSesionCaduco() = runTest {
        twitch.fallo = { _, _ -> ResultadoHelix.NoAutorizado }
        val repo = repositorio()

        repo.cargar(SEGUIDOS)

        assertEquals(EstadoPortada.SesionCaducada, repo.estado.value)
        assertEquals(1, sesion.renovados.size)
    }

    @Test
    fun siNoSePudoRenovarPorLaRedNoEsSesionCaducada() = runTest {
        twitch.fallo = { _, _ -> ResultadoHelix.NoAutorizado }
        sesion.tokenNuevo = null
        val repo = repositorio()

        repo.cargar(SEGUIDOS)

        assertEquals(EstadoPortada.Error(FalloPortada.SIN_RESPUESTA), repo.estado.value)
    }

    @Test
    fun el429DetieneLoQueFalteYLaProximaVezLoIntenta() = runTest {
        twitch.fallo = { peticion, _ -> if (peticion == "top") ResultadoHelix.LimiteExcedido(30) else null }
        val repo = repositorio()

        repo.cargar(SEGUIDOS)

        assertEquals("top", twitch.peticiones.last())
        assertEquals(listOf("podrian-gustarte", "cercanos"), repo.portada.ids.take(2))
        assertFalse((repo.estado.value as EstadoPortada.Lista).faltanFilas)

        twitch.fallo = { _, _ -> null }
        repo.cargar(SEGUIDOS)
        assertEquals("clips", repo.portada.ids.last())
    }

    @Test
    fun el429DesdeElPrincipioEsUnErrorDeLimite() = runTest {
        twitch.fallo = { _, _ -> ResultadoHelix.LimiteExcedido(null) }
        val repo = repositorio()

        repo.cargar(emptyList())

        assertEquals(EstadoPortada.Error(FalloPortada.LIMITE_EXCEDIDO), repo.estado.value)
        assertEquals(1, twitch.peticiones.size)
    }

    @Test
    fun conMenosDeCincoMinutosDevuelveLoQueHay() = runTest {
        val repo = repositorio()
        repo.cargar(SEGUIDOS)
        val antes = repo.estado.value
        twitch.peticiones.clear()

        ahora += 5 * MINUTO - 1
        repo.cargar(SEGUIDOS)

        assertEquals(antes, repo.estado.value)
        assertTrue(twitch.peticiones.isEmpty())
    }

    @Test
    fun alRefrescarCambianLosDirectosPeroNoElOrdenDeLasFilas() = runTest {
        val repo = repositorio()
        repo.cargar(SEGUIDOS)
        val antes = repo.portada
        val estados = mutableListOf<EstadoPortada>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.estado.toList(estados) }

        ahora += 5 * MINUTO
        // Otros canales, y la categoría 3 pasa a ser la más frecuente de los seguidos.
        twitch.mundo = twitch.mundo.map { it.copy(login = "nuevo-${it.login}") }
        repo.cargar(SEGUIDOS + directos("seguido-otro", 9, "3"))

        assertEquals(antes.ids, repo.portada.ids)
        assertTrue(repo.portada.filas.filterIsInstance<FilaPortada.DeDirectos>().all { fila ->
            fila.logins.all { it.startsWith("nuevo-") }
        })
        // De golpe, sin pasar por «cargando» ni por una portada a medias.
        assertEquals(2, estados.size)
    }

    @Test
    fun siElRefrescoFallaQuedaLoAnterior() = runTest {
        val repo = repositorio()
        repo.cargar(SEGUIDOS)
        val antes = repo.portada

        ahora += 6 * MINUTO
        twitch.fallo = { _, _ -> ResultadoHelix.LimiteExcedido(30) }
        repo.cargar(SEGUIDOS)

        assertEquals(antes, repo.portada)
    }

    @Test
    fun alCancelarQuedaLoPublicado() = runTest {
        val repo = repositorio()
        twitch.esperarTop = CompletableDeferred()
        val carga = launch { repo.cargar(SEGUIDOS) }
        runCurrent()
        assertTrue((repo.estado.value as EstadoPortada.Lista).faltanFilas)

        carga.cancel()
        runCurrent()

        val lista = repo.estado.value as EstadoPortada.Lista
        assertFalse(lista.faltanFilas)
        assertEquals(listOf("podrian-gustarte", "cercanos"), lista.portada.ids)
    }

    @Test
    fun alCambiarDeCuentaSeEmpiezaDeCero() = runTest {
        val repo = repositorio()
        repo.cargar(SEGUIDOS)
        twitch.peticiones.clear()

        sesion.estadoActual = EstadoSesion.Conectado(login = "otro", userId = "2")
        repo.cargar(emptyList())
        assertTrue(twitch.peticiones.isNotEmpty())
        assertFalse("podrian-gustarte" in repo.portada.ids)

        sesion.estadoActual = EstadoSesion.SinSesion()
        repo.cargar(emptyList())
        assertEquals(EstadoPortada.SinSesion, repo.estado.value)
    }

    private class SesionFalsa : ProveedorSesionPortada {
        override var estadoActual: EstadoSesion = EstadoSesion.Conectado(login = "yo", userId = "1")
        var tokenNuevo: String? = "nuevo"
        val renovados = mutableListOf<String>()

        override suspend fun tokenVigente(): String = "viejo"
        override suspend fun renovarToken(tokenRechazado: String): String? {
            renovados += tokenRechazado
            return tokenNuevo
        }
    }

    /** Contesta como Helix a partir de los directos de [mundo]. */
    private class TwitchFalso : FuentePortadaHelix {
        val peticiones = mutableListOf<String>()
        var fallo: (peticion: String, token: String) -> ResultadoHelix<Nothing>? = { _, _ -> null }
        var esperarTop: CompletableDeferred<Unit>? = null

        // Categorías 1 a 3, las de los seguidos; de la 100 en adelante, una por nombre de tema.
        private val nombresDeTemas = TemaPortada.entries.flatMap { it.nombres }
        var mundo: List<Directo> = conIds(
            directos("uno", 90, "1", desde = 9_000) +
                directos("dos", 60, "2", desde = 8_000) +
                directos("tres", 60, "3", desde = 7_000) +
                directos("mexico", 12, "50", desde = 8_500, etiquetas = listOf("México")) +
                directos("drops", 30, "51", desde = 8_400, etiquetas = listOf("DropsActivados")) +
                directos("variado", 80, "52", desde = 6_000) +
                directos("ingles", 200, "53", desde = 90_000, idioma = "en") +
                TemaPortada.entries.flatMap { tema ->
                    directos("tema-${tema.name}", 25, idDeNombre(tema.nombres.first()), desde = 5_000)
                },
        )

        private fun conIds(directos: List<Directo>) = directos.mapIndexed { i, d -> d.copy(idCanal = "${1_000 + i}") }

        private fun idDeNombre(nombre: String) = "${100 + nombresDeTemas.indexOf(nombre)}"

        fun loginDe(idCanal: String) = mundo.firstOrNull { it.idCanal == idCanal }?.login ?: "clip-$idCanal"

        private fun <T> responder(peticion: String, token: String, datos: () -> T): ResultadoHelix<T> {
            peticiones += peticion
            return fallo(peticion, token) ?: ResultadoHelix.Ok(datos())
        }

        override suspend fun directos(
            accessToken: String,
            filtros: FiltrosDirectos,
            cursor: String?,
        ) = responder("directos ${filtros.idiomas} ${filtros.idsCategoria} $cursor", accessToken) {
            val todos = mundo
                .filter { filtros.idiomas.isEmpty() || it.idioma in filtros.idiomas }
                .filter { filtros.idsCategoria.isEmpty() || it.idCategoria in filtros.idsCategoria }
                .sortedByDescending { it.espectadores }
            val desde = cursor?.toInt() ?: 0
            val hasta = desde + 100
            PaginaDirectos(todos.drop(desde).take(100), hasta.toString().takeIf { hasta < todos.size })
        }

        override suspend fun categoriasTop(accessToken: String): ResultadoHelix<PaginaCategorias> {
            esperarTop?.await()
            return responder("top", accessToken) {
                PaginaCategorias((listOf("1", "2", "3") + (50..70).map { "$it" }).map(::categoria), null)
            }
        }

        override suspend fun categorias(
            accessToken: String,
            ids: List<String>,
            nombres: List<String>,
        ) = responder("categorias", accessToken) {
            ids.map(::categoria) + nombres.map { Categoria(idDeNombre(it), it, null) }
        }

        override suspend fun clips(
            accessToken: String,
            idCategoria: String,
            desde: Instant,
            hasta: Instant,
        ): ResultadoHelix<List<ClipConIdioma>> = responder("clips $idCategoria", accessToken) {
            (1..5).map { clip("$idCategoria-$it", "9$idCategoria$it", vistas = it) }
        }
    }

    private companion object {
        const val MINUTO = 60_000L
        val SEGUIDOS = directos("seguido-a", 3, "1") + directos("seguido-b", 2, "2") + directos("seguido-c", 1, "3")
    }
}
