package dev.purpura.tv

import android.app.Activity
import android.app.Application
import android.os.Bundle
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.serviceLoaderEnabled
import dev.purpura.tv.datos.actualizacion.AlmacenActualizacion
import dev.purpura.tv.datos.actualizacion.BuscadorActualizaciones
import dev.purpura.tv.datos.actualizacion.ClienteActualizaciones
import dev.purpura.tv.datos.actualizacion.ControladorActualizacion
import dev.purpura.tv.datos.actualizacion.DescargadorApk
import dev.purpura.tv.datos.actualizacion.InspectorApkAndroid
import dev.purpura.tv.datos.actualizacion.InstaladorApk
import dev.purpura.tv.datos.actualizacion.VersionApp
import dev.purpura.tv.datos.auth.AlmacenTokensKeystore
import dev.purpura.tv.datos.auth.ClienteDeviceCode
import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.avisos.ContadorPrimerPlano
import dev.purpura.tv.datos.avisos.PreferenciaAvisosDirecto
import dev.purpura.tv.datos.avisos.VigilanteDirectos
import dev.purpura.tv.datos.catalogo.ClienteCatalogoWeb
import dev.purpura.tv.datos.catalogo.RepositorioCatalogo
import dev.purpura.tv.datos.chat.ClienteChatTwitch
import dev.purpura.tv.datos.chat.CredencialesChat
import dev.purpura.tv.datos.chat.EnviadorChat
import dev.purpura.tv.datos.chat.TextosEnvio
import dev.purpura.tv.datos.chat.HistorialChat
import dev.purpura.tv.datos.chat.PreferenciaEsquinaChat
import dev.purpura.tv.datos.chat.PreferenciaGifChat
import dev.purpura.tv.datos.chat.PreferenciaHistorialChat
import dev.purpura.tv.datos.chat.ProveedorEmotes
import dev.purpura.tv.datos.chat.ProveedorBits
import dev.purpura.tv.datos.chat.ProveedorInsignias
import dev.purpura.tv.datos.explorar.RepositorioExplorar
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.siguiendo.RepositorioDirectos
import dev.purpura.tv.player.ClienteHttp
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PurpuraApp : Application(), SingletonImageLoader.Factory {

    private val scopeApp = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val scopeVigilante = CoroutineScope(
        SupervisorJob() + Dispatchers.Default.limitedParallelism(1),
    )

    lateinit var gestorSesion: GestorSesion
        private set

    lateinit var clienteHelix: ClienteHelix
        private set

    lateinit var repositorioDirectos: RepositorioDirectos
        private set

    lateinit var proveedorEmotes: ProveedorEmotes
        private set

    lateinit var proveedorInsignias: ProveedorInsignias
        private set

    lateinit var proveedorBits: ProveedorBits
        private set

    lateinit var preferenciaHistorialChat: PreferenciaHistorialChat
        private set

    lateinit var preferenciaGifChat: PreferenciaGifChat
        private set

    lateinit var preferenciaEsquinaChat: PreferenciaEsquinaChat
        private set

    lateinit var preferenciaAvisosDirecto: PreferenciaAvisosDirecto
        private set

    lateinit var vigilanteDirectos: VigilanteDirectos
        private set

    lateinit var clienteChatTwitch: ClienteChatTwitch
        private set

    lateinit var enviadorChat: EnviadorChat
        private set

    private val versionInstalada: VersionApp by lazy {
        VersionApp.analizar(BuildConfig.VERSION_NAME) ?: VersionApp(0, 0, 0)
    }

    val almacenActualizacion: AlmacenActualizacion by lazy {
        AlmacenActualizacion(this, versionInstalada)
    }

    val buscadorActualizaciones: BuscadorActualizaciones by lazy {
        val cliente = ClienteActualizaciones(ClienteHttp.instancia, versionInstalada)
        BuscadorActualizaciones(almacen = almacenActualizacion, buscarEnRed = cliente::buscar)
    }

    private val descargadorApk: DescargadorApk by lazy {
        DescargadorApk(
            cliente = ClienteHttp.instancia,
            carpeta = File(cacheDir, DescargadorApk.NOMBRE_CARPETA),
            inspector = InspectorApkAndroid(this),
            paqueteEsperado = packageName,
            versionCodeInstalado = BuildConfig.VERSION_CODE.toLong(),
        )
    }

    val controladorActualizacion: ControladorActualizacion by lazy {
        ControladorActualizacion(
            alcance = scopeApp,
            fuente = descargadorApk,
            sistema = InstaladorApk(this),
        )
    }

    val repositorioCatalogo: RepositorioCatalogo by lazy {
        RepositorioCatalogo(
            clienteWeb = ClienteCatalogoWeb(ClienteHttp.instancia),
            repositorioExplorar = RepositorioExplorar(
                gestorSesion = gestorSesion,
                clienteHelix = clienteHelix,
                mensajeErrorCategorias = getString(R.string.explorar_error_generico),
                mensajeErrorDirectos = getString(R.string.explorar_categoria_error_generico),
                mensajeLimiteExcedido = getString(R.string.explorar_error_limite),
            ),
        )
    }

    override fun onCreate() {
        super.onCreate()
        // Restos de una descarga anterior; en segundo plano para no frenar el arranque.
        scopeApp.launch(Dispatchers.IO) { runCatching { descargadorApk.limpiar() } }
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
        proveedorInsignias = ProveedorInsignias(
            clienteHelix = clienteHelix,
            estadoSesion = { gestorSesion.estado.value },
            tokenVigente = gestorSesion::tokenVigente,
            renovarToken = gestorSesion::renovarToken,
        )
        proveedorBits = ProveedorBits(
            clienteHelix = clienteHelix,
            estadoSesion = { gestorSesion.estado.value },
            tokenVigente = gestorSesion::tokenVigente,
            renovarToken = gestorSesion::renovarToken,
        )
        preferenciaHistorialChat = PreferenciaHistorialChat(this)
        preferenciaGifChat = PreferenciaGifChat(this)
        preferenciaEsquinaChat = PreferenciaEsquinaChat(this)
        preferenciaAvisosDirecto = PreferenciaAvisosDirecto(this)
        vigilanteDirectos = VigilanteDirectos(
            estadoSesion = gestorSesion.estado,
            ultimosSeguidos = repositorioDirectos.ultimosSeguidos,
            refrescarSeguidos = {
                withContext(Dispatchers.IO) {
                    repositorioDirectos.refrescarSeguidos()
                }
            },
            activado = preferenciaAvisosDirecto::activado,
            alcance = scopeVigilante,
        )
        val contadorPrimerPlano = ContadorPrimerPlano(
            alEntrarEnPrimerPlano = vigilanteDirectos::alPasarAPrimerPlano,
            alSalirDePrimerPlano = vigilanteDirectos::alPasarASegundoPlano,
        )
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) = contadorPrimerPlano.alIniciarActividad()
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) = contadorPrimerPlano.alDetenerActividad()
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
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
            insignias = proveedorInsignias,
            bits = proveedorBits,
            miLogin = { (gestorSesion.estado.value as? EstadoSesion.Conectado)?.login },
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

    /**
     * Cada vez que la app vuelve a primer plano (y al abrir en frío): en segundo plano y como
     * mucho cada 1 h; si falla, no se dice nada.
     */
    fun comprobarActualizacionEnSegundoPlano() {
        scopeApp.launch(Dispatchers.IO) {
            runCatching { buscadorActualizaciones.comprobarSiToca() }
                .onFailure { if (it is CancellationException) throw it }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { ClienteHttp.instancia }))
            }
            // coil-gif se registra solo por esta vía y animaría también los emotes
            .serviceLoaderEnabled(false)
            .crossfade(true)
            .build()
    }
}
