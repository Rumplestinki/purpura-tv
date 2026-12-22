package dev.purpura.tv.ui.reproductor

import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.directo.RepositorioInfoDirecto
import dev.purpura.tv.datos.directo.ResultadoInfoDirecto
import dev.purpura.tv.datos.helix.ClienteHelix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.Locale

@Immutable
data class EstadoInfoDirecto(
    val loginCanal: String = "",
    val nombreVisible: String = "",
    val avatarUrl: String? = null,
    val titulo: String? = null,
    val categoria: String? = null,
    val espectadores: Int? = null,
    val iniciadoEn: Instant? = null,
)

/**
 * Mantiene la información del directo mostrado en la capa de controles.
 *
 * - Al cambiar de canal limpia de inmediato los datos del anterior y pide `streams` + `users`.
 * - La foto y el nombre de usuario se piden una sola vez por canal.
 * - `streams` se refresca cada 60 s únicamente mientras los controles están visibles (y al
 *   mostrarlos si el último dato tiene más de 60 s).
 * - Un fallo de red o de Helix conserva lo último bueno y nunca afecta al video.
 */
class ViewModelInfoDirecto(
    private val obtenerInfo: suspend (loginCanal: String, incluirUsuario: Boolean) -> ResultadoInfoDirecto,
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
    private val intervaloRefrescoMs: Long = INTERVALO_REFRESCO_MS,
) : ViewModel() {

    private val _estado = MutableStateFlow(EstadoInfoDirecto())
    val estado: StateFlow<EstadoInfoDirecto> = _estado.asStateFlow()

    private var canalActual: String = ""
    private var generacionCanal: Long = 0L
    private var controlesVisibles: Boolean = false
    private var usuarioCargadoParaCanal: Boolean = false
    private var ultimoIntentoStreamsMs: Long? = null
    private var trabajoCarga: Job? = null
    private var trabajoRefresco: Job? = null

    fun alCambiarCanal(loginCanal: String, nombreFallback: String) {
        val loginLimpio = normalizarLoginCanal(loginCanal)
        val nombreLimpio = nombreFallback.trim().ifEmpty { loginCanal.trim() }

        if (loginLimpio == canalActual) {
            if (nombreLimpio.isNotEmpty() && _estado.value.nombreVisible.isBlank()) {
                _estado.update { it.copy(nombreVisible = nombreLimpio) }
            }
            return
        }

        generacionCanal++
        trabajoCarga?.cancel()
        trabajoCarga = null
        trabajoRefresco?.cancel()
        trabajoRefresco = null

        canalActual = loginLimpio
        usuarioCargadoParaCanal = false
        ultimoIntentoStreamsMs = null

        _estado.value = EstadoInfoDirecto(
            loginCanal = loginLimpio,
            nombreVisible = nombreLimpio,
        )

        if (loginLimpio.isEmpty()) return

        val generacion = generacionCanal
        trabajoCarga = viewModelScope.launch {
            ejecutarCarga(
                login = loginLimpio,
                generacion = generacion,
                incluirUsuario = true,
            )
        }

        if (controlesVisibles) {
            iniciarBucleRefresco()
        }
    }

    fun alCambiarVisibilidadControles(visibles: Boolean) {
        if (controlesVisibles == visibles) return
        controlesVisibles = visibles
        if (!visibles) {
            trabajoRefresco?.cancel()
            trabajoRefresco = null
            return
        }
        iniciarBucleRefresco()
    }

    private fun iniciarBucleRefresco() {
        trabajoRefresco?.cancel()
        val login = canalActual
        if (!controlesVisibles || login.isEmpty()) return
        val generacion = generacionCanal

        trabajoRefresco = viewModelScope.launch {
            while (controlesVisibles && generacion == generacionCanal) {
                val esperaMs = calcularEsperaSiguienteRefrescoMs()
                if (esperaMs > 0L) {
                    delay(esperaMs)
                }
                if (!controlesVisibles || generacion != generacionCanal) break
                if (trabajoCarga?.isActive == true) {
                    delay(intervaloRefrescoMs)
                    continue
                }
                ejecutarCarga(
                    login = login,
                    generacion = generacion,
                    incluirUsuario = !usuarioCargadoParaCanal,
                )
            }
        }
    }

    private fun calcularEsperaSiguienteRefrescoMs(): Long {
        if (trabajoCarga?.isActive == true) return intervaloRefrescoMs
        val ultimo = ultimoIntentoStreamsMs ?: return 0L
        val transcurrido = (ahoraMs() - ultimo).coerceAtLeast(0L)
        return (intervaloRefrescoMs - transcurrido).coerceAtLeast(0L)
    }

    private suspend fun ejecutarCarga(
        login: String,
        generacion: Long,
        incluirUsuario: Boolean,
    ) {
        val resultado = try {
            obtenerInfo(login, incluirUsuario)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ResultadoInfoDirecto.Error
        }

        if (generacion != generacionCanal) return
        ultimoIntentoStreamsMs = ahoraMs()

        when (resultado) {
            is ResultadoInfoDirecto.Ok -> {
                val datos = resultado.datos
                if (datos.usuarioCargado) {
                    usuarioCargadoParaCanal = true
                }
                _estado.update { actual ->
                    val nombreNuevo = datos.nombreVisible?.takeIf { it.isNotBlank() }
                        ?: actual.nombreVisible
                    val avatarNuevo = if (datos.usuarioCargado) {
                        datos.avatarUrl ?: actual.avatarUrl
                    } else {
                        actual.avatarUrl
                    }
                    if (datos.streamCargado) {
                        if (datos.enVivo) {
                            actual.copy(
                                nombreVisible = nombreNuevo,
                                avatarUrl = avatarNuevo,
                                titulo = datos.titulo,
                                categoria = datos.categoria,
                                espectadores = datos.espectadores,
                                iniciadoEn = datos.iniciadoEn,
                            )
                        } else {
                            actual.copy(
                                nombreVisible = nombreNuevo,
                                avatarUrl = avatarNuevo,
                                titulo = null,
                                categoria = null,
                                espectadores = null,
                                iniciadoEn = null,
                            )
                        }
                    } else {
                        actual.copy(
                            nombreVisible = nombreNuevo,
                            avatarUrl = avatarNuevo,
                        )
                    }
                }
            }

            ResultadoInfoDirecto.SinSesion -> {
                usuarioCargadoParaCanal = false
                _estado.update { actual ->
                    EstadoInfoDirecto(
                        loginCanal = actual.loginCanal,
                        nombreVisible = actual.nombreVisible,
                    )
                }
            }

            ResultadoInfoDirecto.Error -> Unit
        }
    }

    override fun onCleared() {
        trabajoCarga?.cancel()
        trabajoRefresco?.cancel()
        super.onCleared()
    }

    companion object {
        const val INTERVALO_REFRESCO_MS = 60_000L

        internal fun normalizarLoginCanal(loginCanal: String): String =
            loginCanal.trim().lowercase(Locale.ROOT)

        fun factory(
            gestorSesion: GestorSesion,
            clienteHelix: ClienteHelix,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(ViewModelInfoDirecto::class.java)) {
                    "ViewModel desconocido: ${modelClass.name}"
                }
                val repositorio = RepositorioInfoDirecto(
                    gestorSesion = gestorSesion,
                    clienteHelix = clienteHelix,
                )
                return ViewModelInfoDirecto(
                    obtenerInfo = repositorio::obtener,
                    ahoraMs = SystemClock::elapsedRealtime,
                ) as T
            }
        }
    }
}
