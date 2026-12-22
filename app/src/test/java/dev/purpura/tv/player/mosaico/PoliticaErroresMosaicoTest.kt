package dev.purpura.tv.player.mosaico

import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResultadoStream
import dev.purpura.tv.player.stream.StreamResolver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PoliticaErroresMosaicoTest {

    private fun canales(cantidad: Int): List<CanalMosaico> = (1..cantidad).map {
        CanalMosaico(login = "canal_$it", nombreVisible = "Canal $it")
    }

    @Test
    fun clasificaErrorCodeDecodificadorRedYRestoComoRed() {
        assertEquals(CategoriaErrorReproduccion.Decodificador, clasificarErrorPlayback(4000))
        assertEquals(CategoriaErrorReproduccion.Decodificador, clasificarErrorPlayback(4001))
        assertEquals(CategoriaErrorReproduccion.Decodificador, clasificarErrorPlayback(4999))

        assertEquals(CategoriaErrorReproduccion.Red, clasificarErrorPlayback(2000))
        assertEquals(CategoriaErrorReproduccion.Red, clasificarErrorPlayback(2001))
        assertEquals(CategoriaErrorReproduccion.Red, clasificarErrorPlayback(2004))
        assertEquals(CategoriaErrorReproduccion.Red, clasificarErrorPlayback(2999))

        assertEquals(CategoriaErrorReproduccion.Red, clasificarErrorPlayback(1000))
        assertEquals(CategoriaErrorReproduccion.Red, clasificarErrorPlayback(3001))
        assertEquals(CategoriaErrorReproduccion.Red, clasificarErrorPlayback(5001))
        assertEquals(CategoriaErrorReproduccion.Red, clasificarErrorPlayback(6000))
    }

    @Test
    fun soloDecodificadorYTironesAprendenLimiteMenor() {
        assertTrue(debeAprenderLimitePorFallo(CausaDegradacion.Decodificador))
        assertTrue(debeAprenderLimitePorFallo(CausaDegradacion.Tirones))
        assertFalse(debeAprenderLimitePorFallo(CausaDegradacion.BufferingProlongado))
    }

    @Test
    fun caminoDeRedReintentaA5_15_30sYQuedaEnErrorSinQuitarRecuadro() = runBlocking {
        val gestor = GestorMosaico(canales(3))
        val retrasosRegistrados = mutableListOf<Long>()
        val estadosObservados = mutableListOf<EstadoRecuadro?>()
        val resolvedorFalso = object : StreamResolver {
            override suspend fun resolver(origen: OrigenStream): ResultadoStream =
                ResultadoStream.Error("Sin conexión")
        }

        val ejecutor = EjecutorReintentosRed(
            scope = this,
            resolvedor = resolvedorFalso,
            gestor = gestor,
            onUrlDisponible = { _, _ -> },
            esperar = { ms ->
                retrasosRegistrados.add(ms)
                estadosObservados.add(gestor.estado.value.buscarPorLogin("canal_2")?.estado)
            },
        )

        assertTrue(ejecutor.programarReintento("canal_2"))
        // Esperar a que las corrutinas hijas completen los 3 reintentos
        while (ejecutor.tieneReintentoPendiente("canal_2")) {
            kotlinx.coroutines.yield()
        }

        assertEquals(listOf(5_000L, 15_000L, 30_000L), retrasosRegistrados)
        assertEquals(
            listOf(EstadoRecuadro.Cargando, EstadoRecuadro.Cargando, EstadoRecuadro.Cargando),
            estadosObservados,
        )
        // Queda en Error ("No se pudo reproducir") sin quitar el recuadro
        val recuadro = gestor.estado.value.buscarPorLogin("canal_2")
        assertNotNull(recuadro)
        assertEquals(EstadoRecuadro.Error, recuadro?.estado)
        assertEquals(2, gestor.estado.value.secundarios.size)
    }

    @Test
    fun caminoDeRedAplicaTambienAlPrincipalYReseteaAlRecuperar() = runBlocking {
        val gestor = GestorMosaico(canales(2))
        val retrasosRegistrados = mutableListOf<Long>()
        val urlsEntregadas = mutableListOf<String>()
        var llamadas = 0
        val resolvedorFalso = object : StreamResolver {
            override suspend fun resolver(origen: OrigenStream): ResultadoStream {
                llamadas += 1
                return if (llamadas == 1) {
                    ResultadoStream.Error("Corte temporal")
                } else {
                    ResultadoStream.Disponible(
                        urlMaestra = "https://example.invalid/live.m3u8",
                        variantes = emptyList(),
                    )
                }
            }
        }

        val ejecutor = EjecutorReintentosRed(
            scope = this,
            resolvedor = resolvedorFalso,
            gestor = gestor,
            onUrlDisponible = { login, url ->
                urlsEntregadas.add("$login:$url")
            },
            esperar = { ms -> retrasosRegistrados.add(ms) },
        )

        assertTrue(ejecutor.programarReintento("canal_1"))
        while (ejecutor.tieneReintentoPendiente("canal_1")) {
            kotlinx.coroutines.yield()
        }

        assertEquals(listOf(5_000L, 15_000L), retrasosRegistrados)
        assertEquals(1, urlsEntregadas.size)
        assertEquals(2, ejecutor.intentosRealizados("canal_1"))

        // Al volver a reproducir, el contador se reinicia a cero
        ejecutor.registrarRecuperacion("canal_1")
        assertEquals(0, ejecutor.intentosRealizados("canal_1"))

        // Un corte posterior vuelve a empezar desde 5 s
        retrasosRegistrados.clear()
        assertTrue(ejecutor.programarReintento("canal_1"))
        while (ejecutor.tieneReintentoPendiente("canal_1")) {
            kotlinx.coroutines.yield()
        }
        assertEquals(listOf(5_000L), retrasosRegistrados)
    }

    @Test
    fun siElResolvedorIndicaDesconectadoQuedaDesconectadoSinQuitarRecuadro() = runBlocking {
        val gestor = GestorMosaico(canales(2))
        val retrasosRegistrados = mutableListOf<Long>()
        val resolvedorFalso = object : StreamResolver {
            override suspend fun resolver(origen: OrigenStream): ResultadoStream =
                ResultadoStream.Desconectado
        }

        val ejecutor = EjecutorReintentosRed(
            scope = this,
            resolvedor = resolvedorFalso,
            gestor = gestor,
            onUrlDisponible = { _, _ -> },
            esperar = { ms -> retrasosRegistrados.add(ms) },
        )

        assertTrue(ejecutor.programarReintento("canal_2"))
        while (ejecutor.tieneReintentoPendiente("canal_2")) {
            kotlinx.coroutines.yield()
        }

        assertEquals(listOf(5_000L), retrasosRegistrados)
        val recuadro = gestor.estado.value.buscarPorLogin("canal_2")
        assertNotNull(recuadro)
        assertEquals(EstadoRecuadro.Desconectado, recuadro?.estado)
        assertEquals(1, gestor.estado.value.secundarios.size)
    }

    @Test
    fun salirDelMosaicoCancelaReintentosPendientes() = runBlocking {
        val gestor = GestorMosaico(canales(2))
        val bloqueo = CompletableDeferred<Unit>()
        var resuelto = false
        val resolvedorFalso = object : StreamResolver {
            override suspend fun resolver(origen: OrigenStream): ResultadoStream {
                resuelto = true
                return ResultadoStream.Disponible(
                    urlMaestra = "https://example.invalid/live.m3u8",
                    variantes = emptyList(),
                )
            }
        }

        val ejecutor = EjecutorReintentosRed(
            scope = this,
            resolvedor = resolvedorFalso,
            gestor = gestor,
            onUrlDisponible = { _, _ -> },
            esperar = { bloqueo.await() },
        )

        assertTrue(ejecutor.programarReintento("canal_1"))
        assertTrue(ejecutor.programarReintento("canal_2"))
        assertTrue(ejecutor.tieneReintentoPendiente("canal_1"))
        assertTrue(ejecutor.tieneReintentoPendiente("canal_2"))

        ejecutor.cancelarTodos()
        assertFalse(ejecutor.tieneReintentoPendiente("canal_1"))
        assertFalse(ejecutor.tieneReintentoPendiente("canal_2"))
        assertEquals(0, ejecutor.intentosRealizados("canal_1"))
        assertEquals(0, ejecutor.intentosRealizados("canal_2"))
        bloqueo.complete(Unit)
        kotlinx.coroutines.yield()
        assertFalse(resuelto)
    }
}
