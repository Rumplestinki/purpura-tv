package dev.purpura.tv.datos.avisos

import dev.purpura.tv.datos.auth.EstadoSesion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class VigilanteDirectos(
    private val estadoSesion: StateFlow<EstadoSesion>,
    private val ultimosSeguidos: StateFlow<InstantaneaSeguidos?>,
    private val refrescarSeguidos: suspend () -> Unit,
    private val activado: () -> Boolean,
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
    private val alcance: CoroutineScope,
    private val detector: DetectorDirectosNuevos = DetectorDirectosNuevos(),
    private val intervaloMs: Long = INTERVALO_REFRESCO_MS,
) {
    private val _avisos = MutableSharedFlow<AvisoDirecto>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val avisos: SharedFlow<AvisoDirecto> = _avisos.asSharedFlow()

    private var trabajoPrimerPlano: Job? = null
    private var ultimaInstantaneaProcesada: InstantaneaSeguidos? = null
    private var ultimoIntentoUserId: String? = null
    private var ultimoIntentoMs: Long? = null

    fun alPasarAPrimerPlano() {
        if (trabajoPrimerPlano?.isActive == true) return
        trabajoPrimerPlano = alcance.launch {
            estadoSesion
                .map { it as? EstadoSesion.Conectado }
                .distinctUntilChanged()
                .collectLatest { sesionConectada ->
                    if (sesionConectada == null) return@collectLatest
                    vigilarSesion(sesionConectada)
                }
        }
    }

    fun alPasarASegundoPlano() {
        trabajoPrimerPlano?.cancel()
        trabajoPrimerPlano = null
    }

    private suspend fun vigilarSesion(sesion: EstadoSesion.Conectado) = coroutineScope {
        if (ultimoIntentoUserId != sesion.userId) {
            ultimoIntentoUserId = sesion.userId
            ultimoIntentoMs = null
        }

        launch {
            ultimosSeguidos.collect { instantanea ->
                if (instantanea == null || instantanea.userId != sesion.userId) return@collect
                if (instantanea === ultimaInstantaneaProcesada) return@collect
                ultimaInstantaneaProcesada = instantanea

                if (!activado()) {
                    detector.reiniciar()
                    return@collect
                }

                detector.procesar(instantanea)?.let { aviso ->
                    _avisos.tryEmit(aviso)
                }
            }
        }

        launch {
            while (isActive) {
                if (!activado()) {
                    detector.reiniciar()
                    delay(intervaloMs)
                    continue
                }

                val ahora = ahoraMs()
                val instantaneaActual = ultimosSeguidos.value?.takeIf { it.userId == sesion.userId }
                val ultimaReferencia = listOfNotNull(
                    instantaneaActual?.tomadaEnMs,
                    ultimoIntentoMs,
                ).maxOrNull()

                if (ultimaReferencia != null) {
                    val transcurrido = (ahora - ultimaReferencia).coerceAtLeast(0L)
                    if (transcurrido < intervaloMs) {
                        delay(intervaloMs - transcurrido)
                        continue
                    }
                }

                ultimoIntentoMs = ahoraMs()
                try {
                    refrescarSeguidos()
                } catch (cancelacion: CancellationException) {
                    throw cancelacion
                } catch (_: Throwable) {
                    // Un fallo de red no detiene la vigilancia; se reintenta en el siguiente turno.
                }
                ultimoIntentoMs = ahoraMs()
            }
        }
    }

    companion object {
        const val INTERVALO_REFRESCO_MS: Long = 2L * 60L * 1000L
    }
}
