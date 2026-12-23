package dev.purpura.tv.player.mosaico

import dev.purpura.tv.player.RETRASOS_RECUPERACION_RED_MS
import dev.purpura.tv.player.TIEMPO_ESTABILIDAD_RECUPERACION_MS
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResultadoStream
import dev.purpura.tv.player.stream.StreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** Separación entre recuadros para que, si caen todos a la vez, no pidan todos en el mismo instante. */
const val DESFASE_REINTENTO_POR_RECUADRO_MS: Long = 400L

enum class CategoriaErrorReproduccion {
    Decodificador,
    Red,
}

enum class CausaDegradacion {
    Decodificador,
    Tirones,
    BufferingProlongado,
}

fun clasificarErrorPlayback(errorCode: Int): CategoriaErrorReproduccion = when (errorCode) {
    in 4000..4999 -> CategoriaErrorReproduccion.Decodificador
    in 2000..2999 -> CategoriaErrorReproduccion.Red
    else -> CategoriaErrorReproduccion.Red
}

fun debeAprenderLimitePorFallo(causa: CausaDegradacion): Boolean = when (causa) {
    CausaDegradacion.Decodificador,
    CausaDegradacion.Tirones,
    -> true

    CausaDegradacion.BufferingProlongado -> false
}

class ControladorReintentosRed(
    private val retrasosMs: List<Long> = RETRASOS_RECUPERACION_RED_MS,
) {
    private val intentosPorLogin = mutableMapOf<String, Int>()

    fun siguienteRetrasoMs(login: String): Long? {
        val indice = intentosPorLogin[login] ?: 0
        if (indice >= retrasosMs.size) return null
        intentosPorLogin[login] = indice + 1
        return retrasosMs[indice]
    }

    fun intentosRealizados(login: String): Int = intentosPorLogin[login] ?: 0

    fun registrarRecuperacion(login: String) {
        intentosPorLogin.remove(login)
    }

    fun cancelar(login: String) {
        intentosPorLogin.remove(login)
    }

    fun cancelarTodos() {
        intentosPorLogin.clear()
    }
}

/**
 * Reintentos de red de cada recuadro, con las mismas esperas que el reproductor normal. El
 * contador solo vuelve a cero tras un rato listo, para no insistir cada segundo en un directo
 * que arranca y se cae.
 */
class EjecutorReintentosRed(
    private val scope: CoroutineScope,
    private val resolvedor: StreamResolver,
    private val gestor: GestorMosaico,
    private val onUrlDisponible: (login: String, urlMaestra: String) -> Unit,
    private val onEvento: (String) -> Unit = {},
    retrasosMs: List<Long> = RETRASOS_RECUPERACION_RED_MS,
    private val desfasePorRecuadroMs: Long = DESFASE_REINTENTO_POR_RECUADRO_MS,
    private val ahoraMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val esperar: suspend (Long) -> Unit = { delay(it) },
) {
    private val controlador = ControladorReintentosRed(retrasosMs)
    private val trabajosPorLogin = mutableMapOf<String, Job>()
    private val listoDesdeMsPorLogin = mutableMapOf<String, Long>()

    fun intentosRealizados(login: String): Int = controlador.intentosRealizados(login)

    fun tieneReintentoPendiente(login: String): Boolean = trabajosPorLogin[login]?.isActive == true

    fun programarReintento(login: String): Boolean {
        if (trabajosPorLogin[login]?.isActive == true) return true
        reiniciarContadorSiFueEstable(login)
        val retrasoMs = controlador.siguienteRetrasoMs(login)
        if (retrasoMs == null) {
            controlador.cancelar(login)
            gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Error)
            onEvento("Reintentos agotados en $login; estado final Error sin quitar recuadro")
            return false
        }

        val intento = controlador.intentosRealizados(login)
        onEvento("Reintento de red #$intento para $login en ${retrasoMs / 1_000}s")
        lanzarReintento(login, retrasoMs + desfaseDe(login))
        return true
    }

    /** Reintento pedido por la persona: sin espera y con los intentos a cero. */
    fun reintentarAhora(login: String) {
        cancelar(login)
        onEvento("Reintento manual de $login")
        lanzarReintento(login, esperaMs = 0L)
    }

    /** El directo volvió a estar listo: anula lo pendiente y empieza a contar su estabilidad. */
    fun registrarRecuperacion(login: String) {
        trabajosPorLogin.remove(login)?.cancel()
        listoDesdeMsPorLogin.getOrPut(login, ahoraMs)
    }

    private fun reiniciarContadorSiFueEstable(login: String) {
        val listoDesdeMs = listoDesdeMsPorLogin.remove(login) ?: return
        if (ahoraMs() - listoDesdeMs >= TIEMPO_ESTABILIDAD_RECUPERACION_MS) {
            controlador.registrarRecuperacion(login)
        }
    }

    private fun desfaseDe(login: String): Long {
        val posicion = gestor.estado.value.todosLosRecuadros.indexOfFirst { it.login == login }
        return posicion.coerceAtLeast(0) * desfasePorRecuadroMs
    }

    private fun lanzarReintento(login: String, esperaMs: Long) {
        gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Cargando)
        // Se guarda antes de arrancar y hasta tener respuesta, para poder cancelarlo también
        // mientras pide la URL.
        val trabajo = scope.launch(start = CoroutineStart.LAZY) {
            if (esperaMs > 0L) esperar(esperaMs)
            val resultado = if (gestor.estado.value.buscarPorLogin(login) != null) {
                resolvedor.resolver(OrigenStream.Directo(login))
            } else {
                null
            }
            ensureActive()
            trabajosPorLogin.remove(login)
            if (resultado == null) {
                controlador.cancelar(login)
            } else {
                aplicarResultado(login, resultado)
            }
        }
        trabajosPorLogin[login] = trabajo
        trabajo.start()
    }

    private fun aplicarResultado(login: String, resultado: ResultadoStream) {
        when (resultado) {
            is ResultadoStream.Disponible -> onUrlDisponible(login, resultado.urlMaestra)

            ResultadoStream.Desconectado,
            ResultadoStream.NoEncontrado,
            -> {
                controlador.cancelar(login)
                gestor.marcarDesconectado(login)
                onEvento("Reintento de $login indicó Desconectado sin quitar recuadro")
            }

            ResultadoStream.Restringido -> {
                controlador.cancelar(login)
                gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Error)
                onEvento("Reintento de $login restringido; estado final Error")
            }

            is ResultadoStream.Error -> programarReintento(login)
        }
    }

    fun cancelar(login: String) {
        trabajosPorLogin.remove(login)?.cancel()
        listoDesdeMsPorLogin.remove(login)
        controlador.cancelar(login)
    }

    fun cancelarTodos() {
        val trabajos = trabajosPorLogin.values.toList()
        trabajosPorLogin.clear()
        trabajos.forEach { it.cancel() }
        listoDesdeMsPorLogin.clear()
        controlador.cancelarTodos()
    }
}
