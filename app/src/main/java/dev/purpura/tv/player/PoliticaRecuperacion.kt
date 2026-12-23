package dev.purpura.tv.player

import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResultadoStream
import dev.purpura.tv.player.stream.StreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Código de Media3 `PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW`. */
const val CODIGO_ERROR_ATRASADO_DIRECTO: Int = 1002

/** Código de Media3 `PlaybackException.ERROR_CODE_TIMEOUT`. */
const val CODIGO_ERROR_TIEMPO_AGOTADO: Int = 1003

/** Rango de Media3 para errores de red / entrada-salida (`ERROR_CODE_IO_*`). */
val RANGO_ERROR_RED: IntRange = 2000..2999

/** Códigos HTTP que suelen indicar URL firmada caducada o revocada. */
val CODIGOS_HTTP_URL_CADUCADA: Set<Int> = setOf(403, 404, 410)

/** Esperas progresivas ante fallos de red antes de rendirse (14 intentos, 308 s en total). */
val RETRASOS_RECUPERACION_RED_MS: List<Long> = listOf(
    1_000L,
    2_000L,
    5_000L,
    10_000L,
    20_000L,
    30_000L,
    30_000L,
    30_000L,
    30_000L,
    30_000L,
    30_000L,
    30_000L,
    30_000L,
    30_000L,
)

/** Esperas al pedir la URL por primera vez (28 s en total). */
val RETRASOS_PRIMERA_PETICION_MS: List<Long> = listOf(1_000L, 2_000L, 5_000L, 10_000L, 10_000L)

/** Desde que se abre, no se empieza otra espera que pase de aquí: entonces se muestra el error. */
const val TOPE_PRIMERA_PETICION_MS: Long = 30_000L

/**
 * Esperas al terminar un directo. La primera pregunta es inmediata; las demás solo hacen falta si
 * Twitch sigue dando un rato la lista ya cerrada.
 */
val RETRASOS_FIN_DIRECTO_MS: List<Long> = listOf(0L, 5_000L, 10_000L, 20_000L, 30_000L)

/** Tiempo seguido reproduciendo necesario para poner a cero los contadores. */
const val TIEMPO_ESTABILIDAD_RECUPERACION_MS: Long = 30_000L

/** Máximo de saltos inmediatos por atraso en directo antes de tratarlo como fallo de red. */
const val MAX_ATRASOS_DIRECTO_INMEDIATOS: Int = 3

/** Paradas por falta de datos en [VENTANA_PARADAS_MS] que devuelven un directo al retraso normal. */
const val PARADAS_PARA_RETRASO_NORMAL: Int = 2

const val VENTANA_PARADAS_MS: Long = 60_000L

enum class TipoOrigenRecuperacion {
    DIRECTO,
    VOD,
    CLIP,
}

fun OrigenStream.aTipoRecuperacion(): TipoOrigenRecuperacion = when (this) {
    is OrigenStream.Directo -> TipoOrigenRecuperacion.DIRECTO
    is OrigenStream.Vod -> TipoOrigenRecuperacion.VOD
    is OrigenStream.Clip -> TipoOrigenRecuperacion.CLIP
}

/**
 * Primera petición de la URL. Al encender la tele el wifi puede tardar unos segundos en volver, así
 * que un fallo de red se reintenta antes de rendirse; los demás resultados se devuelven tal cual.
 * Se cancela con la corrutina que la llama.
 */
suspend fun StreamResolver.resolverConReintentos(
    origen: OrigenStream,
    ahoraMs: () -> Long,
): ResultadoStream {
    val inicioMs = ahoraMs()
    for (esperaMs in RETRASOS_PRIMERA_PETICION_MS) {
        val resultado = resolver(origen)
        val reintentable = resultado is ResultadoStream.Error && resultado.esDeRed
        if (!reintentable || ahoraMs() - inicioMs + esperaMs > TOPE_PRIMERA_PETICION_MS) return resultado
        delay(esperaMs)
    }
    return resolver(origen)
}

sealed interface AccionRecuperacion {
    /** Reintentar con la misma URL (inmediato o tras espera). */
    data class MismaUrl(
        val esperaMs: Long,
        val volverAlDirecto: Boolean,
    ) : AccionRecuperacion

    /** Volver a pedir la URL al resolvedor tras la espera indicada. */
    data class NuevaUrl(
        val esperaMs: Long,
    ) : AccionRecuperacion

    /** Fallo no recuperable o intentos agotados: pasar a pantalla de error. */
    data object Error : AccionRecuperacion
}

sealed interface ResultadoTerminalRecuperacion {
    data object Desconectado : ResultadoTerminalRecuperacion
    data object Restringido : ResultadoTerminalRecuperacion
    data object NoEncontrado : ResultadoTerminalRecuperacion
    data object Error : ResultadoTerminalRecuperacion
}

/**
 * Política pura de recuperación del reproductor ante atrasos en directo y baches de red.
 *
 * No depende de Android ni de Media3 para poder probarse con reloj virtual sin esperas reales.
 */
class PoliticaRecuperacion(
    private val retrasosRedMs: List<Long> = RETRASOS_RECUPERACION_RED_MS,
    private val tiempoEstabilidadMs: Long = TIEMPO_ESTABILIDAD_RECUPERACION_MS,
    private val maxAtrasosInmediatos: Int = MAX_ATRASOS_DIRECTO_INMEDIATOS,
    private val ahoraMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    var intentosRed: Int = 0
        private set

    var atrasosDirecto: Int = 0
        private set

    private var finesDirecto: Int = 0

    private var inicioReproduccionEstableMs: Long? = null

    /** Van aparte de los contadores de red: 30 s estables no las borran. */
    private var paradasMs: List<Long> = emptyList()

    fun alCambiarReproduciendo(reproduciendo: Boolean) {
        if (reproduciendo) {
            if (inicioReproduccionEstableMs == null) {
                inicioReproduccionEstableMs = ahoraMs()
            }
        } else {
            actualizarEstabilidad()
            inicioReproduccionEstableMs = null
        }
    }

    /** Reinicia los contadores si ya transcurrió el tiempo continuo de reproducción. */
    fun actualizarEstabilidad(): Boolean {
        val inicio = inicioReproduccionEstableMs ?: return false
        if (ahoraMs() - inicio >= tiempoEstabilidadMs) {
            reiniciar()
            return true
        }
        return false
    }

    fun decidirAnteError(
        codigoError: Int,
        codigoHttp: Int?,
        tipoOrigen: TipoOrigenRecuperacion,
    ): AccionRecuperacion {
        actualizarEstabilidad()
        inicioReproduccionEstableMs = null
        return when (codigoError) {
            CODIGO_ERROR_ATRASADO_DIRECTO -> {
                if (atrasosDirecto < maxAtrasosInmediatos) {
                    atrasosDirecto += 1
                    AccionRecuperacion.MismaUrl(
                        esperaMs = 0L,
                        volverAlDirecto = true,
                    )
                } else {
                    siguienteAccionRed(codigoHttp = codigoHttp, tipoOrigen = tipoOrigen)
                }
            }

            in RANGO_ERROR_RED,
            CODIGO_ERROR_TIEMPO_AGOTADO,
            -> siguienteAccionRed(codigoHttp = codigoHttp, tipoOrigen = tipoOrigen)

            else -> AccionRecuperacion.Error
        }
    }

    fun siguienteAccionRed(
        codigoHttp: Int?,
        tipoOrigen: TipoOrigenRecuperacion,
    ): AccionRecuperacion {
        val indice = intentosRed
        if (indice >= retrasosRedMs.size) {
            return AccionRecuperacion.Error
        }
        val esperaMs = retrasosRedMs[indice]
        intentosRed = indice + 1

        if (tipoOrigen == TipoOrigenRecuperacion.CLIP) {
            return AccionRecuperacion.MismaUrl(
                esperaMs = esperaMs,
                volverAlDirecto = false,
            )
        }

        val pedirNuevaUrl = intentosRed >= 2 ||
            (codigoHttp != null && codigoHttp in CODIGOS_HTTP_URL_CADUCADA)
        return if (pedirNuevaUrl) {
            AccionRecuperacion.NuevaUrl(esperaMs = esperaMs)
        } else {
            AccionRecuperacion.MismaUrl(
                esperaMs = esperaMs,
                volverAlDirecto = tipoOrigen == TipoOrigenRecuperacion.DIRECTO,
            )
        }
    }

    /** Qué hacer cuando el directo termina, o `null` si ya se da por apagado. */
    fun siguienteAccionFinDirecto(): AccionRecuperacion.NuevaUrl? {
        actualizarEstabilidad()
        inicioReproduccionEstableMs = null
        val esperaMs = RETRASOS_FIN_DIRECTO_MS.getOrNull(finesDirecto) ?: return null
        finesDirecto += 1
        return AccionRecuperacion.NuevaUrl(esperaMs = esperaMs)
    }

    /** Apunta una parada por falta de datos; `true` si el directo debe volver al retraso normal. */
    fun registrarParada(): Boolean {
        val ahora = ahoraMs()
        paradasMs = paradasMs.filter { ahora - it <= VENTANA_PARADAS_MS } + ahora
        return paradasMs.size >= PARADAS_PARA_RETRASO_NORMAL
    }

    fun olvidarParadas() {
        paradasMs = emptyList()
    }

    fun reiniciar() {
        intentosRed = 0
        atrasosDirecto = 0
        finesDirecto = 0
        inicioReproduccionEstableMs = null
    }
}

/**
 * Coordina las esperas de recuperación y la renovación de URL, comprobando siempre que el origen
 * siga siendo el actual antes de tocar el reproductor.
 */
class ControladorRecuperacion(
    private val scope: CoroutineScope,
    private val resolvedor: StreamResolver,
    private val origenActual: () -> OrigenStream,
    private val onReintentarMismaUrl: (origen: OrigenStream, volverAlDirecto: Boolean) -> Unit,
    private val onNuevaUrlDisponible: (origen: OrigenStream, resultado: ResultadoStream.Disponible) -> Unit,
    private val onErrorTerminal: (origen: OrigenStream, resultado: ResultadoTerminalRecuperacion) -> Unit,
    private val politica: PoliticaRecuperacion = PoliticaRecuperacion(),
    private val esperar: suspend (Long) -> Unit = { delay(it) },
) {
    private val _reconectando = MutableStateFlow(false)
    val reconectando: StateFlow<Boolean> = _reconectando.asStateFlow()

    private var trabajoReintento: Job? = null
    private var generacion: Long = 0L

    val intentosRed: Int
        get() = politica.intentosRed

    val atrasosDirecto: Int
        get() = politica.atrasosDirecto

    /**
     * Evalúa un error de reproducción. Devuelve `true` si la recuperación se encarga del fallo
     * (manteniendo el estado actual del reproductor) o `false` si debe mostrarse la pantalla de
     * error de inmediato.
     */
    fun manejarError(codigoError: Int, codigoHttp: Int? = null): Boolean {
        if (trabajoReintento?.isActive == true) {
            return true
        }
        val origen = origenActual()
        val accion = politica.decidirAnteError(
            codigoError = codigoError,
            codigoHttp = codigoHttp,
            tipoOrigen = origen.aTipoRecuperacion(),
        )
        return when (accion) {
            AccionRecuperacion.Error -> {
                _reconectando.value = false
                politica.reiniciar()
                false
            }

            is AccionRecuperacion.MismaUrl -> {
                _reconectando.value = true
                if (accion.esperaMs <= 0L) {
                    onReintentarMismaUrl(origen, accion.volverAlDirecto)
                } else {
                    programarAccion(origen, accion)
                }
                true
            }

            is AccionRecuperacion.NuevaUrl -> {
                _reconectando.value = true
                programarAccion(origen, accion)
                true
            }
        }
    }

    /**
     * El directo terminó: pide la URL otra vez. Si el canal ya no está, acaba en `Desconectado`; si
     * solo se cayó un momento, vuelve solo.
     */
    fun alTerminarDirecto() {
        if (trabajoReintento?.isActive == true) return
        val origen = origenActual()
        if (origen !is OrigenStream.Directo) return
        val accion = politica.siguienteAccionFinDirecto()
        if (accion == null) {
            finalizarTerminal(origen, generacion, ResultadoTerminalRecuperacion.Desconectado)
            return
        }
        _reconectando.value = true
        programarAccion(origen, accion)
    }

    /** Oculta el aviso de reconexión al quedar el reproductor listo (incluso si está en pausa). */
    fun alEstadoListo() {
        if (trabajoReintento?.isActive != true) {
            _reconectando.value = false
        }
    }

    /** Registra la reproducción real para la ventana de estabilidad de 30 s. */
    fun alCambiarReproduciendo(reproduciendo: Boolean) {
        politica.alCambiarReproduciendo(reproduciendo)
        if (reproduciendo && trabajoReintento?.isActive != true) {
            _reconectando.value = false
        }
    }

    /** Ver [PoliticaRecuperacion.registrarParada]. */
    fun registrarParada(): Boolean = politica.registrarParada()

    /** Cancela esperas y reinicia contadores (al salir, cambiar de contenido, cerrar o reintentar). */
    fun cancelar() {
        generacion += 1L
        trabajoReintento?.cancel()
        trabajoReintento = null
        politica.reiniciar()
        politica.olvidarParadas()
        _reconectando.value = false
    }

    private fun programarAccion(origen: OrigenStream, accionInicial: AccionRecuperacion) {
        val generacionEsperada = generacion
        trabajoReintento = scope.launch {
            val esteTrabajo = coroutineContext[Job]
            var accionActual: AccionRecuperacion = accionInicial
            try {
                while (true) {
                    when (val accion = accionActual) {
                        is AccionRecuperacion.MismaUrl -> {
                            if (accion.esperaMs > 0L) {
                                esperar(accion.esperaMs)
                                if (!sigueVigente(origen, generacionEsperada)) return@launch
                            }
                            if (trabajoReintento === esteTrabajo) {
                                trabajoReintento = null
                            }
                            onReintentarMismaUrl(origen, accion.volverAlDirecto)
                            return@launch
                        }

                        is AccionRecuperacion.NuevaUrl -> {
                            if (accion.esperaMs > 0L) {
                                esperar(accion.esperaMs)
                                if (!sigueVigente(origen, generacionEsperada)) return@launch
                            }
                            val resultado = try {
                                resolvedor.resolver(origen)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Throwable) {
                                ResultadoStream.Error("")
                            }
                            if (!sigueVigente(origen, generacionEsperada)) return@launch
                            when (resultado) {
                                is ResultadoStream.Disponible -> {
                                    if (trabajoReintento === esteTrabajo) {
                                        trabajoReintento = null
                                    }
                                    onNuevaUrlDisponible(origen, resultado)
                                    return@launch
                                }

                                ResultadoStream.Desconectado -> {
                                    finalizarTerminal(
                                        origen = origen,
                                        generacionEsperada = generacionEsperada,
                                        resultado = ResultadoTerminalRecuperacion.Desconectado,
                                    )
                                    return@launch
                                }

                                ResultadoStream.Restringido -> {
                                    finalizarTerminal(
                                        origen = origen,
                                        generacionEsperada = generacionEsperada,
                                        resultado = ResultadoTerminalRecuperacion.Restringido,
                                    )
                                    return@launch
                                }

                                ResultadoStream.NoEncontrado -> {
                                    finalizarTerminal(
                                        origen = origen,
                                        generacionEsperada = generacionEsperada,
                                        resultado = ResultadoTerminalRecuperacion.NoEncontrado,
                                    )
                                    return@launch
                                }

                                is ResultadoStream.Error -> {
                                    val siguiente = politica.siguienteAccionRed(
                                        codigoHttp = null,
                                        tipoOrigen = origen.aTipoRecuperacion(),
                                    )
                                    if (siguiente is AccionRecuperacion.Error) {
                                        finalizarTerminal(
                                            origen = origen,
                                            generacionEsperada = generacionEsperada,
                                            resultado = ResultadoTerminalRecuperacion.Error,
                                        )
                                        return@launch
                                    }
                                    accionActual = siguiente
                                }
                            }
                        }

                        AccionRecuperacion.Error -> {
                            finalizarTerminal(
                                origen = origen,
                                generacionEsperada = generacionEsperada,
                                resultado = ResultadoTerminalRecuperacion.Error,
                            )
                            return@launch
                        }
                    }
                }
            } finally {
                if (trabajoReintento === esteTrabajo) {
                    trabajoReintento = null
                }
            }
        }
    }

    private fun finalizarTerminal(
        origen: OrigenStream,
        generacionEsperada: Long,
        resultado: ResultadoTerminalRecuperacion,
    ) {
        if (!sigueVigente(origen, generacionEsperada)) return
        trabajoReintento = null
        politica.reiniciar()
        _reconectando.value = false
        onErrorTerminal(origen, resultado)
    }

    private fun sigueVigente(origenEsperado: OrigenStream, generacionEsperada: Long): Boolean =
        generacion == generacionEsperada && origenActual() == origenEsperado
}
