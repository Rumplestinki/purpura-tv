package dev.purpura.tv.datos.chat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class ClienteChatTwitch(
    cliente: OkHttpClient,
    private val credenciales: suspend () -> CredencialesChat?,
    private val emotes: ProveedorEmotes,
    private val historial: HistorialChat? = null,
    private val urlIrc: String = URL_IRC_TWITCH,
    private val esperarReintento: suspend (Long) -> Unit = { delay(it) },
    private val dispatcherIo: CoroutineDispatcher = Dispatchers.IO,
    private val generadorAnonimo: () -> Int = { Random.nextInt(MIN_ANONIMO, MAX_ANONIMO_EXCLUSIVO) },
    private val insignias: ProveedorInsignias? = null,
    private val bits: ProveedorBits? = null,
    /** Login de la sesión, leído en cada mensaje por si cambia la cuenta. */
    private val miLogin: () -> String? = { null },
    intervaloPingMs: Long = INTERVALO_PING_MS,
    private val esperaTrasCorteMs: Long = ESPERA_TRAS_CORTE_MS,
) {
    /**
     * Sin pings, una conexión que muere sin avisar deja el chat congelado: OkHttp no pone límite de
     * lectura a un WebSocket. Si Twitch no contesta a un ping, falla y se reconecta.
     */
    private val clienteSocket = cliente.newBuilder()
        .pingInterval(intervaloPingMs, TimeUnit.MILLISECONDS)
        .build()

    private sealed interface EventoSocket {
        data object Abierto : EventoSocket
        data class Lineas(val lineas: List<String>) : EventoSocket
        data object Cerrado : EventoSocket
    }

    fun mensajes(canalLogin: String): Flow<EventoChat> = channelFlow {
        val canal = canalLogin.trim().removePrefix("#").lowercase()
        require(canal.isNotEmpty()) { "El canal de chat no puede estar vacío" }

        insignias?.limpiarCanal()
        bits?.limpiarCanal()

        var trabajoEmotesGlobales: Job? = null

        // Solo baja las fuentes que falten; el chat sigue funcionando aunque fallen
        fun iniciarCargaEmotesGlobales() {
            trabajoEmotesGlobales?.cancel()
            trabajoEmotesGlobales = launch(dispatcherIo) {
                cargarConReintentos { emotes.cargarGlobales().huboFalloPasajero }
            }
        }

        iniciarCargaEmotesGlobales()

        if (insignias != null) {
            launch(dispatcherIo) {
                try {
                    insignias.cargarGlobales()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // El chat sigue funcionando aunque fallen las insignias globales
                }
            }
        }

        val primerIntentoEmotesCanal = CompletableDeferred<Unit>()
        val primerIntentoBitsCanal = CompletableDeferred<Unit>()
        if (bits == null) primerIntentoBitsCanal.complete(Unit)

        // Compartido con el historial: un grupo visto allí también vale para los regalos en vivo
        val filtroRegalos = FiltroRegalosMultiples()

        // Varios cortes seguidos se quedan en una sola petición
        val reconexiones = Channel<Unit>(Channel.CONFLATED)

        if (historial != null) {
            launch(dispatcherIo) {
                // Si el canal se acaba de pedir, llega la misma respuesta: hay que ponerla al día
                val respuestaRepetida = historial.esperaParaPedir(canal) > 0L
                cargarHistorial(
                    historial,
                    canal,
                    primerIntentoEmotesCanal,
                    primerIntentoBitsCanal,
                    filtroRegalos,
                )
                if (respuestaRepetida) reconexiones.trySend(Unit)
                for (reconexion in reconexiones) {
                    recuperarMensajes(historial, canal, filtroRegalos)
                }
            }
        }

        var indiceBackoff = 0
        var ultimoRoomIdCargado: String? = null
        var ultimoRoomIdConocido: String? = null
        var trabajoEmotesCanal: Job? = null
        var trabajoInsigniasCanal: Job? = null
        var trabajoBitsCanal: Job? = null
        var intentoActivoEmotes: Job? = null
        var roomIdEmotesEnCurso: String? = null
        var forzarAnonimo = false
        var yaSeConectoAntes = false

        fun iniciarCargaInsigniasCanal(roomId: String) {
            val proveedor = insignias ?: return
            trabajoInsigniasCanal?.cancel()
            trabajoInsigniasCanal = launch(dispatcherIo) {
                // Las insignias nunca retrasan ni cortan el chat
                cargarConReintentos {
                    val falloGlobales = proveedor.cargarGlobales()
                    val falloCanal = proveedor.cargarCanal(roomId)
                    falloGlobales || falloCanal
                }
            }
        }

        fun iniciarCargaBitsCanal(roomId: String) {
            val proveedor = bits ?: run {
                primerIntentoBitsCanal.complete(Unit)
                return
            }
            trabajoBitsCanal?.cancel()
            trabajoBitsCanal = launch(dispatcherIo) {
                try {
                    proveedor.cargarCanal(roomId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Los bits nunca retrasan ni cortan el chat; el texto queda como llegó
                } finally {
                    primerIntentoBitsCanal.complete(Unit)
                }
            }
        }

        suspend fun iniciarCargaEmotesCanal(roomId: String, esperarHastaLimite: Boolean) {
            if (roomId == ultimoRoomIdCargado) return
            if (intentoActivoEmotes?.isActive == true && roomIdEmotesEnCurso == roomId) return

            trabajoEmotesCanal?.cancel()
            roomIdEmotesEnCurso = roomId
            val primerIntentoTerminado = CompletableDeferred<Unit>()

            trabajoEmotesCanal = launch {
                val trabajoActual = currentCoroutineContext()[Job]
                intentoActivoEmotes = trabajoActual
                val falloInicial = try {
                    cargarEmotesCanalSeguro(roomId)
                } finally {
                    if (intentoActivoEmotes === trabajoActual) {
                        intentoActivoEmotes = null
                    }
                    primerIntentoTerminado.complete(Unit)
                    primerIntentoEmotesCanal.complete(Unit)
                }

                if (!falloInicial) {
                    ultimoRoomIdCargado = roomId
                    return@launch
                }

                for (esperaMs in REINTENTOS_CARGA_MS) {
                    delay(esperaMs)
                    if (ultimoRoomIdCargado == roomId) return@launch
                    intentoActivoEmotes = trabajoActual
                    val falloReintento = try {
                        cargarEmotesCanalSeguro(roomId)
                    } finally {
                        if (intentoActivoEmotes === trabajoActual) {
                            intentoActivoEmotes = null
                        }
                    }
                    if (!falloReintento) {
                        ultimoRoomIdCargado = roomId
                        return@launch
                    }
                }
            }

            if (esperarHastaLimite) {
                withTimeoutOrNull(ESPERA_MAX_EMOTES_CANAL_MS) {
                    primerIntentoTerminado.await()
                }
            }
        }

        while (currentCoroutineContext().isActive) {
            send(EventoChat.Conectando)

            var errorCredenciales = false
            val credencialesActuales = if (forzarAnonimo) {
                null
            } else {
                try {
                    credenciales()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    errorCredenciales = true
                    null
                }
            }

            var reintentarComoAnonimo = false

            if (!errorCredenciales) {
                val eventosSocket = Channel<EventoSocket>(Channel.UNLIMITED)
                val peticion = Request.Builder().url(urlIrc).build()
                val listener = object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        enviarHandshake(webSocket, canal, credencialesActuales)
                        eventosSocket.trySend(EventoSocket.Abierto)
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val lineas = dividirLineas(text)
                        if (lineas.isEmpty()) return
                        for (linea in lineas) {
                            if (linea.startsWith("PING", ignoreCase = true) ||
                                linea.contains(" PING", ignoreCase = true)
                            ) {
                                val ping = ParserIrc.parsear(linea) as? MensajeIrc.Ping
                                if (ping != null) {
                                    val respuestaPong = if (ping.payload != null) {
                                        "PONG :${ping.payload}"
                                    } else {
                                        "PONG"
                                    }
                                    webSocket.send(respuestaPong)
                                }
                            }
                        }
                        eventosSocket.trySend(EventoSocket.Lineas(lineas))
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(code, reason)
                        eventosSocket.trySend(EventoSocket.Cerrado)
                        eventosSocket.close()
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        eventosSocket.trySend(EventoSocket.Cerrado)
                        eventosSocket.close()
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        eventosSocket.trySend(EventoSocket.Cerrado)
                        eventosSocket.close()
                    }
                }

                val webSocket = clienteSocket.newWebSocket(peticion, listener)
                var solicitarCierreNormal = false

                try {
                    bucleSocket@ for (evento in eventosSocket) {
                        when (evento) {
                            EventoSocket.Abierto -> {
                                indiceBackoff = 0
                                send(EventoChat.Conectado)
                                val roomPendiente = ultimoRoomIdConocido
                                if (roomPendiente != null && roomPendiente != ultimoRoomIdCargado) {
                                    iniciarCargaEmotesCanal(
                                        roomId = roomPendiente,
                                        esperarHastaLimite = false,
                                    )
                                }
                                if (yaSeConectoAntes) {
                                    reconexiones.trySend(Unit)
                                    iniciarCargaEmotesGlobales()
                                    if (roomPendiente != null) {
                                        iniciarCargaInsigniasCanal(roomPendiente)
                                        iniciarCargaBitsCanal(roomPendiente)
                                    } else if (insignias != null) {
                                        launch(dispatcherIo) {
                                            try {
                                                insignias.cargarGlobales()
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (_: Exception) {
                                                // En silencio; se reintenta en la siguiente conexión
                                            }
                                        }
                                    }
                                }
                                yaSeConectoAntes = true
                            }
                            is EventoSocket.Lineas -> {
                                for (linea in evento.lineas) {
                                    when (val mensaje = ParserIrc.parsear(linea, emotes::buscar, ::buscarBits, miLogin())) {
                                        is MensajeIrc.PrivMsg -> {
                                            send(EventoChat.Mensaje(mensaje.mensaje))
                                        }
                                        is MensajeIrc.UserNotice -> {
                                            if (filtroRegalos.debeEmitir(mensaje)) {
                                                send(EventoChat.Mensaje(mensaje.mensaje))
                                            }
                                        }
                                        is MensajeIrc.ClearMsg -> {
                                            send(
                                                EventoChat.Borrado(
                                                    idMensaje = mensaje.idMensaje,
                                                    usuario = mensaje.usuario,
                                                ),
                                            )
                                        }
                                        is MensajeIrc.ClearChat -> {
                                            send(
                                                EventoChat.Borrado(
                                                    idMensaje = null,
                                                    usuario = mensaje.usuario,
                                                    enviadoEnMs = mensaje.enviadoEnMs,
                                                ),
                                            )
                                            send(EventoChat.Mensaje(mensaje.aMensajeAviso()))
                                        }
                                        is MensajeIrc.RoomState -> {
                                            val roomId = mensaje.roomId
                                            if (!roomId.isNullOrBlank()) {
                                                ultimoRoomIdConocido = roomId
                                                iniciarCargaInsigniasCanal(roomId)
                                                iniciarCargaBitsCanal(roomId)
                                                iniciarCargaEmotesCanal(
                                                    roomId = roomId,
                                                    esperarHastaLimite = true,
                                                )
                                            }
                                        }
                                        MensajeIrc.Reconnect -> {
                                            solicitarCierreNormal = true
                                            break@bucleSocket
                                        }
                                        is MensajeIrc.Notice -> {
                                            if (!forzarAnonimo &&
                                                credencialesActuales != null &&
                                                esFalloAutenticacion(mensaje)
                                            ) {
                                                forzarAnonimo = true
                                                reintentarComoAnonimo = true
                                                solicitarCierreNormal = true
                                                break@bucleSocket
                                            }
                                        }
                                        is MensajeIrc.Ping,
                                        is MensajeIrc.Otro,
                                        null,
                                        -> Unit
                                    }
                                }
                            }
                            EventoSocket.Cerrado -> break@bucleSocket
                        }
                    }
                } finally {
                    val motivo = if (solicitarCierreNormal) "Reconnect" else "Cierre"
                    webSocket.close(CODIGO_CIERRE_NORMAL, motivo)
                    eventosSocket.close()
                }
            }

            if (!currentCoroutineContext().isActive) break

            if (reintentarComoAnonimo) {
                continue
            }

            val esperaMs = BACKOFF_REINTENTO_MS[indiceBackoff.coerceAtMost(BACKOFF_REINTENTO_MS.lastIndex)]
            if (indiceBackoff < BACKOFF_REINTENTO_MS.lastIndex) {
                indiceBackoff++
            }
            send(EventoChat.Desconectado(reintentoEnMs = esperaMs))
            esperarReintento(esperaMs)
        }
    }

    private suspend fun ProducerScope<EventoChat>.cargarHistorial(
        historial: HistorialChat,
        canal: String,
        primerIntentoEmotesCanal: CompletableDeferred<Unit>,
        primerIntentoBitsCanal: CompletableDeferred<Unit>,
        filtroRegalos: FiltroRegalosMultiples,
    ) {
        val lineas = try {
            historial.cargar(canal)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (lineas.isEmpty()) {
            // Se avisa igualmente para que el ViewModel deje de esperar el historial
            send(EventoChat.Historial(emptyList()))
            return
        }

        // Se anotan ya los grupos: mientras se esperan los emotes siguen llegando regalos en vivo
        HistorialChat.parsearLineas(lineas, filtroRegalos = filtroRegalos)

        esperarPrimerosIntentos(primerIntentoEmotesCanal, primerIntentoBitsCanal)

        val mensajes = HistorialChat.parsearLineas(
            lineas,
            emotes::buscar,
            ::buscarBits,
            miLogin(),
            filtroRegalos,
        )
        send(EventoChat.Historial(mensajes))
    }

    /** Pide lo que se dijo durante un corte. Si falla no se avisa: el chat sigue igual. */
    private suspend fun ProducerScope<EventoChat>.recuperarMensajes(
        historial: HistorialChat,
        canal: String,
        filtroRegalos: FiltroRegalosMultiples,
    ) {
        var esperaMs = maxOf(esperaTrasCorteMs, historial.esperaParaPedir(canal))
        while (esperaMs > 0L) {
            delay(esperaMs)
            esperaMs = historial.esperaParaPedir(canal)
        }
        val lineas = historial.cargar(canal, trasUnCorte = true)
        if (lineas.isEmpty()) return
        send(
            EventoChat.Recuperados(
                mensajes = HistorialChat.parsearLineas(
                    lineas,
                    emotes::buscar,
                    ::buscarBits,
                    miLogin(),
                    filtroRegalos,
                ),
                idsBorrados = HistorialChat.idsModerados(lineas),
            ),
        )
    }

    private fun buscarBits(palabra: String): Segmento.Bits? = bits?.buscar(palabra)

    private suspend fun cargarEmotesCanalSeguro(roomId: String): Boolean =
        withContext(dispatcherIo) {
            huboFallo { emotes.cargarCanal(roomId).huboFalloPasajero }
        }

    /** Repite [cargar] con las esperas de [REINTENTOS_CARGA_MS] mientras diga que hubo un fallo pasajero. */
    private suspend fun cargarConReintentos(cargar: suspend () -> Boolean) {
        if (!huboFallo(cargar)) return
        for (esperaMs in REINTENTOS_CARGA_MS) {
            delay(esperaMs)
            if (!huboFallo(cargar)) return
        }
    }

    private suspend fun huboFallo(cargar: suspend () -> Boolean): Boolean = try {
        cargar()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        true
    }

    private fun esFalloAutenticacion(notice: MensajeIrc.Notice): Boolean {
        if (notice.canal != null) return false
        val texto = notice.texto.lowercase()
        return texto.contains("login authentication failed") ||
            texto.contains("improperly formatted auth") ||
            texto.contains("login unsuccessful")
    }

    private fun enviarHandshake(
        webSocket: WebSocket,
        canal: String,
        credenciales: CredencialesChat?,
    ) {
        webSocket.send(CAP_REQ)
        val loginValido = credenciales?.login?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val tokenValido = credenciales?.accessToken?.trim()?.removePrefix("oauth:")?.takeIf { it.isNotEmpty() }
        if (loginValido != null && tokenValido != null) {
            webSocket.send("PASS oauth:$tokenValido")
            webSocket.send("NICK $loginValido")
        } else {
            val sufijo = generadorAnonimo().coerceIn(MIN_ANONIMO, MAX_ANONIMO_EXCLUSIVO - 1)
            webSocket.send("NICK justinfan$sufijo")
        }
        webSocket.send("JOIN #$canal")
    }

    private fun dividirLineas(texto: String): List<String> {
        if (texto.isEmpty()) return emptyList()
        return texto
            .split('\n')
            .map { it.trimEnd('\r') }
            .filter { it.isNotEmpty() }
    }

    companion object {
        const val URL_IRC_TWITCH = "wss://irc-ws.chat.twitch.tv:443"
        private const val CAP_REQ = "CAP REQ :twitch.tv/tags twitch.tv/commands"
        private const val CODIGO_CIERRE_NORMAL = 1000
        private const val INTERVALO_PING_MS = 30_000L
        private const val MIN_ANONIMO = 10_000
        private const val MAX_ANONIMO_EXCLUSIVO = 100_000

        /** Da tiempo a entrar en el canal y a que el servicio anote lo último que se dijo. */
        private const val ESPERA_TRAS_CORTE_MS = 3_000L
        internal const val ESPERA_MAX_EMOTES_CANAL_MS = 2_500L
        internal const val ESPERA_MAX_EMOTES_HISTORIAL_MS = 4_000L

        /** Espera los dos primeros intentos con un único límite, para no sumar esperas. */
        internal suspend fun esperarPrimerosIntentos(
            emotes: Deferred<Unit>,
            bits: Deferred<Unit>,
        ) {
            withTimeoutOrNull(ESPERA_MAX_EMOTES_HISTORIAL_MS) {
                emotes.await()
                bits.await()
            }
        }
        /** Esperas entre intentos de cargar emotes e insignias tras un fallo pasajero. */
        internal val REINTENTOS_CARGA_MS = longArrayOf(
            10_000L,
            60_000L,
        )
        internal val BACKOFF_REINTENTO_MS = longArrayOf(
            1_000L,
            2_000L,
            4_000L,
            8_000L,
            16_000L,
            30_000L,
        )
    }
}
