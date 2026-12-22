package dev.purpura.tv.datos.actualizacion

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.app.PendingIntent
import java.io.File
import java.io.IOException

/** Instala con `PackageInstaller`: sin `FileProvider` ni `ACTION_INSTALL_PACKAGE`. */
class InstaladorApk(context: Context) : InstaladorSistema {
    private val contexto = context.applicationContext

    override fun tienePermiso(): Boolean = contexto.packageManager.canRequestPackageInstalls()

    override fun pedirPermiso(): AperturaPermiso {
        val propia = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${contexto.packageName}"))
        if (abrir(propia)) return AperturaPermiso.AjustesDeLaApp
        if (abrir(Intent(Settings.ACTION_SECURITY_SETTINGS))) return AperturaPermiso.AjustesDeSeguridad
        return AperturaPermiso.Ninguna
    }

    private fun abrir(intent: Intent): Boolean = try {
        contexto.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    override fun instalar(archivo: File) {
        val instalador = contexto.packageManager.packageInstaller
        val parametros = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(contexto.packageName)
            setSize(archivo.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = instalador.createSession(parametros)
        try {
            instalador.openSession(id).use { sesion ->
                archivo.inputStream().use { entrada ->
                    sesion.openWrite(NOMBRE_EN_SESION, 0, archivo.length()).use { salida ->
                        entrada.copyTo(salida)
                        sesion.fsync(salida)
                    }
                }
                sesion.commit(intentDeResultado(id).intentSender)
            }
        } catch (e: IOException) {
            instalador.abandonSession(id)
            throw e
        } catch (e: RuntimeException) {
            instalador.abandonSession(id)
            throw e
        }
    }

    // Explícito y mutable: el sistema le añade el estado y la confirmación.
    private fun intentDeResultado(id: Int): PendingIntent = PendingIntent.getBroadcast(
        contexto,
        id,
        Intent(contexto, ReceptorInstalacion::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )

    private companion object {
        const val NOMBRE_EN_SESION = "purpura-tv.apk"
    }
}

/** Lee paquete y versión de un APK con `getPackageArchiveInfo`. */
class InspectorApkAndroid(context: Context) : InspectorApk {
    private val gestor = context.applicationContext.packageManager

    @Suppress("DEPRECATION")
    override fun leer(archivo: File): InfoApk? {
        val info = gestor.getPackageArchiveInfo(archivo.absolutePath, 0) ?: return null
        val codigo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        return InfoApk(paquete = info.packageName, versionCode = codigo)
    }
}
