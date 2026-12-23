package dev.purpura.tv.player.mosaico

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.Player
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Baja la calidad cuando el aparato o la red no pueden: tirones, buffering largo y fallos del
 * decodificador. También quita solo el aviso que se muestra al bajarla.
 */
class DegradacionMosaico(
    private val scope: CoroutineScope,
    private val gestor: () -> GestorMosaico,
    private val players: PlayersMosaico,
    private val detectorTirones: DetectorTirones,
    private val estabilidad: EstabilidadMosaico,
    private val preferencias: PreferenciasMosaico,
    private val alCambiarReproduccion: () -> Unit,
) {
    private var trabajoAviso: Job? = null

    fun alPerderCuadros(login: String, cuadros: Int, elapsedMs: Long, fps: Float?) {
        val resultado = detectorTirones.registrarCuadrosPerdidos(
            login = login,
            cuadrosPerdidos = cuadros,
            elapsedMs = elapsedMs,
            fps = fps,
            ahoraMs = SystemClock.elapsedRealtime(),
        )
        when (resultado) {
            ResultadoDetectorTirones.IgnoradoEnGracia -> {
                Log.d(
                    TAG_TIRONES,
                    "Ignorados $cuadros cuadros en $login (gracia/calma, elapsed=${elapsedMs}ms)",
                )
            }

            is ResultadoDetectorTirones.Acumulado -> {
                val porcentaje = (resultado.proporcionPerdida * 100f).roundToInt()
                Log.d(
                    TAG_TIRONES,
                    "Cuadros perdidos $login: +$cuadros " +
                        "(ventana=${resultado.cuadrosEnVentana}/${resultado.cuadrosEsperados.roundToInt()}, " +
                        "$porcentaje%, malas=${resultado.ventanasMalasConsecutivas})",
                )
            }

            is ResultadoDetectorTirones.Degradar -> {
                val porcentaje = (resultado.proporcionPerdida * 100f).roundToInt()
                Log.i(
                    TAG_TIRONES,
                    "Tirones sostenidos en $login " +
                        "(${resultado.cuadrosEnVentana}/${resultado.cuadrosEsperados.roundToInt()}, " +
                        "$porcentaje%); degradando secundario de mayor resolución",
                )
                degradarPorTirones()
            }
        }
    }

    fun degradarSecundario(login: String, causa: CausaDegradacion) {
        players.cancelarTemporizadorBuffering(login)
        val cantidadAntes = gestor().estado.value.todosLosRecuadros.size
        val alturaActual = players.alturaActualVideo(login)
        val resultado = gestor().manejarFalloSecundario(login, alturaActual, causa = causa)
        aplicarResultado(resultado, cantidadAntes, causa)
    }

    private fun degradarPorTirones() {
        val cantidadAntes = gestor().estado.value.todosLosRecuadros.size
        val resultado = gestor().degradarPorTirones(players.alturasActualesPorLogin())
        Log.i(TAG_TIRONES, "Acción de degradación por tirones: $resultado")
        aplicarResultado(resultado, cantidadAntes, CausaDegradacion.Tirones)
    }

    /**
     * El dispositivo no pudo con el video del principal: baja un escalón a los secundarios y lo
     * prepara otra vez, una sola vez. Si vuelve a fallar queda en error, sin quitar a nadie.
     */
    fun manejarFalloDecodificadorPrincipal(login: String) {
        val url = players.gastarReintentoDecodificador(login)
        if (url == null) {
            gestor().actualizarEstadoRecuadro(login, EstadoRecuadro.Error)
            alCambiarReproduccion()
            estabilidad.evaluar()
            return
        }
        gestor().actualizarEstadoRecuadro(login, EstadoRecuadro.Cargando)
        val bajados = gestor().bajarSecundariosUnEscalon(players.alturasActualesPorLogin())
        bajados.forEach(players::aplicarCalidad)
        detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
        if (bajados.isNotEmpty()) programarOcultadoAviso()
        estabilidad.reiniciar()

        // Los secundarios acaban primero lo que tenían en el búfer con la calidad anterior.
        val esperaMs = if (bajados.isEmpty()) {
            ESPERA_REINTENTO_DECODIFICADOR_MS
        } else {
            MosaicoActivity.BUFFER_MAX_MS.toLong()
        }
        players.prepararTrasEspera(login, url, esperaMs)
    }

    private fun aplicarResultado(
        resultado: ResultadoDegradacion,
        cantidadAntes: Int,
        causa: CausaDegradacion,
    ) {
        when (resultado) {
            ResultadoDegradacion.Ignorado -> Unit
            is ResultadoDegradacion.CalidadReducida -> aplicarCalidadReducida(resultado, causa)

            is ResultadoDegradacion.SinMasEscalones -> {
                Log.i(
                    PlayersMosaico.TAG_RED,
                    "Sin red suficiente en ${resultado.login}; reintentando sin quitarlo",
                )
                players.pararYReintentarPorRed(resultado.login)
            }

            is ResultadoDegradacion.Quitado -> aplicarQuitado(resultado, cantidadAntes, causa)
        }
    }

    private fun aplicarCalidadReducida(
        resultado: ResultadoDegradacion.CalidadReducida,
        causa: CausaDegradacion,
    ) {
        val desdeTirones = causa == CausaDegradacion.Tirones
        val player = players.playersPorLogin[resultado.login] ?: return
        players.aplicarCalidad(resultado.login)
        if (!desdeTirones) {
            detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
        }
        players.prepararSiEstaParado(resultado.login)
        if (player.playbackState == Player.STATE_BUFFERING || !desdeTirones) {
            players.iniciarTemporizadorBuffering(resultado.login)
        }
        if (resultado.aviso != null) {
            programarOcultadoAviso()
        }
        estabilidad.reiniciar()
    }

    private fun aplicarQuitado(
        resultado: ResultadoDegradacion.Quitado,
        cantidadAntes: Int,
        causa: CausaDegradacion,
    ) {
        if (debeAprenderLimitePorFallo(causa)) {
            val nuevoMax = preferencias.registrarFalloConDirectos(cantidadAntes)
            Log.i(
                CapacidadDispositivo.TAG,
                "Directo quitado por $causa con $cantidadAntes activos; maxEstable aprendido=$nuevoMax",
            )
        } else {
            Log.i(
                CapacidadDispositivo.TAG,
                "Directo quitado por $causa con $cantidadAntes activos; no se guarda maxEstable",
            )
        }
        players.liberar(resultado.login)
        // Si el quitado tenía el sonido, el gestor ya se lo pasó al principal.
        players.sincronizarVolumenes()
        detectorTirones.eliminarPlayer(resultado.login)
        if (causa != CausaDegradacion.Tirones) {
            detectorTirones.registrarCambioCalidad(SystemClock.elapsedRealtime())
        }
        programarOcultadoAviso()
        alCambiarReproduccion()
        estabilidad.reiniciar()
    }

    private fun programarOcultadoAviso() {
        trabajoAviso?.cancel()
        trabajoAviso = scope.launch {
            delay(DURACION_AVISO_DEGRADACION_MS)
            gestor().limpiarAvisoDegradacion()
        }
    }

    fun quitarAviso() {
        trabajoAviso?.cancel()
        trabajoAviso = null
        // Sin ese trabajo nadie quitaría el aviso al volver.
        gestor().limpiarAvisoDegradacion()
    }

    private companion object {
        const val TAG_TIRONES = "MosaicoTirones"
        const val DURACION_AVISO_DEGRADACION_MS = 5_000L
        const val ESPERA_REINTENTO_DECODIFICADOR_MS = 1_000L
    }
}
