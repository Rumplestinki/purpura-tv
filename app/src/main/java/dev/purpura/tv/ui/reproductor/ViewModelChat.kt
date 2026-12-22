package dev.purpura.tv.ui.reproductor

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.purpura.tv.datos.chat.ClienteChatTwitch
import dev.purpura.tv.datos.chat.EventoChat
import dev.purpura.tv.datos.chat.MensajeChat
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

interface PreferenciasModoChat {
    fun leer(): ModoChat
    fun guardar(modo: ModoChat)
    fun leerAncho(): AnchoChat = AnchoChat.MEDIANO
    fun guardarAncho(ancho: AnchoChat) = Unit
    fun leerLetra(): LetraChat = LetraChat.MEDIANA
    fun guardarLetra(letra: LetraChat) = Unit
}

class PreferenciasModoChatSharedPrefs internal constructor(
    private val preferencias: SharedPreferences,
) : PreferenciasModoChat {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(
            ModoChat.PREFERENCIAS_NOMBRE,
            Context.MODE_PRIVATE,
        ),
    )

    override fun leer(): ModoChat =
        ModoChat.desdeValor(preferencias.getString(ModoChat.CLAVE_MODO, null))

    override fun guardar(modo: ModoChat) {
        preferencias.edit()
            .putString(ModoChat.CLAVE_MODO, modo.valorPreferencia)
            .apply()
    }

    override fun leerAncho(): AnchoChat =
        AnchoChat.desdeValor(preferencias.getString(AnchoChat.CLAVE_ANCHO, null))

    override fun guardarAncho(ancho: AnchoChat) {
        preferencias.edit()
            .putString(AnchoChat.CLAVE_ANCHO, ancho.valorPreferencia)
            .apply()
    }

    override fun leerLetra(): LetraChat =
        LetraChat.desdeValor(preferencias.getString(LetraChat.CLAVE_LETRA, null))

    override fun guardarLetra(letra: LetraChat) {
        preferencias.edit()
            .putString(LetraChat.CLAVE_LETRA, letra.valorPreferencia)
            .apply()
    }
}

private object PreferenciasModoChatMemoria : PreferenciasModoChat {
    override fun leer(): ModoChat = ModoChat.LADO_A_LADO
    override fun guardar(modo: ModoChat) = Unit
}

class ViewModelChat(
    private val fuenteEventos: (String) -> Flow<EventoChat>,
    private val preferenciasModo: PreferenciasModoChat = PreferenciasModoChatMemoria,
    private val maxMensajes: Int = MAX_MENSAJES_VISIBLES,
) : ViewModel() {

    constructor(
        clienteChat: ClienteChatTwitch,
        preferenciasModo: PreferenciasModoChat = PreferenciasModoChatMemoria,
        maxMensajes: Int = MAX_MENSAJES_VISIBLES,
    ) : this(
        fuenteEventos = clienteChat::mensajes,
        preferenciasModo = preferenciasModo,
        maxMensajes = maxMensajes,
    )

    private val _estado = MutableStateFlow<EstadoChat>(EstadoChat.Conectando)
    val estado: StateFlow<EstadoChat> = _estado.asStateFlow()

    private val _modo = MutableStateFlow(preferenciasModo.leer())
    val modo: StateFlow<ModoChat> = _modo.asStateFlow()

    private val _ancho = MutableStateFlow(preferenciasModo.leerAncho())
    val ancho: StateFlow<AnchoChat> = _ancho.asStateFlow()

    private val _letra = MutableStateFlow(preferenciasModo.leerLetra())
    val letra: StateFlow<LetraChat> = _letra.asStateFlow()

    private var canalActual: String? = null
    private var trabajoChat: Job? = null
    private var mensajesActuales: List<MensajeChat> = emptyList()
    private var contadorIdLocal: Long = 0L
    private var historialRecibido = false
    private var chatVaciadoAntesDelHistorial = false
    private val idsBorradosAntesDelHistorial = HashSet<String>()
    private val usuariosBorradosAntesDelHistorial = HashSet<String>()

    fun conectar(canalLogin: String) {
        val canal = canalLogin.trim().removePrefix("#").lowercase()
        if (canal.isEmpty()) return
        if (canal == canalActual && trabajoChat?.isActive == true) return

        canalActual = canal
        trabajoChat?.cancel()
        mensajesActuales = emptyList()
        historialRecibido = false
        chatVaciadoAntesDelHistorial = false
        idsBorradosAntesDelHistorial.clear()
        usuariosBorradosAntesDelHistorial.clear()
        _estado.value = EstadoChat.Conectando

        trabajoChat = viewModelScope.launch {
            fuenteEventos(canal).collect { evento ->
                if (evento is EventoChat.Historial && canal != canalActual) return@collect
                procesarEvento(evento)
            }
        }
    }

    fun desconectar() {
        trabajoChat?.cancel()
        trabajoChat = null
        canalActual = null
    }

    fun ciclarModo(): ModoChat {
        val nuevoModo = _modo.value.siguiente()
        _modo.value = nuevoModo
        preferenciasModo.guardar(nuevoModo)
        return nuevoModo
    }

    fun ciclarAncho(): AnchoChat {
        val nuevoAncho = _ancho.value.siguiente()
        _ancho.value = nuevoAncho
        preferenciasModo.guardarAncho(nuevoAncho)
        return nuevoAncho
    }

    fun ciclarLetra(): LetraChat {
        val nuevaLetra = _letra.value.siguiente()
        _letra.value = nuevaLetra
        preferenciasModo.guardarLetra(nuevaLetra)
        return nuevaLetra
    }

    override fun onCleared() {
        desconectar()
        super.onCleared()
    }

    private fun procesarEvento(evento: EventoChat) {
        when (evento) {
            EventoChat.Conectando -> {
                if (mensajesActuales.isEmpty()) {
                    _estado.value = EstadoChat.Conectando
                } else {
                    _estado.value = EstadoChat.Reconectando(
                        enMs = 0L,
                        mensajes = mensajesActuales,
                    )
                }
            }

            EventoChat.Conectado -> {
                _estado.value = EstadoChat.Conectado(mensajes = mensajesActuales)
            }

            is EventoChat.Mensaje -> {
                val mensajeNormalizado = normalizarId(evento.mensaje)
                if (mensajesActuales.any { it.id == mensajeNormalizado.id }) return
                val actualizados = ArrayList<MensajeChat>(minOf(mensajesActuales.size + 1, maxMensajes))
                val inicio = (mensajesActuales.size + 1 - maxMensajes).coerceAtLeast(0)
                for (i in inicio until mensajesActuales.size) {
                    actualizados.add(mensajesActuales[i])
                }
                actualizados.add(mensajeNormalizado)
                mensajesActuales = actualizados
                _estado.value = EstadoChat.Conectado(mensajes = mensajesActuales)
            }

            is EventoChat.Historial -> aplicarHistorial(evento.mensajes)

            is EventoChat.Borrado -> {
                recordarBorradoSiFaltaHistorial(evento)
                val actualizados = aplicarBorrado(mensajesActuales, evento)
                if (actualizados !== mensajesActuales) {
                    mensajesActuales = actualizados
                    publicarMensajesSinCambiarConexion()
                }
            }

            is EventoChat.Desconectado -> {
                _estado.value = EstadoChat.Reconectando(
                    enMs = evento.reintentoEnMs,
                    mensajes = mensajesActuales,
                )
            }
        }
    }

    private fun publicarMensajesSinCambiarConexion() {
        _estado.value = when (val estadoPrevio = _estado.value) {
            is EstadoChat.Reconectando -> estadoPrevio.copy(mensajes = mensajesActuales)
            is EstadoChat.Conectado -> EstadoChat.Conectado(mensajes = mensajesActuales)
            EstadoChat.Conectando -> EstadoChat.Conectando
        }
    }

    private fun recordarBorradoSiFaltaHistorial(borrado: EventoChat.Borrado) {
        if (historialRecibido) return
        val id = borrado.idMensaje?.takeIf { it.isNotBlank() }
        val usuario = borrado.usuario?.trim()?.takeIf { it.isNotEmpty() }
        when {
            id != null -> idsBorradosAntesDelHistorial.add(id)
            usuario != null -> usuariosBorradosAntesDelHistorial.add(usuario.lowercase())
            else -> chatVaciadoAntesDelHistorial = true
        }
    }

    private fun aplicarHistorial(historial: List<MensajeChat>) {
        if (historialRecibido) return
        historialRecibido = true
        val vaciado = chatVaciadoAntesDelHistorial
        val idsVistos = mensajesActuales.mapTo(HashSet()) { it.id }
        val previos = if (vaciado) {
            emptyList()
        } else {
            historial.filter { mensaje ->
                mensaje.id.isNotBlank() &&
                    mensaje.id !in idsBorradosAntesDelHistorial &&
                    mensaje.usuario.lowercase() !in usuariosBorradosAntesDelHistorial &&
                    idsVistos.add(mensaje.id)
            }
        }
        idsBorradosAntesDelHistorial.clear()
        usuariosBorradosAntesDelHistorial.clear()
        if (previos.isEmpty()) return
        mensajesActuales = (previos + mensajesActuales).takeLast(maxMensajes)
        publicarMensajesSinCambiarConexion()
    }

    private fun normalizarId(mensaje: MensajeChat): MensajeChat {
        if (mensaje.id.isNotBlank()) return mensaje
        contadorIdLocal++
        return mensaje.copy(id = "local-$contadorIdLocal")
    }

    private fun aplicarBorrado(
        mensajes: List<MensajeChat>,
        borrado: EventoChat.Borrado,
    ): List<MensajeChat> {
        if (mensajes.isEmpty()) return mensajes
        val idObjetivo = borrado.idMensaje?.takeIf { it.isNotBlank() }
        if (idObjetivo != null) {
            val filtrados = mensajes.filterNot { it.id == idObjetivo }
            return if (filtrados.size == mensajes.size) mensajes else filtrados
        }
        val usuarioObjetivo = borrado.usuario?.trim()?.takeIf { it.isNotEmpty() }
        if (usuarioObjetivo != null) {
            val filtrados = mensajes.filterNot { it.usuario.equals(usuarioObjetivo, ignoreCase = true) }
            return if (filtrados.size == mensajes.size) mensajes else filtrados
        }
        return emptyList()
    }

    companion object {
        const val MAX_MENSAJES_VISIBLES = 150

        fun factory(
            clienteChat: ClienteChatTwitch,
            preferencias: PreferenciasModoChat,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(ViewModelChat::class.java)) {
                    "ViewModel desconocido: ${modelClass.name}"
                }
                return ViewModelChat(
                    clienteChat = clienteChat,
                    preferenciasModo = preferencias,
                ) as T
            }
        }
    }
}
