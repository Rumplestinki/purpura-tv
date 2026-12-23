package dev.purpura.tv.datos.auth

import kotlinx.coroutines.CompletableDeferred
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Twitch simulado (sesión y Helix): una cola de respuestas por ruta; la última se repite. */
internal class TwitchDePrueba {
    sealed interface Respuesta {
        data class Http(val codigo: Int, val cuerpo: String = "{}") : Respuesta
        data object SinRed : Respuesta
    }

    /** Deja una petición en vuelo hasta que se llame a [soltar]. */
    class Compuerta {
        val entrada = CompletableDeferred<Unit>()
        private val salida = CountDownLatch(1)

        fun soltar() = salida.countDown()

        internal fun pasar() {
            entrada.complete(Unit)
            salida.await(10, TimeUnit.SECONDS)
        }
    }

    private val colas = ConcurrentHashMap<String, ConcurrentLinkedQueue<Respuesta>>()
    private val compuertas = ConcurrentHashMap<String, Compuerta>()
    private val peticiones = CopyOnWriteArrayList<String>()

    /** Token al que Helix contesta siempre 401. */
    @Volatile var rechazadoEnHelix: String? = null

    val http: OkHttpClient = OkHttpClient.Builder().addInterceptor(interceptor()).build()

    fun responder(ruta: String, vararg respuestas: Respuesta) {
        colas[ruta] = ConcurrentLinkedQueue(respuestas.toList())
    }

    fun retener(ruta: String): Compuerta = Compuerta().also { compuertas[ruta] = it }

    fun veces(ruta: String): Int = peticiones.count { it == ruta }

    fun cliente(esperar: suspend (Long) -> Unit) = ClienteDeviceCode(
        cliente = http,
        clientId = CLIENTE,
        baseId = "http://twitch.prueba/".toHttpUrl(),
        esperar = esperar,
    )

    private fun siguiente(ruta: String): Respuesta {
        val cola = checkNotNull(colas[ruta]) { "Petición inesperada: $ruta" }
        return checkNotNull(if (cola.size > 1) cola.poll() else cola.peek())
    }

    private fun interceptor() = Interceptor { cadena ->
        val solicitud = cadena.request()
        val ruta = solicitud.url.encodedPath
        peticiones += ruta
        compuertas.remove(ruta)?.pasar()
        val respuesta = if (solicitud.header("Authorization") == "Bearer $rechazadoEnHelix") {
            RECHAZADO
        } else {
            siguiente(ruta)
        }
        when (respuesta) {
            Respuesta.SinRed -> throw IOException("sin red")
            is Respuesta.Http -> Response.Builder()
                .request(solicitud)
                .protocol(Protocol.HTTP_1_1)
                .code(respuesta.codigo)
                .message("simulada")
                .body(respuesta.cuerpo.toResponseBody("application/json".toMediaType()))
                .build()
        }
    }

    companion object {
        const val CLIENTE = "client-prueba"
        const val CODIGO = "/oauth2/device"
        const val TOKEN = "/oauth2/token"
        const val VALIDAR = "/oauth2/validate"
        const val ACCESO_VIEJO = "acceso-viejo-prueba"
        const val ACCESO_NUEVO = "acceso-nuevo-prueba"

        val TOKENS_VIEJOS = Tokens(ACCESO_VIEJO, "refresco-viejo-prueba", 14_400, GestorSesion.SCOPES_POR_DEFECTO)
        val TOKENS_NUEVOS = Tokens(ACCESO_NUEVO, "refresco-nuevo-prueba", 14_400, GestorSesion.SCOPES_POR_DEFECTO)

        val RECHAZADO = Respuesta.Http(401)
        val VALIDO = Respuesta.Http(
            200,
            """{"client_id":"c","login":"usuario_prueba","user_id":"12345678","expires_in":14400,
                "scopes":["user:read:follows","chat:read","user:write:chat"]}""",
        )
        val TOKENS_OK = Respuesta.Http(
            200,
            """{"access_token":"${TOKENS_NUEVOS.access}","refresh_token":"${TOKENS_NUEVOS.refresh}",
                "expires_in":14400,"scope":["user:read:follows","chat:read","user:write:chat"],
                "token_type":"bearer"}""",
        )
        val CODIGO_OK = Respuesta.Http(
            200,
            """{"device_code":"dc","expires_in":1800,"interval":5,"user_code":"ABCD-EFGH",
                "verification_uri":"https://www.twitch.tv/activate"}""",
        )
        val PENDIENTE = Respuesta.Http(400, """{"status":400,"message":"authorization_pending"}""")
    }
}
