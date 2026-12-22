package dev.purpura.tv

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import dev.purpura.tv.datos.auth.AlmacenTokensKeystore
import dev.purpura.tv.datos.auth.ClienteDeviceCode
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.chat.ClienteChatTwitch
import dev.purpura.tv.datos.chat.CredencialesChat
import dev.purpura.tv.datos.chat.EnviadorChat
import dev.purpura.tv.datos.chat.TextosEnvio
import dev.purpura.tv.datos.chat.HistorialChat
import dev.purpura.tv.datos.chat.PreferenciaHistorialChat
import dev.purpura.tv.datos.chat.ProveedorEmotes
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.siguiendo.RepositorioDirectos
import dev.purpura.tv.player.ClienteHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PurpuraApp : Application(), SingletonImageLoader.Factory {

    private val scopeApp = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var gestorSesion: GestorSesion
        private set

    lateinit var clienteHelix: ClienteHelix
        private set

    lateinit var repositorioDirectos: RepositorioDirectos
        private set

    lateinit var proveedorEmotes: ProveedorEmotes
        private set

    lateinit var preferenciaHistorialChat: PreferenciaHistorialChat
        private set

    lateinit var clienteChatTwitch: ClienteChatTwitch
        private set

    lateinit var enviadorChat: EnviadorChat
        private set

    override fun onCreate() {
        super.onCreate()
        val clientId = BuildConfig.TWITCH_CLIENT_ID.trim()
        val clienteDeviceCode = ClienteDeviceCode(
            cliente = ClienteHttp.instancia,
            clientId = clientId,
        )
        val almacenTokens = AlmacenTokensKeystore(this)
        gestorSesion = GestorSesion(
            cliente = clienteDeviceCode,
            almacen = almacenTokens,
            clientId = clientId,
            scope = scopeApp,
            mensajeFaltaClientId = getString(R.string.sesion_falta_client_id),
        )
        clienteHelix = ClienteHelix(
            cliente = ClienteHttp.instancia,
            clientId = clientId,
        )
        repositorioDirectos = RepositorioDirectos(
            gestorSesion = gestorSesion,
            clienteHelix = clienteHelix,
            mensajeErrorGenerico = getString(R.string.siguiendo_error_generico),
            mensajeLimiteExcedido = getString(R.string.siguiendo_error_limite),
        )
        proveedorEmotes = ProveedorEmotes(
            cliente = ClienteHttp.instancia,
        )
        preferenciaHistorialChat = PreferenciaHistorialChat(this)
        clienteChatTwitch = ClienteChatTwitch(
            cliente = ClienteHttp.instancia,
            credenciales = {
                val estadoActual = gestorSesion.estado.value
                if (estadoActual is EstadoSesion.Conectado) {
                    val token = gestorSesion.tokenVigente()
                    if (!token.isNullOrBlank()) {
                        CredencialesChat(login = estadoActual.login, accessToken = token)
                    } else {
                        null
                    }
                } else {
                    null
                }
            },
            emotes = proveedorEmotes,
            historial = HistorialChat(
                cliente = ClienteHttp.instancia,
                activado = preferenciaHistorialChat::activado,
            ),
        )
        enviadorChat = EnviadorChat(
            cliente = ClienteHttp.instancia,
            clientId = clientId,
            estado = { gestorSesion.estado.value },
            token = gestorSesion::tokenVigente,
            renovarToken = gestorSesion::renovarToken,
            textos = TextosEnvio.desdeRecursos(this),
        )
        scopeApp.launch {
            gestorSesion.restaurar()
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { ClienteHttp.instancia }))
            }
            .crossfade(true)
            .build()
    }
}
