package dev.purpura.tv.player.mosaico

import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.player.stream.ResultadoStream
import dev.purpura.tv.player.stream.StreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val RETRASOS_REINTENTO_RED_MS: List<Long> = listOf(5_000L, 15_000L, 30_000L)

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
    private val retrasosMs: List<Long> = RETRASOS_REINTENTO_RED_MS,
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

class EjecutorReintentosRed(
    private val scope: CoroutineScope,
    private val resolvedor: StreamResolver,
    private val gestor: GestorMosaico,
    private val onUrlDisponible: (login: String, urlMaestra: String) -> Unit,
    private val onEvento: (String) -> Unit = {},
    private val retrasosMs: List<Long> = RETRASOS_REINTENTO_RED_MS,
    private val esperar: suspend (Long) -> Unit = { delay(it) },
) {
    private val controlador = ControladorReintentosRed(retrasosMs)
    private val trabajosPorLogin = mutableMapOf<String, Job>()

    fun intentosRealizados(login: String): Int = controlador.intentosRealizados(login)

    fun tieneReintentoPendiente(login: String): Boolean = trabajosPorLogin[login]?.isActive == true

    fun programarReintento(login: String): Boolean {
        if (trabajosPorLogin[login]?.isActive == true) return true
        val retrasoMs = controlador.siguienteRetrasoMs(login)
        if (retrasoMs == null) {
            controlador.cancelar(login)
            gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Error)
            onEvento("Reintentos agotados en $login; estado final Error sin quitar recuadro")
            return false
        }

        val intento = controlador.intentosRealizados(login)
        gestor.actualizarEstadoRecuadro(login, EstadoRecuadro.Cargando)
        onEvento("Reintento de red #$intento para $login en ${retrasoMs / 1_000}s")

        trabajosPorLogin[login] = scope.launch {
            esperar(retrasoMs)
            trabajosPorLogin.remove(login)
            if (gestor.estado.value.buscarPorLogin(login) == null) {
                controlador.cancelar(login)
                return@launch
            }
            when (val resultado = resolvedor.resolver(OrigenStream.Directo(login))) {
                is ResultadoStream.Disponible -> {
                    onUrlDisponible(login, resultado.urlMaestra)
                }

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

                is ResultadoStream.Error -> {
                    programarReintento(login)
                }
            }
        }
        return true
    }

    fun registrarRecuperacion(login: String) {
        trabajosPorLogin.remove(login)?.cancel()
        controlador.registrarRecuperacion(login)
    }

    fun cancelar(login: String) {
        trabajosPorLogin.remove(login)?.cancel()
        controlador.cancelar(login)
    }

    fun cancelarTodos() {
        val trabajos = trabajosPorLogin.values.toList()
        trabajosPorLogin.clear()
        trabajos.forEach { it.cancel() }
        controlador.cancelarTodos()
    }
}
