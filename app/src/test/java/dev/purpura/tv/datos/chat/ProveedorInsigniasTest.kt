package dev.purpura.tv.datos.chat

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.ClienteHelix
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ProveedorInsigniasTest {

    private lateinit var servidor: MockWebServer
    private lateinit var clienteHttp: OkHttpClient

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
        clienteHttp = OkHttpClient()
    }

    @After
    fun limpiar() {
        clienteHttp.dispatcher.executorService.shutdown()
        clienteHttp.connectionPool.evictAll()
        servidor.close()
    }

    private fun crearHelix(): ClienteHelix = ClienteHelix(
        cliente = clienteHttp,
        clientId = "client-id-prueba",
        baseHelix = servidor.url("/helix/"),
    )

    private fun estadoConectado() = EstadoSesion.Conectado(
        login = "espectador",
        userId = "42",
        puedeEscribir = true,
    )

    private fun jsonInsignias(vararg entradas: Triple<String, String, String>): String {
        val grupos = entradas.groupBy { it.first }
        val data = grupos.entries.joinToString(",") { (setId, versiones) ->
            val vers = versiones.joinToString(",") { (_, ver, url) ->
                """{"id":"$ver","image_url_2x":"$url"}"""
            }
            """{"set_id":"$setId","versions":[$vers]}"""
        }
        return """{"data":[$data]}"""
    }

    @Test
    fun globalesSeCarganUnaSolaVezYCanalPisaAGlobales() = runTest {
        val peticionesGlobales = AtomicInteger(0)
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/helix/chat/badges/global" -> {
                    peticionesGlobales.incrementAndGet()
                    MockResponse(
                        code = 200,
                        body = jsonInsignias(
                            Triple("moderator", "1", "https://static-cdn.jtvnw.net/badges/v1/mod-global/2"),
                            Triple("subscriber", "0", "https://static-cdn.jtvnw.net/badges/v1/sub-global/2"),
                        ),
                    )
                }
                "/helix/chat/badges" -> {
                    assertEquals("12345", request.url.queryParameter("broadcaster_id"))
                    MockResponse(
                        code = 200,
                        body = jsonInsignias(
                            Triple("subscriber", "0", "https://static-cdn.jtvnw.net/badges/v1/sub-canal-12345/2"),
                            Triple("subscriber", "12", "https://static-cdn.jtvnw.net/badges/v1/sub12-canal-12345/2"),
                        ),
                    )
                }
                else -> MockResponse(code = 404)
            }
        }

        val proveedor = ProveedorInsignias(
            clienteHelix = crearHelix(),
            estadoSesion = ::estadoConectado,
            tokenVigente = { "token-valido" },
        )

        proveedor.cargarGlobales()
        proveedor.cargarGlobales()
        assertEquals(1, peticionesGlobales.get())
        assertEquals(
            mapOf(
                "moderator/1" to "https://static-cdn.jtvnw.net/badges/v1/mod-global/2",
                "subscriber/0" to "https://static-cdn.jtvnw.net/badges/v1/sub-global/2",
            ),
            proveedor.insignias.value.urls,
        )

        proveedor.cargarCanal("12345")
        assertEquals(
            mapOf(
                "moderator/1" to "https://static-cdn.jtvnw.net/badges/v1/mod-global/2",
                "subscriber/0" to "https://static-cdn.jtvnw.net/badges/v1/sub-canal-12345/2",
                "subscriber/12" to "https://static-cdn.jtvnw.net/badges/v1/sub12-canal-12345/2",
            ),
            proveedor.insignias.value.urls,
        )
    }

    @Test
    fun cambiarDeCanalLimpiaLasInsigniasDelAnteriorAlMomento() = runTest {
        val enVueloCanal2 = CompletableDeferred<Unit>()
        val permitirCanal2 = CompletableDeferred<Unit>()
        var pausarSiguienteToken = false

        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/helix/chat/badges/global" -> MockResponse(
                    code = 200,
                    body = jsonInsignias(
                        Triple("moderator", "1", "https://static-cdn.jtvnw.net/badges/v1/mod-global/2"),
                    ),
                )
                "/helix/chat/badges" -> when (request.url.queryParameter("broadcaster_id")) {
                    "111" -> MockResponse(
                        code = 200,
                        body = jsonInsignias(
                            Triple("subscriber", "0", "https://static-cdn.jtvnw.net/badges/v1/sub-111/2"),
                        ),
                    )
                    "222" -> MockResponse(
                        code = 200,
                        body = jsonInsignias(
                            Triple("subscriber", "0", "https://static-cdn.jtvnw.net/badges/v1/sub-222/2"),
                        ),
                    )
                    else -> MockResponse(code = 500, body = "error")
                }
                else -> MockResponse(code = 404)
            }
        }

        val proveedor = ProveedorInsignias(
            clienteHelix = crearHelix(),
            estadoSesion = ::estadoConectado,
            tokenVigente = {
                if (pausarSiguienteToken) {
                    enVueloCanal2.complete(Unit)
                    permitirCanal2.await()
                }
                "token-valido"
            },
        )

        proveedor.cargarGlobales()
        proveedor.cargarCanal("111")
        assertEquals(
            "https://static-cdn.jtvnw.net/badges/v1/sub-111/2",
            proveedor.insignias.value.urls["subscriber/0"],
        )

        // Al cambiar al canal 222, las insignias de 111 se quitan antes de recibir respuesta de red
        pausarSiguienteToken = true
        val cargaCanal2 = async { proveedor.cargarCanal("222") }
        enVueloCanal2.await()
        assertEquals(
            mapOf("moderator/1" to "https://static-cdn.jtvnw.net/badges/v1/mod-global/2"),
            proveedor.insignias.value.urls,
        )

        permitirCanal2.complete(Unit)
        cargaCanal2.await()
        assertEquals(
            "https://static-cdn.jtvnw.net/badges/v1/sub-222/2",
            proveedor.insignias.value.urls["subscriber/0"],
        )

        // Si el siguiente canal falla, las de 222 también se limpian y quedan solo las globales
        pausarSiguienteToken = false
        proveedor.cargarCanal("333")
        assertEquals(
            mapOf("moderator/1" to "https://static-cdn.jtvnw.net/badges/v1/mod-global/2"),
            proveedor.insignias.value.urls,
        )
    }

    @Test
    fun sinSesionDevuelveMapaVacioEnSilencioYReintentaAlHaberSesion() = runTest {
        servidor.enqueue(
            MockResponse(
                code = 200,
                body = jsonInsignias(
                    Triple("vip", "1", "https://static-cdn.jtvnw.net/badges/v1/vip/2"),
                ),
            ),
        )

        var sesion: EstadoSesion = EstadoSesion.SinSesion()
        val proveedor = ProveedorInsignias(
            clienteHelix = crearHelix(),
            estadoSesion = { sesion },
            tokenVigente = { if (sesion is EstadoSesion.Conectado) "token-ok" else null },
        )

        proveedor.cargarGlobales()
        proveedor.cargarCanal("999")
        assertTrue(proveedor.insignias.value.urls.isEmpty())
        assertEquals(0, servidor.requestCount)

        // Al iniciar sesión y volver a intentar en la siguiente conexión, carga normalmente
        sesion = estadoConectado()
        proveedor.cargarGlobales()
        assertEquals(
            mapOf("vip/1" to "https://static-cdn.jtvnw.net/badges/v1/vip/2"),
            proveedor.insignias.value.urls,
        )
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun error401PideTokenRenovadoYReintentaUnaSolaVez() = runTest {
        val tokensRecibidos = mutableListOf<String?>()
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val auth = request.headers["Authorization"]
                tokensRecibidos.add(auth)
                return when (auth) {
                    "Bearer token-viejo" -> MockResponse(code = 401, body = """{"status":401}""")
                    "Bearer token-nuevo" -> MockResponse(
                        code = 200,
                        body = jsonInsignias(
                            Triple("moderator", "1", "https://static-cdn.jtvnw.net/badges/v1/mod/2"),
                        ),
                    )
                    else -> MockResponse(code = 401, body = """{"status":401}""")
                }
            }
        }

        val renovaciones = AtomicInteger(0)
        val proveedor = ProveedorInsignias(
            clienteHelix = crearHelix(),
            estadoSesion = ::estadoConectado,
            tokenVigente = { "token-viejo" },
            renovarToken = { rechazado ->
                assertEquals("token-viejo", rechazado)
                renovaciones.incrementAndGet()
                "token-nuevo"
            },
        )

        proveedor.cargarGlobales()
        assertEquals(1, renovaciones.get())
        assertEquals(listOf("Bearer token-viejo", "Bearer token-nuevo"), tokensRecibidos)
        assertEquals(
            mapOf("moderator/1" to "https://static-cdn.jtvnw.net/badges/v1/mod/2"),
            proveedor.insignias.value.urls,
        )

        // Si el reintento también da 401, se detiene tras 1 solo reintento (2 peticiones totales)
        val peticionesCanal = AtomicInteger(0)
        val proveedorSiempre401 = ProveedorInsignias(
            clienteHelix = crearHelix(),
            estadoSesion = ::estadoConectado,
            tokenVigente = { "token-malo-1" },
            renovarToken = {
                peticionesCanal.incrementAndGet()
                "token-malo-2"
            },
        )
        val antes = servidor.requestCount
        proveedorSiempre401.cargarCanal("777")
        assertEquals(1, peticionesCanal.get())
        assertEquals(2, servidor.requestCount - antes)
        assertTrue(proveedorSiempre401.insignias.value.urls.isEmpty())
    }

    @Test
    fun errorDeRedOServidorFallaEnSilencioYReintentaLuego() = runTest {
        servidor.enqueue(MockResponse(code = 500, body = "Internal Server Error"))
        servidor.enqueue(
            MockResponse(
                code = 200,
                body = jsonInsignias(
                    Triple("broadcaster", "1", "https://static-cdn.jtvnw.net/badges/v1/broadcaster/2"),
                ),
            ),
        )

        val proveedor = ProveedorInsignias(
            clienteHelix = crearHelix(),
            estadoSesion = ::estadoConectado,
            tokenVigente = { "token-secreto-no-log" },
        )

        proveedor.cargarGlobales()
        assertTrue(proveedor.insignias.value.urls.isEmpty())

        // En la siguiente conexión vuelve a intentar
        proveedor.cargarGlobales()
        assertEquals(
            mapOf("broadcaster/1" to "https://static-cdn.jtvnw.net/badges/v1/broadcaster/2"),
            proveedor.insignias.value.urls,
        )
    }

    @Test
    fun descartaUrlsAjenasONoHttps() = runTest {
        servidor.enqueue(
            MockResponse(
                code = 200,
                body = jsonInsignias(
                    Triple("moderator", "1", "https://static-cdn.jtvnw.net/badges/v1/valida/2"),
                    Triple("vip", "1", "http://static-cdn.jtvnw.net/badges/v1/sin-https/2"),
                    Triple("subscriber", "0", "https://evil.example/badges/v1/ajena/2"),
                    Triple("founder", "0", "https://static-cdn.jtvnw.net.evil.com/badges/v1/trampa/2"),
                    Triple("partner", "1", "https://user:pass@static-cdn.jtvnw.net/badges/v1/creds/2"),
                    Triple("bits", "100", "javascript:alert(1)"),
                ),
            ),
        )

        val proveedor = ProveedorInsignias(
            clienteHelix = crearHelix(),
            estadoSesion = ::estadoConectado,
            tokenVigente = { "token-ok" },
        )

        proveedor.cargarGlobales()

        assertEquals(
            mapOf("moderator/1" to "https://static-cdn.jtvnw.net/badges/v1/valida/2"),
            proveedor.insignias.value.urls,
        )
        assertFalse(ProveedorInsignias.esUrlInsigniaValida("http://static-cdn.jtvnw.net/a"))
        assertFalse(ProveedorInsignias.esUrlInsigniaValida("https://otro.jtvnw.net/a"))
        assertTrue(ProveedorInsignias.esUrlInsigniaValida("https://static-cdn.jtvnw.net/badges/v1/ok/2"))
    }

    @Test
    fun soloLosFallosPasajerosPidenRepetir() = runTest {
        var codigo = 500
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse(code = codigo, body = jsonInsignias())
        }
        var sesion: EstadoSesion = estadoConectado()
        var token: String? = "token-ok"
        val proveedor = ProveedorInsignias(
            clienteHelix = crearHelix(),
            estadoSesion = { sesion },
            tokenVigente = { token },
        )

        for (pasajero in listOf(500, 429)) {
            codigo = pasajero
            assertTrue(proveedor.cargarGlobales())
            assertTrue(proveedor.cargarCanal("42"))
        }

        // Dos 401 seguidos: el permiso no va a volver solo
        codigo = 401
        assertFalse(proveedor.cargarGlobales())
        assertFalse(proveedor.cargarCanal("42"))

        // La sesión existe, pero su token no se pudo comprobar
        token = null
        assertTrue(proveedor.cargarGlobales())
        sesion = EstadoSesion.Restaurando
        assertTrue(proveedor.cargarGlobales())
        sesion = EstadoSesion.SinConexion
        assertTrue(proveedor.cargarCanal("42"))

        sesion = EstadoSesion.SinSesion()
        assertFalse(proveedor.cargarGlobales())
        assertFalse(proveedor.cargarCanal("42"))

        sesion = estadoConectado()
        token = "token-ok"
        codigo = 200
        assertFalse(proveedor.cargarGlobales())
        assertFalse(proveedor.cargarCanal("42"))
    }
}
