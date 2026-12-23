package dev.purpura.tv.datos.actualizacion

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class BuscadorActualizacionesTest {

    private val hora = 60L * 60 * 1000
    private val apk = ApkPublicado("a.apk", 10L, "https://github.com/Rumplestinki/purpura-tv/releases/download/v0.3.0/a.apk", "b".repeat(64))
    private val nueva = ResultadoActualizacion.Disponible(VersionApp(0, 3, 0), "Novedades", Instant.parse("2026-12-30T10:00:00Z"), apk)

    private class Escenario(
        val prefs: PreferenciasMemoria = PreferenciasMemoria(),
        instalada: VersionApp = VersionApp(0, 2, 0),
        var ahora: Long = 1_000L * 60 * 60 * 1000,
        var respuesta: ResultadoActualizacion = ResultadoActualizacion.AlDia,
    ) {
        var llamadas = 0
        val almacen = AlmacenActualizacion(prefs, instalada)
        val buscador = BuscadorActualizaciones(
            almacen = almacen,
            buscarEnRed = { llamadas++; respuesta },
            ahoraMs = { ahora },
        )
    }

    @Test
    fun reglaDeUnaHora() {
        assertEquals(hora, BuscadorActualizaciones.INTERVALO_MS)
        val ahora = 10 * hora
        assertTrue(BuscadorActualizaciones.debeComprobarAutomaticamente(true, 0L, ahora))
        assertFalse(BuscadorActualizaciones.debeComprobarAutomaticamente(true, ahora - hora + 1, ahora))
        assertTrue(BuscadorActualizaciones.debeComprobarAutomaticamente(true, ahora - hora, ahora))
        assertTrue(BuscadorActualizaciones.debeComprobarAutomaticamente(true, ahora + 1, ahora))
        assertFalse(BuscadorActualizaciones.debeComprobarAutomaticamente(false, 0L, ahora))
    }

    @Test
    fun a59MinutosNoConsultaLaRedYALaHoraSi() = runTest {
        val e = Escenario()
        e.buscador.comprobarSiToca()
        e.ahora += 59L * 60 * 1000
        e.buscador.comprobarSiToca()
        assertEquals(1, e.llamadas)

        e.ahora += 60L * 1000
        e.buscador.comprobarSiToca()
        assertEquals(2, e.llamadas)
    }

    @Test
    fun dosLlamadasAlMismoTiempoHacenUnaSolaPeticion() = runTest {
        val e = Escenario()
        val suelta = CompletableDeferred<Unit>()
        val buscador = BuscadorActualizaciones(
            almacen = e.almacen,
            buscarEnRed = { e.llamadas++; suelta.await(); ResultadoActualizacion.AlDia },
            ahoraMs = { e.ahora },
        )
        val primera = launch { buscador.comprobarSiToca() }
        runCurrent()
        val segunda = launch { buscador.comprobarSiToca() }
        runCurrent()
        assertEquals(1, e.llamadas)

        suelta.complete(Unit)
        primera.join()
        segunda.join()
        assertEquals(1, e.llamadas)
    }

    @Test
    fun conElAvisoApagadoNoHayComprobacionAutomaticaPeroSiManual() = runTest {
        val e = Escenario()
        e.almacen.guardarAvisar(false)

        e.buscador.comprobarSiToca()
        assertEquals(0, e.llamadas)

        e.buscador.buscar()
        assertEquals(1, e.llamadas)
    }

    @Test
    fun siFallaNoSeAnotaLaComprobacionNiSeCambiaLoRecordado() = runTest {
        val e = Escenario(respuesta = nueva)
        e.buscador.comprobarSiToca()
        e.respuesta = ResultadoActualizacion.Error("sin red")
        e.ahora += 25 * hora
        e.buscador.comprobarSiToca()

        assertEquals(2, e.llamadas)
        assertEquals(VersionApp(0, 3, 0), e.almacen.disponible.value?.version)
        e.buscador.comprobarSiToca()
        assertEquals(3, e.llamadas)
    }

    @Test
    fun recuerdaLaVersionEncontradaYSobreviveAUnReinicio() = runTest {
        val e = Escenario(respuesta = nueva)
        e.buscador.comprobarSiToca()

        val recordada = AlmacenActualizacion(e.prefs, VersionApp(0, 2, 0)).disponible.value
        assertNotNull(recordada)
        assertEquals(VersionApp(0, 3, 0), recordada!!.version)
        assertEquals("Novedades", recordada.novedades)
        assertEquals(Instant.parse("2026-12-30T10:00:00Z"), recordada.fecha)
        assertEquals(apk, recordada.apk)
    }

    @Test
    fun laRecordadaDejaDeOfrecerseCuandoLaInstaladaYaEsIgualOMayor() = runTest {
        val e = Escenario(respuesta = nueva)
        e.buscador.comprobarSiToca()

        assertNull(AlmacenActualizacion(e.prefs, VersionApp(0, 3, 0)).disponible.value)
        assertNull(AlmacenActualizacion(e.prefs, VersionApp(0, 10, 0)).disponible.value)
        assertNotNull(AlmacenActualizacion(e.prefs, VersionApp(0, 2, 9)).disponible.value)
    }

    @Test
    fun alDiaOSinPublicarLimpianLaRecordada() = runTest {
        val e = Escenario(respuesta = nueva)
        e.buscador.buscar()
        assertNotNull(e.buscador.disponible.value)

        e.respuesta = ResultadoActualizacion.SinPublicar
        e.buscador.buscar()
        assertNull(e.buscador.disponible.value)
    }

    @Test
    fun apagarElAvisoSeNotaAlMomentoYSigueApagadoTrasReiniciar() = runTest {
        val e = Escenario(respuesta = nueva)
        e.buscador.buscar()
        assertTrue(e.almacen.avisar.value)

        e.almacen.guardarAvisar(false)

        assertFalse(e.almacen.avisar.value)
        assertNotNull(e.almacen.disponible.value)
        assertFalse(AlmacenActualizacion(e.prefs, VersionApp(0, 2, 0)).avisar.value)
    }

    @Test
    fun elAvisoEstaActivadoPorDefecto() {
        assertTrue(Escenario().almacen.avisarActivado())
    }
}
