package dev.purpura.tv.player.mosaico

import dev.purpura.tv.player.RETRASOS_RECUPERACION_RED_MS
import dev.purpura.tv.player.TIEMPO_ESTABILIDAD_RECUPERACION_MS
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResultadoStream
import dev.purpura.tv.player.stream.StreamResolver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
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
    fun caminoDeRedUsaLasEsperasLargasYQuedaEnErrorSinQuitarRecuadro() = runBlocking {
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
        // Esperar a que las corrutinas hijas completen todos los reintentos
        while (ejecutor.tieneReintentoPendiente("canal_2")) {
            kotlinx.coroutines.yield()
        }

        assertEquals(
            RETRASOS_RECUPERACION_RED_MS.map { it + DESFASE_REINTENTO_POR_RECUADRO_MS },
            retrasosRegistrados,
        )
        assertEquals(setOf<EstadoRecuadro?>(EstadoRecuadro.Cargando), estadosObservados.toSet())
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
        var relojMs = 0L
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
            ahoraMs = { relojMs },
            esperar = { ms -> retrasosRegistrados.add(ms) },
        )

        assertTrue(ejecutor.programarReintento("canal_1"))
        while (ejecutor.tieneReintentoPendiente("canal_1")) {
            kotlinx.coroutines.yield()
        }

        assertEquals(listOf(1_000L, 2_000L), retrasosRegistrados)
        assertEquals(1, urlsEntregadas.size)
        assertEquals(2, ejecutor.intentosRealizados("canal_1"))

        // Si vuelve y se cae enseguida, sigue por donde iba
        retrasosRegistrados.clear()
        ejecutor.registrarRecuperacion("canal_1")
        relojMs += TIEMPO_ESTABILIDAD_RECUPERACION_MS - 1L
        assertTrue(ejecutor.programarReintento("canal_1"))
        while (ejecutor.tieneReintentoPendiente("canal_1")) {
            kotlinx.coroutines.yield()
        }
        assertEquals(listOf(5_000L), retrasosRegistrados)

        // Tras un rato estable, un corte posterior vuelve a empezar desde el principio
        retrasosRegistrados.clear()
        ejecutor.registrarRecuperacion("canal_1")
        relojMs += TIEMPO_ESTABILIDAD_RECUPERACION_MS
        assertTrue(ejecutor.programarReintento("canal_1"))
        while (ejecutor.tieneReintentoPendiente("canal_1")) {
            kotlinx.coroutines.yield()
        }
        assertEquals(listOf(1_000L), retrasosRegistrados)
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

        assertEquals(listOf(1_000L + DESFASE_REINTENTO_POR_RECUADRO_MS), retrasosRegistrados)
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

    @Test
    fun aguantaUnCorteDeDosMinutosYRecibeLaUrl() = runBlocking {
        val gestor = GestorMosaico(canales(2))
        var relojMs = 0L
        val urls = mutableListOf<String>()
        val ejecutor = EjecutorReintentosRed(
            scope = this,
            resolvedor = object : StreamResolver {
                override suspend fun resolver(origen: OrigenStream): ResultadoStream =
                    if (relojMs < 120_000L) ResultadoStream.Error("Sin red") else disponible()
            },
            gestor = gestor,
            onUrlDisponible = { _, url -> urls.add(url) },
            ahoraMs = { relojMs },
            esperar = { ms -> relojMs += ms },
        )

        ejecutor.programarReintento("canal_2")
        while (ejecutor.tieneReintentoPendiente("canal_2")) kotlinx.coroutines.yield()

        assertEquals(1, urls.size)
        assertEquals(EstadoRecuadro.Cargando, gestor.estado.value.buscarPorLogin("canal_2")?.estado)
    }

    @Test
    fun siCaenTodosALaVezCadaUnoEsperaUnPocoMasQueElAnterior() = runBlocking {
        val esperas = mutableListOf<Long>()
        val bloqueo = CompletableDeferred<Unit>()
        val ejecutor = EjecutorReintentosRed(
            scope = this,
            resolvedor = object : StreamResolver {
                override suspend fun resolver(origen: OrigenStream): ResultadoStream = disponible()
            },
            gestor = GestorMosaico(canales(4)),
            onUrlDisponible = { _, _ -> },
            esperar = { ms ->
                esperas.add(ms)
                bloqueo.await()
            },
        )

        canales(4).forEach { ejecutor.programarReintento(it.login) }
        kotlinx.coroutines.yield()

        assertEquals(listOf(1_000L, 1_400L, 1_800L, 2_200L), esperas)
        ejecutor.cancelarTodos()
    }

    @Test
    fun cancelarMientrasPideLaUrlNoEntregaNadaNiCambiaElEstado() = runBlocking {
        for (respuesta in listOf(disponible(), ResultadoStream.Error("Sin red"), ResultadoStream.Desconectado)) {
            val gestor = GestorMosaico(canales(2))
            val peticion = CompletableDeferred<Unit>()
            var pidiendo = false
            var entregadas = 0
            val ejecutor = EjecutorReintentosRed(
                scope = this,
                resolvedor = object : StreamResolver {
                    override suspend fun resolver(origen: OrigenStream): ResultadoStream {
                        pidiendo = true
                        // Sigue hasta el final aunque lo cancelen, como una petición ya enviada
                        withContext(NonCancellable) { peticion.await() }
                        return respuesta
                    }
                },
                gestor = gestor,
                onUrlDisponible = { _, _ -> entregadas += 1 },
                esperar = { },
            )

            ejecutor.programarReintento("canal_2")
            kotlinx.coroutines.yield()
            assertTrue(pidiendo)
            assertTrue(ejecutor.tieneReintentoPendiente("canal_2"))

            ejecutor.cancelarTodos()
            gestor.actualizarEstadoRecuadro("canal_2", EstadoRecuadro.Reproduciendo)
            peticion.complete(Unit)
            repeat(3) { kotlinx.coroutines.yield() }

            assertEquals(0, entregadas)
            assertFalse(ejecutor.tieneReintentoPendiente("canal_2"))
            assertEquals(
                EstadoRecuadro.Reproduciendo,
                gestor.estado.value.buscarPorLogin("canal_2")?.estado,
            )
        }
    }

    @Test
    fun reintentarAManoNoEsperaYEmpiezaDeCero() = runBlocking {
        val gestor = GestorMosaico(canales(2))
        val esperas = mutableListOf<Long>()
        val respuestas = ArrayDeque(
            listOf(ResultadoStream.Desconectado, ResultadoStream.Error("Sin red"), disponible()),
        )
        var entregadas = 0
        val ejecutor = EjecutorReintentosRed(
            scope = this,
            resolvedor = object : StreamResolver {
                override suspend fun resolver(origen: OrigenStream): ResultadoStream = respuestas.removeFirst()
            },
            gestor = gestor,
            onUrlDisponible = { _, _ -> entregadas += 1 },
            esperar = { ms -> esperas.add(ms) },
        )
        ejecutor.programarReintento("canal_1")
        while (ejecutor.tieneReintentoPendiente("canal_1")) kotlinx.coroutines.yield()
        assertEquals(EstadoRecuadro.Desconectado, gestor.estado.value.principal?.estado)
        esperas.clear()

        ejecutor.reintentarAhora("canal_1")
        assertEquals(EstadoRecuadro.Cargando, gestor.estado.value.principal?.estado)
        while (ejecutor.tieneReintentoPendiente("canal_1")) kotlinx.coroutines.yield()

        // Primero sin espera; como falló, sigue con la primera espera de la serie
        assertEquals(listOf(1_000L), esperas)
        assertEquals(1, entregadas)
    }

    private fun disponible(): ResultadoStream = ResultadoStream.Disponible(
        urlMaestra = "https://example.invalid/live.m3u8",
        variantes = emptyList(),
    )
}
