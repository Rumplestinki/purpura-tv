package dev.purpura.tv.ui.reproductor

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.purpura.tv.datos.chat.AvisoChat
import dev.purpura.tv.datos.chat.ClienteChatTwitch
import dev.purpura.tv.datos.chat.EventoChat
import dev.purpura.tv.datos.chat.MensajeChat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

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

private class InstantaneaChat(
    val mensajes: List<MensajeChat>,
    val tramos: TramosChat,
)

/** Twitch borra por login; el nombre visible puede ser otro (p. ej. en japonés) y solo sirve de reserva. */
private fun MensajeChat.loginParaBorrar(): String =
    login.trim().ifEmpty { usuario.trim() }.lowercase()

/**
 * Lo que la moderación borró en directo, para que el historial no lo devuelva. Un borrado sin hora
 * vale para siempre; con hora, no toca lo que esa persona escriba después.
 */
private class BorradosRecordados {
    private val ids = LinkedHashSet<String>()
    private val usuarios = LinkedHashMap<String, Long>()
    private var vaciadoHastaMs: Long? = null

    fun anotar(borrado: EventoChat.Borrado) {
        val id = borrado.idMensaje?.takeIf { it.isNotBlank() }
        val usuario = borrado.usuario?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()
        val hastaMs = borrado.enviadoEnMs ?: Long.MAX_VALUE
        when {
            id != null -> {
                ids.add(id)
                if (ids.size > MAX_RECORDADOS) ids.remove(ids.first())
            }
            usuario != null -> {
                val anteriorMs = usuarios.remove(usuario) ?: Long.MIN_VALUE
                usuarios[usuario] = maxOf(anteriorMs, hastaMs)
                if (usuarios.size > MAX_RECORDADOS) usuarios.remove(usuarios.keys.first())
            }
            else -> vaciadoHastaMs = maxOf(vaciadoHastaMs ?: Long.MIN_VALUE, hastaMs)
        }
    }

    fun incluye(mensaje: MensajeChat): Boolean =
        mensaje.id in ids ||
            esAnterior(mensaje, usuarios[mensaje.loginParaBorrar()]) ||
            esAnterior(mensaje, vaciadoHastaMs)

    private fun esAnterior(mensaje: MensajeChat, hastaMs: Long?): Boolean =
        hastaMs != null && (mensaje.enviadoEnMs ?: Long.MIN_VALUE) <= hastaMs

    private companion object {
        const val MAX_RECORDADOS = 500
    }
}

class ViewModelChat(
    private val fuenteEventos: (String) -> Flow<EventoChat>,
    private val preferenciasModo: PreferenciasModoChat = PreferenciasModoChatMemoria,
    private val maxMensajes: Int = MAX_MENSAJES_VISIBLES,
    private val intervaloTandaMs: Long = INTERVALO_TANDA_MS,
    private val contextoProceso: CoroutineContext = EmptyCoroutineContext,
) : ViewModel() {

    constructor(
        clienteChat: ClienteChatTwitch,
        preferenciasModo: PreferenciasModoChat = PreferenciasModoChatMemoria,
        maxMensajes: Int = MAX_MENSAJES_VISIBLES,
    ) : this(
        fuenteEventos = clienteChat::mensajes,
        preferenciasModo = preferenciasModo,
        maxMensajes = maxMensajes,
        intervaloTandaMs = INTERVALO_TANDA_MS,
        contextoProceso = Dispatchers.Default,
    )

    private val _estado = MutableStateFlow<EstadoChat>(EstadoChat.Conectando)
    val estado: StateFlow<EstadoChat> = _estado.asStateFlow()

    private val _modo = MutableStateFlow(preferenciasModo.leer())
    val modo: StateFlow<ModoChat> = _modo.asStateFlow()

    private val _ancho = MutableStateFlow(preferenciasModo.leerAncho())
    val ancho: StateFlow<AnchoChat> = _ancho.asStateFlow()

    private val _letra = MutableStateFlow(preferenciasModo.leerLetra())
    val letra: StateFlow<LetraChat> = _letra.asStateFlow()

    private val candadoEstado = Any()
    private var generacionActiva: Long = 0L
    private var canalActual: String? = null
    private var trabajoChat: Job? = null

    fun conectar(canalLogin: String) {
        val canal = canalLogin.trim().removePrefix("#").lowercase()
        if (canal.isEmpty()) return

        val generacion: Long
        val trabajoAnterior: Job?
        synchronized(candadoEstado) {
            if (canal == canalActual && trabajoChat?.isActive == true) return
            generacionActiva++
            generacion = generacionActiva
            canalActual = canal
            trabajoAnterior = trabajoChat
            _estado.value = EstadoChat.Conectando
        }
        trabajoAnterior?.cancel()

        val nuevoTrabajo = viewModelScope.launch(contextoProceso) {
            ejecutarSesionCanal(generacion = generacion, canal = canal)
        }
        synchronized(candadoEstado) {
            if (generacion == generacionActiva) {
                trabajoChat = nuevoTrabajo
            } else {
                nuevoTrabajo.cancel()
            }
        }
    }

    fun desconectar() {
        val trabajoAnterior: Job?
        synchronized(candadoEstado) {
            generacionActiva++
            canalActual = null
            trabajoAnterior = trabajoChat
            trabajoChat = null
        }
        trabajoAnterior?.cancel()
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

    private fun esGeneracionVigente(generacion: Long): Boolean =
        synchronized(candadoEstado) { generacion == generacionActiva }

    private fun publicarEstadoSiVigente(generacion: Long, nuevoEstado: EstadoChat) {
        synchronized(candadoEstado) {
            if (generacion == generacionActiva) {
                _estado.value = nuevoEstado
            }
        }
    }

    private suspend fun CoroutineScope.ejecutarSesionCanal(
        generacion: Long,
        canal: String,
    ) {
        val sesion = SesionChat(generacion = generacion, scope = this)
        val eventos = Channel<EventoChat>(Channel.UNLIMITED)
        val recolector = launch {
            try {
                fuenteEventos(canal).collect { evento ->
                    eventos.send(evento)
                }
            } finally {
                eventos.close()
            }
        }

        try {
            var abierto = true
            while (abierto && esGeneracionVigente(generacion)) {
                select<Unit> {
                    eventos.onReceiveCatching { resultado ->
                        val evento = resultado.getOrNull()
                        if (evento == null) {
                            abierto = false
                        } else if (esGeneracionVigente(generacion)) {
                            sesion.procesarEvento(evento)
                        }
                    }
                    sesion.ticks.onReceive { token ->
                        if (esGeneracionVigente(generacion)) {
                            sesion.alVencerVentana(token)
                        }
                    }
                }
            }
            if (!abierto && esGeneracionVigente(generacion)) {
                sesion.vaciarPendientesAlCerrar()
            }
        } finally {
            sesion.limpiar()
            recolector.cancel()
            eventos.close()
        }
    }

    private inner class SesionChat(
        private val generacion: Long,
        private val scope: CoroutineScope,
    ) {
        val ticks = Channel<Long>(Channel.CONFLATED)

        private val bufferMensajes = ArrayDeque<MensajeChat>(maxMensajes.coerceAtLeast(0))
        private val idsVisibles = HashSet<String>((maxMensajes * 2).coerceAtLeast(16))
        private var estadoLocal: EstadoChat = EstadoChat.Conectando
        private var hayPendientes = false
        private var enVentanaDeTanda = false
        private var tokenVentana = 0L
        private var trabajoVentana: Job? = null
        private var contadorIdLocal = 0L
        private var historialRecibido = false
        private val borrados = BorradosRecordados()
        private var idFilaSanciones: String? = null
        private val sancionados = HashSet<String>()

        fun procesarEvento(evento: EventoChat) {
            when (evento) {
                EventoChat.Conectando -> {
                    hayPendientes = false
                    cancelarVentana()
                    val nuevoEstado = if (bufferMensajes.isEmpty()) {
                        EstadoChat.Conectando
                    } else {
                        val instantanea = tomarInstantanea()
                        EstadoChat.Reconectando(
                            enMs = 0L,
                            mensajes = instantanea.mensajes,
                            tramos = instantanea.tramos,
                        )
                    }
                    publicar(nuevoEstado)
                }

                EventoChat.Conectado -> {
                    val habiaPendientes = hayPendientes
                    hayPendientes = false
                    if (habiaPendientes && intervaloTandaMs > 0L) {
                        programarVentana()
                    }
                    val instantanea = tomarInstantanea()
                    publicar(
                        EstadoChat.Conectado(
                            mensajes = instantanea.mensajes,
                            tramos = instantanea.tramos,
                        ),
                    )
                }

                is EventoChat.Mensaje -> {
                    if (maxMensajes <= 0) return
                    val mensajeNormalizado = normalizarId(evento.mensaje)
                    if (mensajeNormalizado.id in idsVisibles) return
                    if (!sumarASancionAnterior(mensajeNormalizado)) {
                        agregarAlFinal(mensajeNormalizado)
                    }

                    if (!enVentanaDeTanda || intervaloTandaMs <= 0L) {
                        hayPendientes = false
                        val instantanea = tomarInstantanea()
                        publicar(
                            EstadoChat.Conectado(
                                mensajes = instantanea.mensajes,
                                tramos = instantanea.tramos,
                            ),
                        )
                        if (intervaloTandaMs > 0L) {
                            programarVentana()
                        }
                    } else {
                        hayPendientes = true
                    }
                }

                is EventoChat.Historial -> aplicarHistorial(evento.mensajes)

                is EventoChat.Recuperados -> aplicarRecuperados(evento)

                is EventoChat.Borrado -> {
                    borrados.anotar(evento)
                    // Si no borra nada, los pendientes esperan a su tanda: una oleada de expulsiones
                    // no debe publicar una vez por expulsión.
                    if (!aplicarBorrado(evento)) return

                    if (hayPendientes) {
                        hayPendientes = false
                        val instantanea = tomarInstantanea()
                        publicar(
                            EstadoChat.Conectado(
                                mensajes = instantanea.mensajes,
                                tramos = instantanea.tramos,
                            ),
                        )
                        if (intervaloTandaMs > 0L) {
                            programarVentana()
                        }
                    } else {
                        publicarMensajesSinCambiarConexion()
                    }
                }

                is EventoChat.Desconectado -> {
                    hayPendientes = false
                    cancelarVentana()
                    val instantanea = tomarInstantanea()
                    publicar(
                        EstadoChat.Reconectando(
                            enMs = evento.reintentoEnMs,
                            mensajes = instantanea.mensajes,
                            tramos = instantanea.tramos,
                        ),
                    )
                }
            }
        }

        private fun agregarAlFinal(mensaje: MensajeChat) {
            if (bufferMensajes.size >= maxMensajes) {
                idsVisibles.remove(bufferMensajes.removeFirst().id)
            }
            bufferMensajes.addLast(mensaje)
            idsVisibles.add(mensaje.id)
        }

        /**
         * Si lo último del chat es otra sanción del mismo tipo, la junta en su fila. Conserva su id:
         * la fila cambia de texto en su sitio en vez de salir y volver a entrar.
         */
        private fun sumarASancionAnterior(mensaje: MensajeChat): Boolean {
            val sancion = mensaje.aviso as? AvisoChat.Sancion ?: return false
            val fila = bufferMensajes.lastOrNull() ?: return false
            val anterior = fila.aviso as? AvisoChat.Sancion ?: return false
            if ((sancion.segundos == null) != (anterior.segundos == null)) return false

            if (idFilaSanciones != fila.id) {
                idFilaSanciones = fila.id
                sancionados.clear()
                sancionados.add(fila.loginParaBorrar())
            }
            sancionados.add(mensaje.loginParaBorrar())
            bufferMensajes[bufferMensajes.lastIndex] = mensaje.copy(
                id = fila.id,
                aviso = sancion.copy(otros = sancionados.size - 1),
            )
            return true
        }

        fun alVencerVentana(token: Long) {
            if (token != tokenVentana) return
            trabajoVentana = null
            if (hayPendientes) {
                hayPendientes = false
                val instantanea = tomarInstantanea()
                publicar(
                    EstadoChat.Conectado(
                        mensajes = instantanea.mensajes,
                        tramos = instantanea.tramos,
                    ),
                )
                programarVentana()
            } else {
                enVentanaDeTanda = false
            }
        }

        fun vaciarPendientesAlCerrar() {
            if (!hayPendientes) return
            hayPendientes = false
            cancelarVentana()
            val instantanea = tomarInstantanea()
            publicar(
                EstadoChat.Conectado(
                    mensajes = instantanea.mensajes,
                    tramos = instantanea.tramos,
                ),
            )
        }

        fun limpiar() {
            cancelarVentana()
            ticks.close()
        }

        private fun programarVentana() {
            trabajoVentana?.cancel()
            val token = ++tokenVentana
            enVentanaDeTanda = true
            trabajoVentana = scope.launch {
                delay(intervaloTandaMs)
                ticks.trySend(token)
            }
        }

        private fun cancelarVentana() {
            trabajoVentana?.cancel()
            trabajoVentana = null
            tokenVentana++
            enVentanaDeTanda = false
        }

        private fun publicar(nuevoEstado: EstadoChat) {
            estadoLocal = nuevoEstado
            publicarEstadoSiVigente(generacion, nuevoEstado)
        }

        private fun publicarMensajesSinCambiarConexion() {
            when (val estadoPrevio = estadoLocal) {
                is EstadoChat.Reconectando -> {
                    val instantanea = tomarInstantanea()
                    publicar(
                        EstadoChat.Reconectando(
                            enMs = estadoPrevio.enMs,
                            mensajes = instantanea.mensajes,
                            tramos = instantanea.tramos,
                        ),
                    )
                }

                is EstadoChat.Conectado -> {
                    val instantanea = tomarInstantanea()
                    publicar(
                        EstadoChat.Conectado(
                            mensajes = instantanea.mensajes,
                            tramos = instantanea.tramos,
                        ),
                    )
                }

                EstadoChat.Conectando -> Unit
            }
        }

        private fun tomarInstantanea(): InstantaneaChat {
            if (bufferMensajes.isEmpty()) {
                return InstantaneaChat(emptyList(), TramosChat.VACIO)
            }
            val lista = ArrayList<MensajeChat>(bufferMensajes)
            return InstantaneaChat(
                mensajes = lista,
                tramos = repartirTramosChat(lista),
            )
        }

        private fun aplicarHistorial(historial: List<MensajeChat>) {
            var historialAgrego = false
            if (!historialRecibido) {
                historialRecibido = true
                val idsHistorialVistos = HashSet<String>(historial.size)
                val previos = historial.filter { mensaje ->
                    mensaje.id.isNotBlank() &&
                        !borrados.incluye(mensaje) &&
                        mensaje.id !in idsVisibles &&
                        idsHistorialVistos.add(mensaje.id)
                }

                val espacioLibre = (maxMensajes - bufferMensajes.size).coerceAtLeast(0)
                if (espacioLibre > 0 && previos.isNotEmpty()) {
                    val inicio = (previos.size - espacioLibre).coerceAtLeast(0)
                    for (i in previos.lastIndex downTo inicio) {
                        val mensaje = previos[i]
                        bufferMensajes.addFirst(mensaje)
                        idsVisibles.add(mensaje.id)
                    }
                    historialAgrego = true
                }
            }
            publicarTrasHistorial(historialAgrego)
        }

        /** Rellena el hueco de un corte sin mover ni repetir lo que ya se veía. */
        private fun aplicarRecuperados(evento: EventoChat.Recuperados) {
            var cambio = bufferMensajes.removeAll { it.id in evento.idsBorrados }
            idsVisibles.removeAll(evento.idsBorrados)

            evento.mensajes
                .filter { it.id.isNotBlank() && it.id !in evento.idsBorrados && !borrados.incluye(it) }
                .sortedBy { it.enviadoEnMs }
                .forEach { if (insertarPorHora(it)) cambio = true }
            publicarTrasHistorial(cambio)
        }

        /** Sin hora no se sabe dónde va, y se deja fuera. */
        private fun insertarPorHora(mensaje: MensajeChat): Boolean {
            val horaMs = mensaje.enviadoEnMs ?: return false
            if (mensaje.id in idsVisibles) return false
            val indice = bufferMensajes.indexOfLast { (it.enviadoEnMs ?: Long.MAX_VALUE) <= horaMs } + 1
            val estaLleno = bufferMensajes.size >= maxMensajes
            if (indice == 0 && estaLleno) return false

            // El separador «Mensajes nuevos» parte la lista en dos: tras un mensaje en directo ya no
            // puede ir uno marcado como histórico
            val hayDirectoAntes = (0 until indice).any { !bufferMensajes[it].esHistorico }
            bufferMensajes.add(indice, mensaje.copy(esHistorico = !hayDirectoAntes))
            idsVisibles.add(mensaje.id)
            if (estaLleno) idsVisibles.remove(bufferMensajes.removeFirst().id)
            return true
        }

        private fun publicarTrasHistorial(cambio: Boolean) {
            if (hayPendientes) {
                hayPendientes = false
                val instantanea = tomarInstantanea()
                publicar(
                    EstadoChat.Conectado(
                        mensajes = instantanea.mensajes,
                        tramos = instantanea.tramos,
                    ),
                )
                if (intervaloTandaMs > 0L) {
                    programarVentana()
                }
            } else if (cambio) {
                publicarMensajesSinCambiarConexion()
            }
        }

        private fun normalizarId(mensaje: MensajeChat): MensajeChat {
            if (mensaje.id.isNotBlank()) return mensaje
            contadorIdLocal++
            return mensaje.copy(id = "local-$contadorIdLocal")
        }

        private fun aplicarBorrado(borrado: EventoChat.Borrado): Boolean {
            if (bufferMensajes.isEmpty()) return false
            val idObjetivo = borrado.idMensaje?.takeIf { it.isNotBlank() }
            if (idObjetivo != null) {
                if (!idsVisibles.remove(idObjetivo)) return false
                val indice = bufferMensajes.indexOfFirst { it.id == idObjetivo }
                if (indice >= 0) {
                    bufferMensajes.removeAt(indice)
                    return true
                }
                return false
            }
            val usuarioObjetivo = borrado.usuario?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()
            if (usuarioObjetivo != null) {
                return bufferMensajes.removeAll { mensaje ->
                    // Una fila que junta a varios no es solo de la última persona que nombra
                    val juntaAVarios = ((mensaje.aviso as? AvisoChat.Sancion)?.otros ?: 0) > 0
                    val coincide = !juntaAVarios && mensaje.loginParaBorrar() == usuarioObjetivo
                    if (coincide) {
                        idsVisibles.remove(mensaje.id)
                    }
                    coincide
                }
            }
            bufferMensajes.clear()
            idsVisibles.clear()
            return true
        }
    }

    companion object {
        const val MAX_MENSAJES_VISIBLES = 150
        const val INTERVALO_TANDA_MS = 150L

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
