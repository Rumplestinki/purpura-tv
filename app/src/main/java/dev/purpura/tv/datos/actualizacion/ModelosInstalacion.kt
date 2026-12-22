package dev.purpura.tv.datos.actualizacion

import java.io.File

/** Por qué no se pudo descargar o instalar; la pantalla lo traduce a una frase. */
enum class MotivoFallo { SinConexion, Danado, SinEspacio, Cancelada, FirmaDistinta, Otro }

sealed interface ResultadoDescarga {
    data class Listo(val archivo: File) : ResultadoDescarga
    data class Fallo(val motivo: MotivoFallo) : ResultadoDescarga
}

/** Lo que importa de un APK leído del disco. */
data class InfoApk(val paquete: String, val versionCode: Long)

/** Lee el manifiesto de un APK; `null` si no se puede leer. */
fun interface InspectorApk {
    fun leer(archivo: File): InfoApk?
}

/** Descarga y comprueba un APK; la implementación real es [DescargadorApk]. */
fun interface FuenteApk {
    suspend fun obtener(
        apk: ApkPublicado,
        alProgresar: (Int) -> Unit,
        alComprobar: () -> Unit,
    ): ResultadoDescarga
}

/** Qué pantalla se abrió para dar el permiso de instalar. */
enum class AperturaPermiso { AjustesDeLaApp, AjustesDeSeguridad, Ninguna }

/** Lo que la instalación necesita del sistema. */
interface InstaladorSistema {
    fun tienePermiso(): Boolean
    fun pedirPermiso(): AperturaPermiso

    /** Entrega el APK al sistema; el resultado llega después por [ControladorActualizacion.alEstadoDelSistema]. */
    fun instalar(archivo: File)
}

/** Estado de «Actualizar», vivo fuera de la pantalla. */
sealed interface EstadoActualizacion {
    data object Inactivo : EstadoActualizacion
    data class NecesitaPermiso(val mostrarRuta: Boolean) : EstadoActualizacion
    data class Descargando(val porcentaje: Int) : EstadoActualizacion
    data object Comprobando : EstadoActualizacion
    data object Instalando : EstadoActualizacion

    /** Android pidió confirmar en su ventana; si se cerró, se puede volver a pulsar «Actualizar». */
    data object EsperandoConfirmacion : EstadoActualizacion
    data class Fallo(val motivo: MotivoFallo) : EstadoActualizacion

    val ocupado: Boolean
        get() = this is Descargando || this == Comprobando || this == Instalando
}
