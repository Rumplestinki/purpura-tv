package dev.purpura.tv.datos.chat

import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.seconds

class ClienteChatTwitchPingTest {

    /**
     * Acepta el WebSocket y después calla, como un router que se reinicia. MockWebServer no sirve
     * porque contesta los pings él solo.
     */
    private class ServidorMudo : AutoCloseable {
        private val servidor = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        private val abiertos = CopyOnWriteArrayList<Socket>()
        val url = "ws://${servidor.inetAddress.hostAddress}:${servidor.localPort}/"

        private val hilo = thread(isDaemon = true) {
            try {
                while (true) {
                    val socket = servidor.accept()
                    abiertos += socket
                    aceptarWebSocket(socket)
                }
            } catch (_: java.io.IOException) {
                // Se cerró al acabar la prueba
            }
        }

        private fun aceptarWebSocket(socket: Socket) {
            val cabeceras = socket.getInputStream().bufferedReader().let { lector ->
                generateSequence { lector.readLine() }.takeWhile { it.isNotEmpty() }.toList()
            }
            val clave = cabeceras.first { it.startsWith("Sec-WebSocket-Key:", ignoreCase = true) }
                .substringAfter(':').trim()
            val resumen = MessageDigest.getInstance("SHA-1").digest((clave + GUID_WEBSOCKET).toByteArray())
            val respuesta = "HTTP/1.1 101 Switching Protocols\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n" +
                "Sec-WebSocket-Accept: ${Base64.getEncoder().encodeToString(resumen)}\r\n\r\n"
            socket.getOutputStream().apply {
                write(respuesta.toByteArray())
                flush()
            }
        }

        override fun close() {
            servidor.close()
            abiertos.forEach { it.close() }
            hilo.join(1_000L)
        }
    }

    private val clienteHttp = OkHttpClient()

    @After
    fun limpiar() {
        clienteHttp.dispatcher.executorService.shutdown()
        clienteHttp.connectionPool.evictAll()
    }

    @Test
    fun siLaConexionMuereSinAvisarSeDesconectaYVuelveAConectar() = runTest(timeout = 15.seconds) {
        ServidorMudo().use { servidor ->
            val cliente = ClienteChatTwitch(
                cliente = clienteHttp,
                credenciales = { null },
                // Sin servidor de emotes: fallan enseguida y no influyen aquí
                emotes = ProveedorEmotes(
                    cliente = clienteHttp,
                    urlBase7Tv = "http://127.0.0.1:1",
                    urlBaseBttv = "http://127.0.0.1:1",
                    urlBaseFfz = "http://127.0.0.1:1",
                ),
                urlIrc = servidor.url,
                esperarReintento = {},
                intervaloPingMs = 200L,
            )

            val eventos = cliente.mensajes("canal").take(5).toList()

            assertEquals(
                listOf(
                    EventoChat.Conectando,
                    EventoChat.Conectado,
                    EventoChat.Desconectado(reintentoEnMs = 1_000L),
                    EventoChat.Conectando,
                    EventoChat.Conectado,
                ),
                eventos,
            )
        }
    }

    private companion object {
        const val GUID_WEBSOCKET = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
    }
}
