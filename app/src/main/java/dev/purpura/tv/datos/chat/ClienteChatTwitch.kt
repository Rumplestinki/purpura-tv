package dev.purpura.tv.datos.chat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlin.random.Random

class ClienteChatTwitch(
    private val cliente: OkHttpClient,
    private val credenciales: suspend () -> CredencialesChat?,
    private val emotes: ProveedorEmotes,
    private val urlIrc: String = URL_IRC_TWITCH,
    private val esperarReintento: suspend (Long) -> Unit = { delay(it) },
    private val dispatcherIo: CoroutineDispatcher = Dispatchers.IO,
    private val generadorAnonimo: () -> Int = { Random.nextInt(MIN_ANONIMO, MAX_ANONIMO_EXCLUSIVO) },
) {
    private sealed interface EventoSocket {
        data object Abierto : EventoSocket
        data class Lineas(val lineas: List<String>) : EventoSocket
        data object Cerrado : EventoSocket
    }

    fun mensajes(canalLogin: String): Flow<EventoChat> = channelFlow {
        val canal = canalLogin.trim().removePrefix("#").lowercase()
        require(canal.isNotEmpty()) { "El canal de chat no puede estar vacío" }

        launch(dispatcherIo) {
            try {
                emotes.cargarGlobales()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // El chat sigue funcionando aunque fallen los emotes globales
            }
        }

        var indiceBackoff = 0
        var ultimoRoomIdCargado: String? = null
        var forzarAnonimo = false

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

                val webSocket = cliente.newWebSocket(peticion, listener)
                var solicitarCierreNormal = false

                try {
                    bucleSocket@ for (evento in eventosSocket) {
                        when (evento) {
                            EventoSocket.Abierto -> {
                                indiceBackoff = 0
                                send(EventoChat.Conectado)
                            }
                            is EventoSocket.Lineas -> {
                                for (linea in evento.lineas) {
                                    when (val mensaje = ParserIrc.parsear(linea, emotes::buscar)) {
                                        is MensajeIrc.PrivMsg -> {
                                            send(EventoChat.Mensaje(mensaje.mensaje))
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
                                                ),
                                            )
                                        }
                                        is MensajeIrc.RoomState -> {
                                            val roomId = mensaje.roomId
                                            if (!roomId.isNullOrBlank() && roomId != ultimoRoomIdCargado) {
                                                ultimoRoomIdCargado = roomId
                                                val cargaCanal = launch(dispatcherIo) {
                                                    try {
                                                        emotes.cargarCanal(roomId)
                                                    } catch (e: CancellationException) {
                                                        throw e
                                                    } catch (_: Exception) {
                                                        // El chat sigue funcionando aunque fallen los emotes de canal
                                                    }
                                                }
                                                withTimeoutOrNull(ESPERA_MAX_EMOTES_CANAL_MS) {
                                                    cargaCanal.join()
                                                }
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
        private const val MIN_ANONIMO = 10_000
        private const val MAX_ANONIMO_EXCLUSIVO = 100_000
        internal const val ESPERA_MAX_EMOTES_CANAL_MS = 2_500L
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
