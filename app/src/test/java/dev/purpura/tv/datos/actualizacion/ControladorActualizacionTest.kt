package dev.purpura.tv.datos.actualizacion

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ControladorActualizacionTest {

    private val apk = ApkPublicado("a.apk", 10L, "https://x/a.apk", "b".repeat(64))

    private class SistemaFalso(
        var permiso: Boolean = true,
        var apertura: AperturaPermiso = AperturaPermiso.AjustesDeLaApp,
    ) : InstaladorSistema {
        var instalaciones = 0
        var peticionesPermiso = 0
        override fun tienePermiso() = permiso
        override fun pedirPermiso(): AperturaPermiso { peticionesPermiso++; return apertura }
        override fun instalar(archivo: File) { instalaciones++ }
    }

    private fun TestScope.crear(sistema: SistemaFalso, fuente: FuenteApk) =
        ControladorActualizacion(this, fuente, sistema, StandardTestDispatcher(testScheduler))

    @Test
    fun descargaComprobacionEInstalacionEnOrden() = runTest {
        val puerta = CompletableDeferred<Unit>()
        val vistos = mutableListOf<EstadoActualizacion>()
        val sistema = SistemaFalso()
        lateinit var c: ControladorActualizacion
        c = crear(sistema) { _, progreso, comprobar ->
            progreso(0); vistos += c.estado.value
            progreso(42); vistos += c.estado.value
            comprobar(); vistos += c.estado.value
            puerta.await()
            ResultadoDescarga.Listo(File("x"))
        }

        c.iniciar(apk)
        advanceUntilIdle()
        assertEquals(listOf(EstadoActualizacion.Descargando(0), EstadoActualizacion.Descargando(42), EstadoActualizacion.Comprobando), vistos)

        puerta.complete(Unit)
        advanceUntilIdle()
        assertEquals(EstadoActualizacion.Instalando, c.estado.value)
        assertEquals(1, sistema.instalaciones)
    }

    @Test
    fun unaSegundaPulsacionMientrasTrabajaNoLanzaOtraDescarga() = runTest {
        var llamadas = 0
        val puerta = CompletableDeferred<Unit>()
        val c = crear(SistemaFalso()) { _, _, _ -> llamadas++; puerta.await(); ResultadoDescarga.Fallo(MotivoFallo.Otro) }

        c.iniciar(apk); advanceUntilIdle()
        c.iniciar(apk); advanceUntilIdle()
        puerta.complete(Unit); advanceUntilIdle()

        assertEquals(1, llamadas)
    }

    @Test
    fun sinPermisoNoDescargaYPideElPermisoAntes() = runTest {
        var llamadas = 0
        val sistema = SistemaFalso(permiso = false, apertura = AperturaPermiso.AjustesDeSeguridad)
        val c = crear(sistema) { _, _, _ -> llamadas++; ResultadoDescarga.Listo(File("x")) }

        c.iniciar(apk); advanceUntilIdle()

        assertEquals(0, llamadas)
        assertEquals(1, sistema.peticionesPermiso)
        assertEquals(EstadoActualizacion.NecesitaPermiso(mostrarRuta = false), c.estado.value)
    }

    @Test
    fun sinPantallaDePermisoMuestraLaRuta() = runTest {
        val sistema = SistemaFalso(permiso = false, apertura = AperturaPermiso.Ninguna)
        val c = crear(sistema) { _, _, _ -> ResultadoDescarga.Listo(File("x")) }

        c.iniciar(apk)

        assertEquals(EstadoActualizacion.NecesitaPermiso(mostrarRuta = true), c.estado.value)
    }

    @Test
    fun alVolverConElPermisoElMismoBotonContinua() = runTest {
        val sistema = SistemaFalso(permiso = false)
        val c = crear(sistema) { _, _, _ -> ResultadoDescarga.Listo(File("x")) }
        c.iniciar(apk)

        sistema.permiso = true
        c.iniciar(apk); advanceUntilIdle()

        assertEquals(EstadoActualizacion.Instalando, c.estado.value)
        assertEquals(1, sistema.instalaciones)
    }

    @Test
    fun unFalloDeDescargaSeMuestraYPermiteReintentar() = runTest {
        var respuesta: ResultadoDescarga = ResultadoDescarga.Fallo(MotivoFallo.SinConexion)
        val c = crear(SistemaFalso()) { _, _, _ -> respuesta }

        c.iniciar(apk); advanceUntilIdle()
        assertEquals(EstadoActualizacion.Fallo(MotivoFallo.SinConexion), c.estado.value)

        respuesta = ResultadoDescarga.Listo(File("x"))
        c.iniciar(apk); advanceUntilIdle()
        assertEquals(EstadoActualizacion.Instalando, c.estado.value)
    }

    @Test
    fun losEstadosDelSistemaLlegaranALaPantalla() = runTest {
        val c = crear(SistemaFalso()) { _, _, _ -> ResultadoDescarga.Listo(File("x")) }
        c.iniciar(apk); advanceUntilIdle()

        c.alEstadoDelSistema(EstadoDelSistema.PideConfirmacion)
        assertEquals(EstadoActualizacion.EsperandoConfirmacion, c.estado.value)

        c.alEstadoDelSistema(EstadoDelSistema.Fallo(MotivoFallo.FirmaDistinta))
        assertEquals(EstadoActualizacion.Fallo(MotivoFallo.FirmaDistinta), c.estado.value)

        c.alEstadoDelSistema(EstadoDelSistema.Exito)
        assertEquals(EstadoActualizacion.Inactivo, c.estado.value)
    }

    @Test
    fun esperandoConfirmacionNoEstaOcupadoYPermiteVolverAPulsar() = runTest {
        val sistema = SistemaFalso()
        val c = crear(sistema) { _, _, _ -> ResultadoDescarga.Listo(File("x")) }
        c.iniciar(apk); advanceUntilIdle()
        c.alEstadoDelSistema(EstadoDelSistema.PideConfirmacion)

        assertFalse(c.estado.value.ocupado)

        c.iniciar(apk); advanceUntilIdle()
        assertEquals(EstadoActualizacion.Instalando, c.estado.value)
        assertEquals(2, sistema.instalaciones)
    }

    @Test
    fun trasLaConfirmacionExitoYCanceladaDanElEstadoDeSiempre() = runTest {
        val c = crear(SistemaFalso()) { _, _, _ -> ResultadoDescarga.Listo(File("x")) }
        c.iniciar(apk); advanceUntilIdle()

        c.alEstadoDelSistema(EstadoDelSistema.PideConfirmacion)
        c.alEstadoDelSistema(EstadoDelSistema.Exito)
        assertEquals(EstadoActualizacion.Inactivo, c.estado.value)

        c.alEstadoDelSistema(EstadoDelSistema.PideConfirmacion)
        c.alEstadoDelSistema(EstadoDelSistema.Fallo(MotivoFallo.Cancelada))
        assertEquals(EstadoActualizacion.Fallo(MotivoFallo.Cancelada), c.estado.value)
    }

    @Test
    fun alVolverConElPermisoRecienDadoDescargaUnaSolaVez() = runTest {
        var llamadas = 0
        val sistema = SistemaFalso(permiso = false)
        val c = crear(sistema) { _, _, _ -> llamadas++; ResultadoDescarga.Listo(File("x")) }
        c.iniciar(apk)

        sistema.permiso = true
        c.alVolver(); c.alVolver(); advanceUntilIdle()

        assertEquals(1, llamadas)
        assertEquals(1, sistema.instalaciones)
        assertEquals(1, sistema.peticionesPermiso)
    }

    @Test
    fun alVolverSinPermisoNoDescargaNiVuelveAPedirlo() = runTest {
        var llamadas = 0
        val sistema = SistemaFalso(permiso = false)
        val c = crear(sistema) { _, _, _ -> llamadas++; ResultadoDescarga.Listo(File("x")) }
        c.iniciar(apk)

        c.alVolver(); advanceUntilIdle()

        assertEquals(0, llamadas)
        assertEquals(1, sistema.peticionesPermiso)
        assertEquals(EstadoActualizacion.NecesitaPermiso(mostrarRuta = false), c.estado.value)
    }

    @Test
    fun alVolverEnInactivoDescargandoOFalloNoHaceNada() = runTest {
        var llamadas = 0
        val puerta = CompletableDeferred<Unit>()
        val c = crear(SistemaFalso()) { _, _, _ -> llamadas++; puerta.await(); ResultadoDescarga.Fallo(MotivoFallo.SinConexion) }

        c.alVolver(); advanceUntilIdle()
        assertEquals(EstadoActualizacion.Inactivo, c.estado.value)

        c.iniciar(apk); advanceUntilIdle()
        c.alVolver(); advanceUntilIdle()
        assertEquals(1, llamadas)

        puerta.complete(Unit); advanceUntilIdle()
        c.alVolver(); advanceUntilIdle()
        assertEquals(1, llamadas)
        assertEquals(EstadoActualizacion.Fallo(MotivoFallo.SinConexion), c.estado.value)
    }

    @Test
    fun siElSistemaFallaAlEntregarElApkSeMuestraError() = runTest {
        val sistema = object : InstaladorSistema {
            override fun tienePermiso() = true
            override fun pedirPermiso() = AperturaPermiso.Ninguna
            override fun instalar(archivo: File) = throw IllegalStateException("x")
        }
        val c2 = ControladorActualizacion(this, { _, _, _ -> ResultadoDescarga.Listo(File("x")) }, sistema, StandardTestDispatcher(testScheduler))

        c2.iniciar(apk); advanceUntilIdle()

        assertEquals(EstadoActualizacion.Fallo(MotivoFallo.Otro), c2.estado.value)
    }
}
