package dev.purpura.tv.datos.actualizacion

import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Test

class TraductorEstadoInstalacionTest {

    private fun fallo(motivo: MotivoFallo) = EstadoDelSistema.Fallo(motivo)

    @Test
    fun traduceCadaEstadoDelSistema() {
        assertEquals(EstadoDelSistema.PideConfirmacion, traducirEstadoInstalacion(PackageInstaller.STATUS_PENDING_USER_ACTION))
        assertEquals(EstadoDelSistema.Exito, traducirEstadoInstalacion(PackageInstaller.STATUS_SUCCESS))
        assertEquals(fallo(MotivoFallo.Cancelada), traducirEstadoInstalacion(PackageInstaller.STATUS_FAILURE_ABORTED))
        assertEquals(fallo(MotivoFallo.SinEspacio), traducirEstadoInstalacion(PackageInstaller.STATUS_FAILURE_STORAGE))
        assertEquals(fallo(MotivoFallo.FirmaDistinta), traducirEstadoInstalacion(PackageInstaller.STATUS_FAILURE_CONFLICT))
        assertEquals(fallo(MotivoFallo.FirmaDistinta), traducirEstadoInstalacion(PackageInstaller.STATUS_FAILURE_INCOMPATIBLE))
        assertEquals(fallo(MotivoFallo.Otro), traducirEstadoInstalacion(PackageInstaller.STATUS_FAILURE))
        assertEquals(fallo(MotivoFallo.Otro), traducirEstadoInstalacion(PackageInstaller.STATUS_FAILURE_BLOCKED))
        assertEquals(fallo(MotivoFallo.Otro), traducirEstadoInstalacion(PackageInstaller.STATUS_FAILURE_INVALID))
        assertEquals(fallo(MotivoFallo.Otro), traducirEstadoInstalacion(999))
    }
}
