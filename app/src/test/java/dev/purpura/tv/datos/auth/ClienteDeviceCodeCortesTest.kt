package dev.purpura.tv.datos.auth

import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.PENDIENTE
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.TOKEN
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.TOKENS_NUEVOS
import dev.purpura.tv.datos.auth.TwitchDePrueba.Companion.TOKENS_OK
import dev.purpura.tv.datos.auth.TwitchDePrueba.Respuesta
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los cortes mientras se espera la aprobación no invalidan el código que hay en pantalla. */
class ClienteDeviceCodeCortesTest {

    private val twitch = TwitchDePrueba()
    private val cliente = twitch.cliente { delay(it) }

    private fun codigo(expiraEnSeg: Int = 1_800) = CodigoDispositivo(
        deviceCode = "dc",
        userCode = "ABCD-EFGH",
        verificationUri = "https://www.twitch.tv/activate",
        expiraEnSeg = expiraEnSeg,
        intervaloSeg = 5,
    )

    @Test
    fun corteDeRed503Y429CuentanComoPendiente() = runTest {
        twitch.responder(
            TOKEN,
            PENDIENTE,
            Respuesta.SinRed,
            Respuesta.Http(503, "no es json"),
            Respuesta.Http(429, """{"status":429,"message":"too many requests"}"""),
            TOKENS_OK,
        )

        val resultado = cliente.esperarAutorizacion(codigo())

        assertEquals(ResultadoAutorizacion.Autorizado(TOKENS_NUEVOS), resultado)
        assertEquals(5, twitch.veces(TOKEN))
    }

    @Test
    fun sinRedHastaElFinalDevuelveExpirado() = runTest {
        twitch.responder(TOKEN, Respuesta.SinRed)

        assertEquals(ResultadoAutorizacion.Expirado, cliente.esperarAutorizacion(codigo(expiraEnSeg = 12)))
        assertEquals(3, twitch.veces(TOKEN))
    }

    @Test
    fun otroErrorDelClienteSigueTerminandoLaEspera() = runTest {
        twitch.responder(TOKEN, Respuesta.Http(403))

        assertTrue(cliente.esperarAutorizacion(codigo()) is ResultadoAutorizacion.Error)
        assertEquals(1, twitch.veces(TOKEN))
    }
}
