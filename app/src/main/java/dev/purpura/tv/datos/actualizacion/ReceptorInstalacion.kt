package dev.purpura.tv.datos.actualizacion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import dev.purpura.tv.PurpuraApp

/** Recibe el estado de la instalación; no está exportado, solo lo llama el sistema con nuestro `PendingIntent`. */
class ReceptorInstalacion : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val controlador = (context.applicationContext as? PurpuraApp)?.controladorActualizacion ?: return
        val estado = traducirEstadoInstalacion(
            intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE),
        )
        if (estado == EstadoDelSistema.PideConfirmacion) {
            confirmacionDe(intent)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        controlador.alEstadoDelSistema(estado)
    }

    @Suppress("DEPRECATION")
    private fun confirmacionDe(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
}
