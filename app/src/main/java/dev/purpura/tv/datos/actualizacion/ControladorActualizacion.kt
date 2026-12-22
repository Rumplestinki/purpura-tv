package dev.purpura.tv.datos.actualizacion

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Lleva la descarga y la instalación; vive en la aplicación, así que salir de Ajustes
 * no la cancela y al volver se ve por dónde va.
 */
class ControladorActualizacion(
    private val alcance: CoroutineScope,
    private val fuente: FuenteApk,
    private val sistema: InstaladorSistema,
    private val dispatcherIo: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _estado = MutableStateFlow<EstadoActualizacion>(EstadoActualizacion.Inactivo)
    val estado: StateFlow<EstadoActualizacion> = _estado.asStateFlow()

    @Volatile
    private var apkPedido: ApkPublicado? = null

    /** Pulsar «Actualizar»; no hace nada si ya está trabajando. */
    fun iniciar(apk: ApkPublicado) {
        if (!reservar()) return
        apkPedido = apk
        // El permiso se comprueba antes de bajar nada.
        if (!sistema.tienePermiso()) {
            val abierta = sistema.pedirPermiso()
            _estado.value = EstadoActualizacion.NecesitaPermiso(mostrarRuta = abierta == AperturaPermiso.Ninguna)
            return
        }
        alcance.launch { ejecutar(apk) }
    }

    /**
     * Al volver de la pantalla del permiso: sigue sola si el permiso ya está dado.
     * Sin permiso, o en cualquier otro estado, no hace nada (y no vuelve a abrir la pantalla).
     */
    fun alVolver() {
        val apk = apkPedido ?: return
        if (_estado.value is EstadoActualizacion.NecesitaPermiso && sistema.tienePermiso()) iniciar(apk)
    }

    /** Resultado que entrega `PackageInstaller` al receptor. */
    fun alEstadoDelSistema(estado: EstadoDelSistema) {
        when (estado) {
            EstadoDelSistema.PideConfirmacion -> _estado.value = EstadoActualizacion.EsperandoConfirmacion
            EstadoDelSistema.Exito -> _estado.value = EstadoActualizacion.Inactivo
            is EstadoDelSistema.Fallo -> _estado.value = EstadoActualizacion.Fallo(estado.motivo)
        }
    }

    @Synchronized
    private fun reservar(): Boolean {
        if (_estado.value.ocupado) return false
        _estado.value = EstadoActualizacion.Descargando(0)
        return true
    }

    private suspend fun ejecutar(apk: ApkPublicado) {
        val resultado = try {
            fuente.obtener(
                apk = apk,
                alProgresar = { _estado.value = EstadoActualizacion.Descargando(it) },
                alComprobar = { _estado.value = EstadoActualizacion.Comprobando },
            )
        } catch (e: CancellationException) {
            _estado.value = EstadoActualizacion.Inactivo
            throw e
        }
        when (resultado) {
            is ResultadoDescarga.Fallo -> _estado.value = EstadoActualizacion.Fallo(resultado.motivo)
            is ResultadoDescarga.Listo -> entregar(resultado)
        }
    }

    private suspend fun entregar(listo: ResultadoDescarga.Listo) {
        _estado.value = EstadoActualizacion.Instalando
        try {
            withContext(dispatcherIo) { sistema.instalar(listo.archivo) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            _estado.value = EstadoActualizacion.Fallo(MotivoFallo.Otro)
        } catch (_: RuntimeException) {
            _estado.value = EstadoActualizacion.Fallo(MotivoFallo.Otro)
        }
    }
}
