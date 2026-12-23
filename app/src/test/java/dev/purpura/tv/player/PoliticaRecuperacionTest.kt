package dev.purpura.tv.player

import dev.purpura.tv.player.stream.FormatoStream
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResultadoStream
import dev.purpura.tv.player.stream.StreamResolver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PoliticaRecuperacionTest {

    private class ResolvedorGuionizado(
        private val ahoraMs: () -> Long,
        private val respuesta: suspend (intento: Int) -> ResultadoStream,
    ) : StreamResolver {
        val momentos = mutableListOf<Long>()
        override suspend fun resolver(origen: OrigenStream): ResultadoStream {
            momentos.add(ahoraMs())
            return respuesta(momentos.size)
        }
    }

    private val directo = OrigenStream.Directo("canal_uno")
    private val sinRed = ResultadoStream.Error("Sin red", esDeRed = true)

    @Test
    fun laPrimeraPeticionSinRedSeReintentaHastaQueVuelve() = runTest {
        val disponible = ResultadoStream.Disponible("https://example.invalid/a.m3u8", emptyList())
        val resolvedor = ResolvedorGuionizado({ testScheduler.currentTime }) { if (it < 3) sinRed else disponible }

        assertEquals(disponible, resolvedor.resolverConReintentos(directo) { testScheduler.currentTime })
        assertEquals(listOf(0L, 1_000L, 3_000L), resolvedor.momentos)
    }

    @Test
    fun laPrimeraPeticionSeRindeAntesDeTreintaSegundos() = runTest {
        val inmediato = ResolvedorGuionizado({ testScheduler.currentTime }) { sinRed }
        assertEquals(sinRed, inmediato.resolverConReintentos(directo) { testScheduler.currentTime })
        assertEquals(listOf(0L, 1_000L, 3_000L, 8_000L, 18_000L, 28_000L), inmediato.momentos)

        // Si cada intento tarda 15 s en fallar no se encadenan los cinco.
        val inicio = testScheduler.currentTime
        val lento = ResolvedorGuionizado({ testScheduler.currentTime - inicio }) {
            delay(15_000L)
            sinRed
        }
        assertEquals(sinRed, lento.resolverConReintentos(directo) { testScheduler.currentTime })
        assertEquals(listOf(0L, 16_000L), lento.momentos)
    }

    @Test
    fun unErrorQueNoEsDeRedVaDirecto() = runTest {
        val resultados = listOf(
            ResultadoStream.Error("Login de canal inválido"),
            ResultadoStream.Desconectado,
            ResultadoStream.Restringido,
        )
        for (resultado in resultados) {
            val resolvedor = ResolvedorGuionizado({ testScheduler.currentTime }) { resultado }
            assertEquals(resultado, resolvedor.resolverConReintentos(directo) { testScheduler.currentTime })
            assertEquals(1, resolvedor.momentos.size)
        }
    }

    @Test
    fun salirCancelaLaEsperaDeLaPrimeraPeticion() = runTest {
        val resolvedor = ResolvedorGuionizado({ testScheduler.currentTime }) { sinRed }
        var recibido: ResultadoStream? = null
        val trabajo = launch {
            recibido = resolvedor.resolverConReintentos(directo) { testScheduler.currentTime }
        }
        advanceTimeBy(1_500L)
        runCurrent()
        assertEquals(2, resolvedor.momentos.size)

        trabajo.cancel()
        advanceTimeBy(60_000L)
        runCurrent()

        assertEquals(2, resolvedor.momentos.size)
        assertEquals(null, recibido)
    }

    private fun controladorFin(
        scope: CoroutineScope,
        terminales: MutableList<ResultadoTerminalRecuperacion>,
        nuevas: MutableList<Long> = mutableListOf(),
        ahoraMs: () -> Long,
        respuesta: () -> ResultadoStream,
    ) = ControladorRecuperacion(
        scope = scope,
        resolvedor = object : StreamResolver {
            override suspend fun resolver(origen: OrigenStream): ResultadoStream = respuesta()
        },
        origenActual = { OrigenStream.Directo("canal_uno") },
        onReintentarMismaUrl = { _, _ -> },
        onNuevaUrlDisponible = { _, _ -> nuevas.add(ahoraMs()) },
        onErrorTerminal = { _, resultado -> terminales.add(resultado) },
        politica = PoliticaRecuperacion(ahoraMs = ahoraMs),
    )

    @Test
    fun alTerminarElDirectoSiElCanalYaNoEstaAcabaEnDesconectado() = runTest {
        val terminales = mutableListOf<ResultadoTerminalRecuperacion>()
        val controlador = controladorFin(this, terminales, ahoraMs = { testScheduler.currentTime }) {
            ResultadoStream.Desconectado
        }

        controlador.alTerminarDirecto()
        assertTrue(controlador.reconectando.value)
        runCurrent()

        assertEquals(listOf(ResultadoTerminalRecuperacion.Desconectado), terminales)
        assertFalse(controlador.reconectando.value)
    }

    @Test
    fun siElDirectoSoloSeCayoEntregaLaUrlNueva() = runTest {
        val terminales = mutableListOf<ResultadoTerminalRecuperacion>()
        val nuevas = mutableListOf<Long>()
        val controlador = controladorFin(this, terminales, nuevas, { testScheduler.currentTime }) {
            ResultadoStream.Disponible("https://example.invalid/nuevo.m3u8", emptyList())
        }

        controlador.alTerminarDirecto()
        runCurrent()

        assertEquals(listOf(0L), nuevas)
        assertTrue(terminales.isEmpty())
    }

    @Test
    fun siTwitchSigueDandoLaListaCerradaPreguntaCadaVezMenosYAcabaEnDesconectado() = runTest {
        val terminales = mutableListOf<ResultadoTerminalRecuperacion>()
        val nuevas = mutableListOf<Long>()
        val controlador = controladorFin(this, terminales, nuevas, { testScheduler.currentTime }) {
            ResultadoStream.Disponible("https://example.invalid/cerrada.m3u8", emptyList())
        }

        repeat(RETRASOS_FIN_DIRECTO_MS.size + 1) {
            controlador.alTerminarDirecto()
            advanceTimeBy(30_000L)
            runCurrent()
        }

        assertEquals(listOf(0L, 35_000L, 70_000L, 110_000L, 150_000L), nuevas)
        assertEquals(listOf(ResultadoTerminalRecuperacion.Desconectado), terminales)
    }

    @Test
    fun salirMientrasSePreguntaPorUnDirectoTerminadoNoHaceNada() = runTest {
        val terminales = mutableListOf<ResultadoTerminalRecuperacion>()
        val controlador = controladorFin(this, terminales, ahoraMs = { testScheduler.currentTime }) {
            ResultadoStream.Desconectado
        }

        controlador.alTerminarDirecto()
        controlador.cancelar()
        advanceTimeBy(60_000L)
        runCurrent()

        assertTrue(terminales.isEmpty())
        assertFalse(controlador.reconectando.value)
    }

    @Test
    fun dosParadasEnSesentaSegundosDevuelvenElRetrasoNormal() {
        var relojMs = 0L
        val politica = PoliticaRecuperacion(ahoraMs = { relojMs })

        assertFalse(politica.registrarParada())
        relojMs = 60_001L
        assertFalse(politica.registrarParada())
        relojMs += 60_000L
        assertTrue(politica.registrarParada())
    }

    @Test
    fun treintaSegundosEstablesNoBorranLaParadaPeroCambiarDeCanalSi() {
        var relojMs = 0L
        val politica = PoliticaRecuperacion(ahoraMs = { relojMs })

        politica.registrarParada()
        politica.alCambiarReproduciendo(true)
        relojMs = 40_000L
        assertTrue(politica.actualizarEstabilidad())
        assertTrue(politica.registrarParada())

        politica.olvidarParadas()
        assertFalse(politica.registrarParada())
    }

    @Test
    fun atrasadoEnDirectoReintentaAlMomentoYEnLaCuartaVezPasaALaViaDeRed() {
        var relojMs = 0L
        val politica = PoliticaRecuperacion(ahoraMs = { relojMs })

        repeat(3) {
            assertEquals(
                AccionRecuperacion.MismaUrl(esperaMs = 0L, volverAlDirecto = true),
                politica.decidirAnteError(
                    codigoError = CODIGO_ERROR_ATRASADO_DIRECTO,
                    codigoHttp = null,
                    tipoOrigen = TipoOrigenRecuperacion.DIRECTO,
                ),
            )
            relojMs += 5_000L
        }
        assertEquals(3, politica.atrasosDirecto)
        assertEquals(0, politica.intentosRed)

        // Cuarta vez sin estabilizarse 30 s: pasa a la vía de red (1 s con misma URL y salto al directo).
        assertEquals(
            AccionRecuperacion.MismaUrl(esperaMs = 1_000L, volverAlDirecto = true),
            politica.decidirAnteError(
                codigoError = CODIGO_ERROR_ATRASADO_DIRECTO,
                codigoHttp = null,
                tipoOrigen = TipoOrigenRecuperacion.DIRECTO,
            ),
        )
        assertEquals(1, politica.intentosRed)

        // Siguiente fallo ya pide URL nueva a los 2 s.
        assertEquals(
            AccionRecuperacion.NuevaUrl(esperaMs = 2_000L),
            politica.decidirAnteError(
                codigoError = CODIGO_ERROR_ATRASADO_DIRECTO,
                codigoHttp = null,
                tipoOrigen = TipoOrigenRecuperacion.DIRECTO,
            ),
        )

        // Tras 30 s seguidos reproduciendo, el contador de atrasos vuelve a cero.
        politica.alCambiarReproduciendo(true)
        relojMs += TIEMPO_ESTABILIDAD_RECUPERACION_MS
        assertEquals(
            AccionRecuperacion.MismaUrl(esperaMs = 0L, volverAlDirecto = true),
            politica.decidirAnteError(
                codigoError = CODIGO_ERROR_ATRASADO_DIRECTO,
                codigoHttp = null,
                tipoOrigen = TipoOrigenRecuperacion.DIRECTO,
            ),
        )
        assertEquals(1, politica.atrasosDirecto)
        assertEquals(0, politica.intentosRed)
    }

    @Test
    fun redYTimeoutSiguenSecuenciaCompletaHastaAgotarse() {
        assertEquals(14, RETRASOS_RECUPERACION_RED_MS.size)
        assertEquals(308_000L, RETRASOS_RECUPERACION_RED_MS.sum())

        val politicaDirecto = PoliticaRecuperacion(ahoraMs = { 0L })
        val codigosRed = listOf(
            2000,
            2001,
            2004,
            CODIGO_ERROR_TIEMPO_AGOTADO,
            2008,
            2999,
            2001,
            2002,
            2003,
            2004,
            2005,
            2006,
            CODIGO_ERROR_TIEMPO_AGOTADO,
            2999,
        )
        val esperadasDirecto = listOf(
            AccionRecuperacion.MismaUrl(esperaMs = 1_000L, volverAlDirecto = true),
            AccionRecuperacion.NuevaUrl(esperaMs = 2_000L),
            AccionRecuperacion.NuevaUrl(esperaMs = 5_000L),
            AccionRecuperacion.NuevaUrl(esperaMs = 10_000L),
            AccionRecuperacion.NuevaUrl(esperaMs = 20_000L),
            AccionRecuperacion.NuevaUrl(esperaMs = 30_000L),
            AccionRecuperacion.NuevaUrl(esperaMs = 30_000L),
            AccionRecuperacion.NuevaUrl(esperaMs = 30_000L),
            AccionRecuperacion.NuevaUrl(esperaMs = 30_000L),
            AccionRecuperacion.NuevaUrl(esperaMs = 30_000L),
            AccionRecuperacion.NuevaUrl(esperaMs = 30_000L),
            AccionRecuperacion.NuevaUrl(esperaMs = 30_000L),
            AccionRecuperacion.NuevaUrl(esperaMs = 30_000L),
            AccionRecuperacion.NuevaUrl(esperaMs = 30_000L),
        )

        codigosRed.zip(esperadasDirecto).forEach { (codigo, esperada) ->
            assertEquals(
                esperada,
                politicaDirecto.decidirAnteError(
                    codigoError = codigo,
                    codigoHttp = null,
                    tipoOrigen = TipoOrigenRecuperacion.DIRECTO,
                ),
            )
        }
        assertEquals(
            AccionRecuperacion.Error,
            politicaDirecto.decidirAnteError(
                codigoError = 2001,
                codigoHttp = null,
                tipoOrigen = TipoOrigenRecuperacion.DIRECTO,
            ),
        )

        // En VOD, el primer intento conserva la posición (volverAlDirecto = false).
        val politicaVod = PoliticaRecuperacion(ahoraMs = { 0L })
        assertEquals(
            AccionRecuperacion.MismaUrl(esperaMs = 1_000L, volverAlDirecto = false),
            politicaVod.decidirAnteError(
                codigoError = CODIGO_ERROR_TIEMPO_AGOTADO,
                codigoHttp = null,
                tipoOrigen = TipoOrigenRecuperacion.VOD,
            ),
        )
        assertEquals(
            AccionRecuperacion.NuevaUrl(esperaMs = 2_000L),
            politicaVod.decidirAnteError(
                codigoError = 2001,
                codigoHttp = null,
                tipoOrigen = TipoOrigenRecuperacion.VOD,
            ),
        )
    }

    @Test
    fun decodificadorFormatoYRestoDevuelvenErrorInmediato() {
        val politica = PoliticaRecuperacion(ahoraMs = { 0L })
        val noRecuperables = listOf(1000, 1001, 1004, 3000, 3001, 3999, 4000, 4001, 4999, 5001, 6000)

        for (codigo in noRecuperables) {
            assertEquals(
                "El código $codigo debe terminar en Error",
                AccionRecuperacion.Error,
                politica.decidirAnteError(
                    codigoError = codigo,
                    codigoHttp = 403,
                    tipoOrigen = TipoOrigenRecuperacion.DIRECTO,
                ),
            )
        }
        assertEquals(0, politica.intentosRed)
        assertEquals(0, politica.atrasosDirecto)
    }

    @Test
    fun http403_404_410PidenUrlNuevaEnPrimerIntentoPeroOtrosHttpONullNo() {
        for (origen in listOf(TipoOrigenRecuperacion.DIRECTO, TipoOrigenRecuperacion.VOD)) {
            for (httpCaducado in listOf(403, 404, 410)) {
                val politica = PoliticaRecuperacion(ahoraMs = { 0L })
                assertEquals(
                    AccionRecuperacion.NuevaUrl(esperaMs = 1_000L),
                    politica.decidirAnteError(
                        codigoError = 2004,
                        codigoHttp = httpCaducado,
                        tipoOrigen = origen,
                    ),
                )
            }

            for (httpNoCaducado in listOf(null, 429, 500, 502, 503)) {
                val politica = PoliticaRecuperacion(ahoraMs = { 0L })
                assertEquals(
                    AccionRecuperacion.MismaUrl(
                        esperaMs = 1_000L,
                        volverAlDirecto = origen == TipoOrigenRecuperacion.DIRECTO,
                    ),
                    politica.decidirAnteError(
                        codigoError = 2004,
                        codigoHttp = httpNoCaducado,
                        tipoOrigen = origen,
                    ),
                )
            }
        }
    }

    @Test
    fun clipNuncaPideUrlNuevaNiConHttpCaducadoNiDesdeElSegundoIntento() {
        val politica = PoliticaRecuperacion(ahoraMs = { 0L })
        val httpPorIntento = listOf(403, 404, 410, 500, null, 403, 404, 410, 500, null, 403, 404, 410, 500)

        httpPorIntento.zip(RETRASOS_RECUPERACION_RED_MS).forEach { (codigoHttp, espera) ->
            assertEquals(
                AccionRecuperacion.MismaUrl(esperaMs = espera, volverAlDirecto = false),
                politica.decidirAnteError(
                    codigoError = 2004,
                    codigoHttp = codigoHttp,
                    tipoOrigen = TipoOrigenRecuperacion.CLIP,
                ),
            )
        }
        assertEquals(
            AccionRecuperacion.Error,
            politica.decidirAnteError(
                codigoError = 2004,
                codigoHttp = 403,
                tipoOrigen = TipoOrigenRecuperacion.CLIP,
            ),
        )
    }

    @Test
    fun intentosNoSeReinicianAntesDe30sYSiTras30sSeguidosReproduciendo() = runTest {
        val origen = OrigenStream.Directo("canal_uno")
        val politica = PoliticaRecuperacion(ahoraMs = { testScheduler.currentTime })
        val mismasUrls = mutableListOf<Boolean>()
        val nuevasUrls = mutableListOf<String>()

        val controlador = ControladorRecuperacion(
            scope = this,
            resolvedor = object : StreamResolver {
                override suspend fun resolver(origen: OrigenStream): ResultadoStream =
                    ResultadoStream.Disponible(
                        urlMaestra = "https://example.invalid/nuevo.m3u8",
                        variantes = emptyList(),
                        formato = FormatoStream.HLS,
                    )
            },
            origenActual = { origen },
            onReintentarMismaUrl = { _, volver -> mismasUrls.add(volver) },
            onNuevaUrlDisponible = { _, res -> nuevasUrls.add(res.urlMaestra) },
            onErrorTerminal = { _, _ -> },
            politica = politica,
        )

        // Primer fallo de red: espera 1 s y reintenta con misma URL.
        assertTrue(controlador.manejarError(codigoError = 2001))
        assertTrue(controlador.reconectando.value)
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(listOf(true), mismasUrls)
        assertEquals(1, controlador.intentosRed)

        // Llega a listo y reproduce 29.999 s (menos de 30 s): NO reinicia contadores.
        controlador.alEstadoListo()
        assertFalse(controlador.reconectando.value)
        controlador.alCambiarReproduciendo(true)
        advanceTimeBy(29_999L)
        runCurrent()
        assertEquals(1, controlador.intentosRed)

        // Si se interrumpe antes de los 30 s, el siguiente fallo va al intento 2 (2 s y URL nueva).
        controlador.alCambiarReproduciendo(false)
        assertTrue(controlador.manejarError(codigoError = 2001))
        advanceTimeBy(1_999L)
        runCurrent()
        assertTrue(nuevasUrls.isEmpty())
        advanceTimeBy(1L)
        runCurrent()
        assertEquals(1, nuevasUrls.size)
        assertEquals(2, controlador.intentosRed)

        // Reproduce 15 s, se pausa 20 s y reproduce 20 s: nunca hubo 30 s seguidos -> NO reinicia.
        controlador.alCambiarReproduciendo(true)
        advanceTimeBy(15_000L)
        runCurrent()
        controlador.alCambiarReproduciendo(false)
        advanceTimeBy(20_000L)
        runCurrent()
        controlador.alCambiarReproduciendo(true)
        advanceTimeBy(20_000L)
        runCurrent()
        assertEquals(2, controlador.intentosRed)

        // Completa los 10 s restantes hasta cumplir 30 s seguidos reproduciendo: el siguiente fallo
        // reinicia a cero antes de contar y vuelve a empezar en el intento 1 (1 s con misma URL).
        advanceTimeBy(10_000L)
        runCurrent()
        mismasUrls.clear()
        assertTrue(controlador.manejarError(codigoError = 2001))
        assertEquals(1, controlador.intentosRed)
        assertEquals(0, controlador.atrasosDirecto)
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(listOf(true), mismasUrls)
        assertEquals(1, controlador.intentosRed)

        controlador.cancelar()
    }

    @Test
    fun resolvedorEnErrorRecorreTodaLaSecuenciaYEstadosTerminalesDetienenReintentos() = runTest {
        val origen = OrigenStream.Vod("vod_123")
        val momentosResolucion = mutableListOf<Long>()
        val terminales = mutableListOf<ResultadoTerminalRecuperacion>()

        val controladorAgotado = ControladorRecuperacion(
            scope = this,
            resolvedor = object : StreamResolver {
                override suspend fun resolver(origen: OrigenStream): ResultadoStream {
                    momentosResolucion.add(testScheduler.currentTime)
                    return ResultadoStream.Error("Sin conexión")
                }
            },
            origenActual = { origen },
            onReintentarMismaUrl = { _, _ -> },
            onNuevaUrlDisponible = { _, _ -> },
            onErrorTerminal = { _, res -> terminales.add(res) },
            politica = PoliticaRecuperacion(ahoraMs = { testScheduler.currentTime }),
        )

        // HTTP 403 dispara resolución desde el primer intento y encadena los 14 intentos (308 s).
        assertTrue(controladorAgotado.manejarError(codigoError = 2004, codigoHttp = 403))
        val acumuladoEsperado = listOf(
            1_000L,
            3_000L,
            8_000L,
            18_000L,
            38_000L,
            68_000L,
            98_000L,
            128_000L,
            158_000L,
            188_000L,
            218_000L,
            248_000L,
            278_000L,
            308_000L,
        )
        for (espera in RETRASOS_RECUPERACION_RED_MS) {
            advanceTimeBy(espera)
            runCurrent()
        }
        assertEquals(acumuladoEsperado, momentosResolucion)
        assertEquals(listOf(ResultadoTerminalRecuperacion.Error), terminales)
        assertFalse(controladorAgotado.reconectando.value)

        // Desconectado, Restringido y NoEncontrado aplican el estado y detienen los reintentos.
        val casosTerminales = listOf(
            ResultadoStream.Desconectado to ResultadoTerminalRecuperacion.Desconectado,
            ResultadoStream.Restringido to ResultadoTerminalRecuperacion.Restringido,
            ResultadoStream.NoEncontrado to ResultadoTerminalRecuperacion.NoEncontrado,
        )
        for ((respuestaStream, terminalEsperado) in casosTerminales) {
            var llamadas = 0
            val recibidos = mutableListOf<ResultadoTerminalRecuperacion>()
            val controlador = ControladorRecuperacion(
                scope = this,
                resolvedor = object : StreamResolver {
                    override suspend fun resolver(origen: OrigenStream): ResultadoStream {
                        llamadas += 1
                        return respuestaStream
                    }
                },
                origenActual = { origen },
                onReintentarMismaUrl = { _, _ -> },
                onNuevaUrlDisponible = { _, _ -> },
                onErrorTerminal = { _, res -> recibidos.add(res) },
                politica = PoliticaRecuperacion(ahoraMs = { testScheduler.currentTime }),
            )
            assertTrue(controlador.manejarError(codigoError = 2004, codigoHttp = 403))
            advanceTimeBy(1_000L)
            runCurrent()
            advanceTimeBy(60_000L)
            runCurrent()
            assertEquals(1, llamadas)
            assertEquals(listOf(terminalEsperado), recibidos)
            assertFalse(controlador.reconectando.value)
        }
    }

    @Test
    fun siCambiaElOrigenDuranteLaEsperaODelResolvedorElIntentoNoHaceNada() = runTest {
        var origenActual: OrigenStream = OrigenStream.Directo("canal_a")
        var reintentosMismaUrl = 0
        var nuevasUrls = 0
        var erroresTerminales = 0
        var llamadasResolvedor = 0

        // Caso 1: cambia el origen durante la espera de 1 s.
        val controladorEspera = ControladorRecuperacion(
            scope = this,
            resolvedor = object : StreamResolver {
                override suspend fun resolver(origen: OrigenStream): ResultadoStream {
                    llamadasResolvedor += 1
                    return ResultadoStream.Disponible("https://example.invalid/a.m3u8", emptyList())
                }
            },
            origenActual = { origenActual },
            onReintentarMismaUrl = { _, _ -> reintentosMismaUrl += 1 },
            onNuevaUrlDisponible = { _, _ -> nuevasUrls += 1 },
            onErrorTerminal = { _, _ -> erroresTerminales += 1 },
            politica = PoliticaRecuperacion(ahoraMs = { testScheduler.currentTime }),
        )

        assertTrue(controladorEspera.manejarError(codigoError = 2001))
        advanceTimeBy(500L)
        runCurrent()
        origenActual = OrigenStream.Directo("canal_b")
        advanceTimeBy(1_000L)
        runCurrent()

        assertEquals(0, reintentosMismaUrl)
        assertEquals(0, llamadasResolvedor)
        assertEquals(0, nuevasUrls)
        assertEquals(0, erroresTerminales)

        // Caso 2: cambia el origen mientras el resolvedor está respondiendo.
        origenActual = OrigenStream.Directo("canal_a")
        val respuestaDiferida = CompletableDeferred<ResultadoStream>()
        val controladorResolvedor = ControladorRecuperacion(
            scope = this,
            resolvedor = object : StreamResolver {
                override suspend fun resolver(origen: OrigenStream): ResultadoStream {
                    llamadasResolvedor += 1
                    return respuestaDiferida.await()
                }
            },
            origenActual = { origenActual },
            onReintentarMismaUrl = { _, _ -> reintentosMismaUrl += 1 },
            onNuevaUrlDisponible = { _, _ -> nuevasUrls += 1 },
            onErrorTerminal = { _, _ -> erroresTerminales += 1 },
            politica = PoliticaRecuperacion(ahoraMs = { testScheduler.currentTime }),
        )

        assertTrue(controladorResolvedor.manejarError(codigoError = 2004, codigoHttp = 403))
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(1, llamadasResolvedor)

        origenActual = OrigenStream.Directo("canal_c")
        respuestaDiferida.complete(
            ResultadoStream.Disponible("https://example.invalid/viejo.m3u8", emptyList()),
        )
        runCurrent()

        assertEquals(0, reintentosMismaUrl)
        assertEquals(0, nuevasUrls)
        assertEquals(0, erroresTerminales)
    }

    @Test
    fun cancelarDetieneEsperaYReiniciaContadores() = runTest {
        val origen = OrigenStream.Directo("canal_x")
        var reintentos = 0
        val controlador = ControladorRecuperacion(
            scope = this,
            resolvedor = object : StreamResolver {
                override suspend fun resolver(origen: OrigenStream): ResultadoStream =
                    ResultadoStream.Disponible("https://example.invalid/x.m3u8", emptyList())
            },
            origenActual = { origen },
            onReintentarMismaUrl = { _, _ -> reintentos += 1 },
            onNuevaUrlDisponible = { _, _ -> reintentos += 1 },
            onErrorTerminal = { _, _ -> reintentos += 1 },
            politica = PoliticaRecuperacion(ahoraMs = { testScheduler.currentTime }),
        )

        assertTrue(controlador.manejarError(codigoError = 2001))
        assertTrue(controlador.reconectando.value)
        advanceTimeBy(500L)
        controlador.cancelar()
        assertFalse(controlador.reconectando.value)
        assertEquals(0, controlador.intentosRed)

        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(0, reintentos)
    }
}
