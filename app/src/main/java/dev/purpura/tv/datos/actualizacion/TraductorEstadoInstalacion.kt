package dev.purpura.tv.datos.actualizacion

import android.content.pm.PackageInstaller

/** Qué hacer con un estado que `PackageInstaller` entrega al receptor. */
sealed interface EstadoDelSistema {
    data object PideConfirmacion : EstadoDelSistema
    data object Exito : EstadoDelSistema
    data class Fallo(val motivo: MotivoFallo) : EstadoDelSistema
}

fun traducirEstadoInstalacion(status: Int): EstadoDelSistema = when (status) {
    PackageInstaller.STATUS_PENDING_USER_ACTION -> EstadoDelSistema.PideConfirmacion
    PackageInstaller.STATUS_SUCCESS -> EstadoDelSistema.Exito
    PackageInstaller.STATUS_FAILURE_ABORTED -> EstadoDelSistema.Fallo(MotivoFallo.Cancelada)
    PackageInstaller.STATUS_FAILURE_STORAGE -> EstadoDelSistema.Fallo(MotivoFallo.SinEspacio)
    PackageInstaller.STATUS_FAILURE_CONFLICT,
    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
    -> EstadoDelSistema.Fallo(MotivoFallo.FirmaDistinta)
    else -> EstadoDelSistema.Fallo(MotivoFallo.Otro)
}
