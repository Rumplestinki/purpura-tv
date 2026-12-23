package dev.purpura.tv.ui.reproductor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.purpura.tv.datos.auth.EstadoAmpliacion
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.chat.EnviadorChat
import dev.purpura.tv.datos.chat.ResultadoEnvio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/** Qué le falta decir al usuario bajo el campo de texto. */
sealed interface AvisoEscribirChat {
    /** Motivo ya traducido (rechazo de Twitch o error de red/servidor). */
    data class Motivo(val texto: String) : AvisoEscribirChat
    data object SinSesion : AvisoEscribirChat
    data object DemasiadosMensajes : AvisoEscribirChat
    data object ErrorInesperado : AvisoEscribirChat
    /** Todavía sale un mensaje anterior (de otro canal o de otra pantalla). */
    data object EnvioAnteriorEnCurso : AvisoEscribirChat
}

data class EstadoPanelEscribir(
    val abierto: Boolean = false,
    val texto: String = "",
    val enviando: Boolean = false,
    val aviso: AvisoEscribirChat? = null,
    val haySesion: Boolean = false,
    /** Hay sesión pero sin permiso de escribir: el panel enseña el QR para concederlo. */
    val requierePermiso: Boolean = false,
    val ampliacion: EstadoAmpliacion = EstadoAmpliacion.Inactiva,
) {
    override fun toString(): String =
        "EstadoPanelEscribir(abierto=$abierto, longitudTexto=${texto.length}, enviando=$enviando, " +
            "haySesion=$haySesion, requierePermiso=$requierePermiso)"
}

/**
 * Estados del panel «Escribir». El borrador vive solo en memoria y mientras se siga en el mismo
 * canal: nunca va a disco, a SavedStateHandle ni al log.
 */
class ViewModelEscribirChat(
    private val enviar: suspend (canal: String, texto: String) -> ResultadoEnvio,
    private val estadoSesion: StateFlow<EstadoSesion>,
    private val estadoAmpliacion: StateFlow<EstadoAmpliacion>,
    private val ampliarPermisos: () -> Unit,
    private val cancelarAmpliacionEnCurso: () -> Unit,
) : ViewModel() {

    private data class Interno(
        val canal: String = "",
        val abierto: Boolean = false,
        val texto: String = "",
        val enviando: Boolean = false,
        val aviso: AvisoEscribirChat? = null,
        val permisoForzado: Boolean = false,
        /** El aviso llegó con el panel cerrado: [abrir] lo enseña en vez de borrarlo. */
        val avisoSinVer: Boolean = false,
    ) {
        fun conResultado(aviso: AvisoEscribirChat?): Interno =
            copy(enviando = false, aviso = aviso, avisoSinVer = aviso != null && !abierto)
    }

    private val interno = MutableStateFlow(Interno())
    private val envioEnCurso = AtomicBoolean(false)
    private var generacionCanal = 0L

    val estado: StateFlow<EstadoPanelEscribir> = combine(
        interno,
        estadoSesion,
        estadoAmpliacion,
    ) { propio, sesion, ampliacion ->
        val conectado = sesion as? EstadoSesion.Conectado
        EstadoPanelEscribir(
            abierto = propio.abierto,
            texto = propio.texto,
            enviando = propio.enviando,
            aviso = propio.aviso ?: AvisoEscribirChat.SinSesion.takeIf { propio.abierto && conectado == null },
            haySesion = conectado != null,
            requierePermiso = conectado != null && (propio.permisoForzado || !conectado.puedeEscribir),
            ampliacion = ampliacion,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, EstadoPanelEscribir())

    init {
        viewModelScope.launch {
            estadoAmpliacion.collect { ampliacion ->
                if (ampliacion == EstadoAmpliacion.Concedida) {
                    interno.update { it.copy(permisoForzado = false) }
                }
            }
        }
    }

    /** El panel es de un solo canal: al cambiar se descarta el borrador y se cierra. */
    fun alCambiarCanal(canal: String) {
        if (interno.value.canal == canal) return
        generacionCanal++
        cancelarAmpliacionEnCurso()
        interno.value = Interno(canal = canal)
    }

    fun abrir() {
        val sesion = estadoSesion.value as? EstadoSesion.Conectado ?: return
        interno.update {
            it.copy(abierto = true, aviso = if (it.avisoSinVer) it.aviso else null, avisoSinVer = false)
        }
        if (!sesion.puedeEscribir) ampliarPermisos()
    }

    /** Cierra el panel conservando el borrador y cancelando cualquier ampliación en curso. */
    fun cerrar() {
        cancelarAmpliacionEnCurso()
        interno.update { it.copy(abierto = false, permisoForzado = false) }
    }

    fun reintentarPermiso() {
        ampliarPermisos()
    }

    fun cambiarTexto(nuevo: String) {
        if (interno.value.enviando) return
        val acotado = acotar(nuevo)
        interno.update { it.copy(texto = acotado, aviso = null) }
    }

    fun enviar() {
        val actual = interno.value
        if (!actual.abierto || actual.canal.isBlank() || actual.texto.isBlank()) return
        if (longitud(actual.texto) > MAX_CARACTERES) return
        if (!envioEnCurso.compareAndSet(false, true)) {
            // Si es este mismo mensaje el que está saliendo, el botón ya dice «Enviando…».
            if (!actual.enviando) {
                interno.update { it.copy(aviso = AvisoEscribirChat.EnvioAnteriorEnCurso) }
            }
            return
        }

        val generacion = generacionCanal
        interno.update { it.copy(enviando = true, aviso = null) }
        viewModelScope.launch {
            val resultado: ResultadoEnvio? = try {
                enviar(actual.canal, actual.texto)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } finally {
                envioEnCurso.set(false)
            }
            if (generacion == generacionCanal) aplicar(resultado) else quitarAvisoDeEnvioAnterior()
        }
    }

    private fun quitarAvisoDeEnvioAnterior() {
        interno.update {
            if (it.aviso == AvisoEscribirChat.EnvioAnteriorEnCurso) it.copy(aviso = null) else it
        }
    }

    private fun aplicar(resultado: ResultadoEnvio?) {
        when (resultado) {
            null -> interno.update { it.conResultado(AvisoEscribirChat.ErrorInesperado) }

            ResultadoEnvio.Enviado ->
                interno.update { it.copy(abierto = false, texto = "", enviando = false, aviso = null) }

            is ResultadoEnvio.Rechazado ->
                interno.update { it.conResultado(AvisoEscribirChat.Motivo(resultado.motivo)) }

            is ResultadoEnvio.Error -> {
                val aviso = if (resultado.mensaje.isBlank()) {
                    AvisoEscribirChat.ErrorInesperado
                } else {
                    AvisoEscribirChat.Motivo(resultado.mensaje)
                }
                interno.update { it.conResultado(aviso) }
            }

            ResultadoEnvio.DemasiadosMensajes ->
                interno.update { it.conResultado(AvisoEscribirChat.DemasiadosMensajes) }

            ResultadoEnvio.SinSesion ->
                interno.update { it.conResultado(AvisoEscribirChat.SinSesion) }

            ResultadoEnvio.SinPermiso -> {
                interno.update { it.copy(enviando = false, aviso = null, permisoForzado = true) }
                ampliarPermisos()
            }

            ResultadoEnvio.EnCurso ->
                interno.update { it.conResultado(AvisoEscribirChat.EnvioAnteriorEnCurso) }
        }
    }

    override fun onCleared() {
        cancelarAmpliacionEnCurso()
        super.onCleared()
    }

    private fun longitud(texto: String): Int = texto.codePointCount(0, texto.length)

    private fun acotar(texto: String): String {
        if (longitud(texto) <= MAX_CARACTERES) return texto
        return texto.substring(0, texto.offsetByCodePoints(0, MAX_CARACTERES))
    }

    companion object {
        const val MAX_CARACTERES = EnviadorChat.MAX_CARACTERES

        fun factory(
            gestorSesion: GestorSesion,
            enviador: EnviadorChat,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(ViewModelEscribirChat::class.java)) {
                    "ViewModel desconocido: ${modelClass.name}"
                }
                return ViewModelEscribirChat(
                    enviar = enviador::enviar,
                    estadoSesion = gestorSesion.estado,
                    estadoAmpliacion = gestorSesion.estadoAmpliacion,
                    ampliarPermisos = { gestorSesion.ampliarPermisos() },
                    cancelarAmpliacionEnCurso = gestorSesion::cancelarAmpliacion,
                ) as T
            }
        }
    }
}
