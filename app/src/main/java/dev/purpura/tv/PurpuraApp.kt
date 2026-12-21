package dev.purpura.tv

import android.app.Application
import dev.purpura.tv.datos.auth.AlmacenTokensKeystore
import dev.purpura.tv.datos.auth.ClienteDeviceCode
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.player.ClienteHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PurpuraApp : Application() {

    private val scopeApp = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var gestorSesion: GestorSesion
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
        scopeApp.launch {
            gestorSesion.restaurar()
        }
    }
}
