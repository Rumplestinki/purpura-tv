package dev.purpura.tv.datos.perfiles

import dev.purpura.tv.datos.helix.PerfilBreve
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PerfilesCanalesTest {

    private val lotes = mutableListOf<List<String>>()

    private fun TestScope.perfiles(
        maximo: Int = PerfilesCanales.MAXIMO_GUARDADOS,
        responder: suspend (List<String>) -> ResultadoHelix<Map<String, PerfilBreve>> = { todos(it) },
    ) = PerfilesCanales(
        fuente = { _, ids ->
            lotes += ids
            responder(ids)
        },
        alcance = backgroundScope,
        ahoraMs = { currentTime },
        maximo = maximo,
    )

    @Test
    fun poneFotoYSocioYNoRepiteLaPeticion() = runTest {
        val perfiles = perfiles()
        val directos = listOf(directo("1"), directo("2"), directo("1"), directo(null))

        perfiles.preparar(TOKEN, directos)
        perfiles.preparar(TOKEN, directos)

        assertEquals(listOf(listOf("1", "2")), lotes)
        val completos = perfiles.completar(directos)
        assertEquals(listOf("foto-1", "foto-2", "foto-1", null), completos.map { it.avatarUrl })
        assertEquals(listOf(true, true, true, false), completos.map { it.esPartner })
    }

    @Test
    fun soloPideLosQueFaltan() = runTest {
        val perfiles = perfiles()

        perfiles.obtener(TOKEN, listOf("1", "2"))
        val resultado = perfiles.obtener(TOKEN, listOf("2", "3"))

        assertEquals(listOf(listOf("1", "2"), listOf("3")), lotes)
        assertEquals(setOf("2", "3"), resultado.keys)
    }

    @Test
    fun masDeCienIdsVanEnDosPeticiones() = runTest {
        val ids = (1..150).map { it.toString() }

        val resultado = perfiles().obtener(TOKEN, ids)

        assertEquals(listOf(100, 50), lotes.map { it.size })
        assertEquals(ids.toSet(), resultado.keys)
    }

    @Test
    fun siUnLoteFallaElOtroSirve() = runTest {
        val perfiles = perfiles { if ("1" in it) ResultadoHelix.Error("fallo") else todos(it) }

        val resultado = perfiles.obtener(TOKEN, (1..150).map { it.toString() })

        assertEquals((101..150).map { it.toString() }.toSet(), resultado.keys)
    }

    @Test
    fun cualquierFalloDejaLaListaIgualYSeVuelveAIntentar() = runTest {
        val fallos = listOf<suspend () -> ResultadoHelix<Map<String, PerfilBreve>>>(
            { ResultadoHelix.Error("fallo") },
            { ResultadoHelix.NoAutorizado },
            { ResultadoHelix.LimiteExcedido(30) },
            { error("inesperado") },
        )
        val directos = listOf(directo("1"))
        for (fallo in fallos) {
            lotes.clear()
            var fallar = true
            val perfiles = perfiles { if (fallar) fallo() else todos(it) }

            perfiles.preparar(TOKEN, directos)
            assertEquals(directos, perfiles.completar(directos))

            fallar = false
            perfiles.preparar(TOKEN, directos)
            assertEquals("foto-1", perfiles.completar(directos).single().avatarUrl)
            assertEquals(2, lotes.size)
        }
    }

    @Test
    fun siTardaNoRetieneLaListaYLaRespuestaSirveDespues() = runTest {
        val perfiles = perfiles {
            delay(5_000)
            todos(it)
        }
        val directos = listOf(directo("1"))

        perfiles.preparar(TOKEN, directos)
        assertEquals(PerfilesCanales.ESPERA_MAXIMA_MS, currentTime)
        assertEquals(directos, perfiles.completar(directos))

        delay(4_000)
        assertEquals("foto-1", perfiles.completar(directos).single().avatarUrl)
        assertEquals(1, lotes.size)
    }

    @Test
    fun dosCargasALaVezCompartenLaPeticion() = runTest {
        val perfiles = perfiles {
            delay(100)
            todos(it)
        }

        val resultados = List(2) { async { perfiles.obtener(TOKEN, listOf("1")) } }.awaitAll()

        assertTrue(resultados.all { it.keys == setOf("1") })
        assertEquals(1, lotes.size)
    }

    @Test
    fun caducaYSeVuelveAPedir() = runTest {
        val perfiles = perfiles()
        perfiles.obtener(TOKEN, listOf("1"))

        delay(PerfilesCanales.CADUCIDAD_MS)

        assertEquals(null, perfiles.completar(listOf(directo("1"))).single().avatarUrl)
        perfiles.obtener(TOKEN, listOf("1"))
        assertEquals(2, lotes.size)
    }

    @Test
    fun alLlenarseOlvidaElQueHaceMasQueNoSeUsa() = runTest {
        val perfiles = perfiles(maximo = 2)
        perfiles.obtener(TOKEN, listOf("1", "2"))
        perfiles.obtener(TOKEN, listOf("1"))
        perfiles.obtener(TOKEN, listOf("3"))

        val fotos = perfiles.completar(listOf("1", "2", "3").map(::directo)).map { it.avatarUrl }

        assertEquals(listOf("foto-1", null, "foto-3"), fotos)
    }

    @Test
    fun unCanalQueTwitchNoConoceNoSePideEnCadaCarga() = runTest {
        val perfiles = perfiles { ResultadoHelix.Ok(emptyMap()) }

        repeat(2) { assertTrue(perfiles.obtener(TOKEN, listOf("1")).isEmpty()) }

        assertEquals(1, lotes.size)
    }

    private fun todos(ids: List<String>) =
        ResultadoHelix.Ok(ids.associateWith { PerfilBreve("canal$it", "foto-$it", esPartner = true) })

    private fun directo(id: String?) = Directo(
        login = "canal$id",
        nombreVisible = "canal$id",
        titulo = "",
        categoria = "",
        espectadores = 1,
        idCanal = id,
    )

    private companion object {
        const val TOKEN = "token-ficticio"
    }
}
