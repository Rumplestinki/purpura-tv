package dev.purpura.tv.ui.ajustes

import dev.purpura.tv.datos.actualizacion.AlmacenActualizacion
import dev.purpura.tv.datos.actualizacion.ApkPublicado
import dev.purpura.tv.datos.actualizacion.AperturaPermiso
import dev.purpura.tv.datos.actualizacion.BuscadorActualizaciones
import dev.purpura.tv.datos.actualizacion.ControladorActualizacion
import dev.purpura.tv.datos.actualizacion.EstadoActualizacion
import dev.purpura.tv.datos.actualizacion.FuenteApk
import dev.purpura.tv.datos.actualizacion.InstaladorSistema
import dev.purpura.tv.datos.actualizacion.MotivoFallo
import dev.purpura.tv.datos.actualizacion.ResultadoDescarga
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import java.io.File
import dev.purpura.tv.datos.actualizacion.PreferenciasMemoria
import dev.purpura.tv.datos.actualizacion.ResultadoActualizacion
import dev.purpura.tv.datos.actualizacion.VersionApp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AcercaDeViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val apk = ApkPublicado("a.apk", 10L, "https://github.com/Rumplestinki/purpura-tv/releases/download/v0.3.0/a.apk", "b".repeat(64))

    @Before
    fun configurar() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private var descargas = 0

    private fun controlador(alcance: CoroutineScope, resultado: ResultadoDescarga = ResultadoDescarga.Fallo(MotivoFallo.SinConexion)) =
        ControladorActualizacion(
            alcance = alcance,
            fuente = FuenteApk { _, _, _ -> descargas++; resultado },
            sistema = object : InstaladorSistema {
                override fun tienePermiso() = true
                override fun pedirPermiso() = AperturaPermiso.Ninguna
                override fun instalar(archivo: File) = Unit
            },
            dispatcherIo = dispatcher,
        )

    private fun crear(
        prefs: PreferenciasMemoria = PreferenciasMemoria(),
        alcance: CoroutineScope = TestScope(dispatcher),
        respuesta: suspend () -> ResultadoActualizacion,
    ): AcercaDeViewModel {
        val almacen = AlmacenActualizacion(prefs, VersionApp(0, 2, 0))
        return AcercaDeViewModel(
            buscador = BuscadorActualizaciones(almacen, respuesta, { 1L }),
            almacen = almacen,
            controlador = controlador(alcance),
            versionInstalada = "0.2.0",
        )
    }

    @Test
    fun pasaPorBuscandoYMuestraLaVersionNuevaConNovedadesLimpias() = runTest(dispatcher) {
        val puerta = CompletableDeferred<ResultadoActualizacion>()
        val vm = crear { puerta.await() }

        vm.buscar()
        advanceUntilIdle()
        assertEquals(BusquedaActualizacion.Buscando, vm.estado.value.busqueda)

        puerta.complete(
            ResultadoActualizacion.Disponible(VersionApp(0, 3, 0), "## Hola\n* **uno**", null, apk),
        )
        advanceUntilIdle()
        assertEquals(BusquedaActualizacion.Disponible("0.3.0", "Hola\n• uno"), vm.estado.value.busqueda)
    }

    @Test
    fun mapeaAlDiaSinPublicarYError() = runTest(dispatcher) {
        var respuesta: ResultadoActualizacion = ResultadoActualizacion.AlDia
        val vm = crear { respuesta }

        vm.buscar(); advanceUntilIdle()
        assertEquals(BusquedaActualizacion.AlDia, vm.estado.value.busqueda)
        respuesta = ResultadoActualizacion.SinPublicar
        vm.buscar(); advanceUntilIdle()
        assertEquals(BusquedaActualizacion.SinPublicar, vm.estado.value.busqueda)
        respuesta = ResultadoActualizacion.Error("x")
        vm.buscar(); advanceUntilIdle()
        assertEquals(BusquedaActualizacion.Error, vm.estado.value.busqueda)
    }

    @Test
    fun unaSegundaPulsacionMientrasBuscaNoLanzaOtraBusqueda() = runTest(dispatcher) {
        var llamadas = 0
        val puerta = CompletableDeferred<ResultadoActualizacion>()
        val vm = crear { llamadas++; puerta.await() }

        vm.buscar(); advanceUntilIdle()
        vm.buscar(); advanceUntilIdle()
        puerta.complete(ResultadoActualizacion.AlDia); advanceUntilIdle()

        assertEquals(1, llamadas)
    }

    @Test
    fun muestraLaVersionRecordadaSinRed() = runTest(dispatcher) {
        val prefs = PreferenciasMemoria()
        AlmacenActualizacion(prefs, VersionApp(0, 2, 0)).guardarComprobacion(
            1L,
            ResultadoActualizacion.Disponible(VersionApp(0, 3, 0), "Notas", null, apk).let {
                dev.purpura.tv.datos.actualizacion.VersionDisponible(it.version, it.novedades, it.fecha, it.apk)
            },
        )
        val vm = crear(prefs) { error("sin red") }

        assertEquals(BusquedaActualizacion.Disponible("0.3.0", "Notas"), vm.estado.value.busqueda)
    }

    @Test
    fun elInterruptorSeGuardaYEmpiezaActivado() = runTest(dispatcher) {
        val prefs = PreferenciasMemoria()
        val vm = crear(prefs) { ResultadoActualizacion.AlDia }
        assertTrue(vm.estado.value.avisar)

        vm.cambiarAvisar(false)

        assertFalse(vm.estado.value.avisar)
        assertFalse(AlmacenActualizacion(prefs, VersionApp(0, 2, 0)).avisarActivado())
    }

    @Test
    fun actualizarSinVersionRecordadaNoHaceNada() = runTest(dispatcher) {
        val vm = crear { ResultadoActualizacion.AlDia }
        vm.actualizar(); advanceUntilIdle()
        assertEquals(0, descargas)
        assertEquals(EstadoActualizacion.Inactivo, vm.estado.value.instalacion.value)
    }

    @Test
    fun actualizarLanzaLaDescargaYElErrorLlegaAlEstadoDeLaPantalla() = runTest(dispatcher) {
        val vm = crear(alcance = this) { ResultadoActualizacion.Disponible(VersionApp(0, 3, 0), "n", null, apk) }
        vm.buscar(); advanceUntilIdle()

        vm.actualizar(); advanceUntilIdle()

        assertEquals(1, descargas)
        assertEquals(EstadoActualizacion.Fallo(MotivoFallo.SinConexion), vm.estado.value.instalacion.value)
    }
}
