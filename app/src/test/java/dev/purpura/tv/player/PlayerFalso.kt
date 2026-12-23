package dev.purpura.tv.player

import androidx.media3.common.C
import androidx.media3.common.Player
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/** Un Player sin Android: responde lo que se le ponga y apunta las órdenes que recibe. */
internal class PlayerFalso : InvocationHandler {
    var posicionMs = 0L
    var duracionMs = C.TIME_UNSET
    var estado = Player.STATE_READY
    var reproducirAlEstarListo = true
    val ordenes = mutableListOf<String>()

    val player: Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
        this,
    ) as Player

    override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? = when (method.name) {
        "getCurrentPosition" -> posicionMs
        "getDuration" -> duracionMs
        "getPlaybackState" -> estado
        "getPlayWhenReady" -> reproducirAlEstarListo
        "isPlaying" -> reproducirAlEstarListo && estado == Player.STATE_READY
        "play" -> ordenar("play") { reproducirAlEstarListo = true }
        "pause" -> ordenar("pause") { reproducirAlEstarListo = false }
        "setPlayWhenReady" -> ordenar("playWhenReady=${args?.get(0)}") {
            reproducirAlEstarListo = args?.get(0) as Boolean
        }

        "seekTo" -> ordenar("seekTo=${args?.last()}") { posicionMs = args?.last() as Long }
        "setPlaybackSpeed" -> ordenar("velocidad=${args?.get(0)}") {}
        "toString" -> "PlayerFalso"
        "hashCode" -> System.identityHashCode(proxy)
        "equals" -> proxy === args?.get(0)
        else -> error("PlayerFalso no simula ${method.name}")
    }

    private fun ordenar(orden: String, efecto: () -> Unit) {
        ordenes += orden
        efecto()
    }
}
