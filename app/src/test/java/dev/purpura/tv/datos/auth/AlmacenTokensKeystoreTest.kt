package dev.purpura.tv.datos.auth

import android.content.SharedPreferences
import dev.purpura.tv.datos.actualizacion.PreferenciasMemoria
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.ProviderException
import java.util.Base64

class AlmacenTokensKeystoreTest {

    /** Cifrado reversible de mentira; cada operación gasta antes un fallo pendiente. */
    private class CifradorFalso : CifradorTokens {
        val fallos = ArrayDeque<Exception>()
        var descifrados = 0
        var clavesEliminadas = 0

        override fun cifrar(textoPlano: ByteArray): DatosCifrados {
            fallarSiToca()
            return DatosCifrados(datos = girar(textoPlano), iv = IV)
        }

        override fun descifrar(cifrado: DatosCifrados): ByteArray {
            descifrados++
            fallarSiToca()
            return girar(cifrado.datos)
        }

        override fun eliminarClave() {
            clavesEliminadas++
        }

        private fun fallarSiToca() {
            fallos.removeFirstOrNull()?.let { throw it }
        }
    }

    private class PreferenciasSinDisco(
        private val base: SharedPreferences,
    ) : SharedPreferences by base {
        var disco = false

        override fun edit(): SharedPreferences.Editor {
            val editor = base.edit()
            if (disco) return editor
            return object : SharedPreferences.Editor by editor {
                override fun putString(key: String?, value: String?) = this
                override fun commit() = false
            }
        }
    }

    private val preferencias = PreferenciasMemoria()
    private val cifrador = CifradorFalso()

    private fun almacen(prefs: SharedPreferences = preferencias) =
        AlmacenTokensKeystore(preferencias = prefs, cifrador = cifrador, pausar = {})

    // Tal y como lo escribían las versiones anteriores.
    private fun guardarFormatoAnterior(json: String = JSON_ANTERIOR) {
        preferencias.edit()
            .putString("tokens_cifrados", Base64.getEncoder().encodeToString(girar(json.toByteArray())))
            .putString("tokens_iv", Base64.getEncoder().encodeToString(IV))
            .commit()
    }

    private fun fallosPasajeros(cuantos: Int) = repeat(cuantos) { cifrador.fallos.add(ProviderException("ocupado")) }

    @Test
    fun leeLoQueGuardoUnaVersionAnterior() {
        guardarFormatoAnterior()

        assertEquals(TOKENS, almacen().leer())
    }

    @Test
    fun loGuardadoLoLeeOtraInstancia() {
        assertTrue(almacen().guardar(TOKENS))

        assertEquals(TOKENS, almacen().leer())
    }

    @Test
    fun unFalloPasajeroAlLeerSeReintentaYNoBorraNada() {
        guardarFormatoAnterior()
        val antes = preferencias.all
        fallosPasajeros(1)

        assertEquals(TOKENS, almacen().leer())
        assertEquals(antes, preferencias.all)
    }

    @Test
    fun siElFalloPasajeroSigueAvisaSinBorrarYLuegoSeLee() {
        guardarFormatoAnterior()
        val antes = preferencias.all
        val almacen = almacen()
        fallosPasajeros(3)

        assertThrows(AlmacenNoDisponibleException::class.java) { almacen.leer() }

        assertEquals(antes, preferencias.all)
        assertEquals(TOKENS, almacen.leer())
    }

    @Test
    fun trasLaPrimeraLecturaNoVuelveADescifrar() {
        guardarFormatoAnterior()
        val almacen = almacen()

        repeat(3) { assertEquals(TOKENS, almacen.leer()) }

        assertEquals(1, cifrador.descifrados)
    }

    @Test
    fun borrarLimpiaTambienLaMemoria() {
        val almacen = almacen()
        almacen.guardar(TOKENS)
        almacen.leer()

        almacen.borrar()

        assertNull(almacen.leer())
        assertTrue(preferencias.all.isEmpty())
    }

    @Test
    fun loIrrecuperableSeBorraSinReintentar() {
        guardarFormatoAnterior()
        cifrador.fallos.add(DatosIrrecuperablesException())

        assertNull(almacen().leer())

        assertEquals(1, cifrador.descifrados)
        assertTrue(preferencias.all.isEmpty())
    }

    @Test
    fun jsonRotoOUnSoloValorSeBorran() {
        guardarFormatoAnterior(json = "no es json")
        assertNull(almacen().leer())
        assertTrue(preferencias.all.isEmpty())

        preferencias.edit().putString("tokens_iv", "AAAA").commit()
        assertNull(almacen().leer())
        assertTrue(preferencias.all.isEmpty())
    }

    @Test
    fun siElDiscoFallaDevuelveFalsoPeroConservaElTokenYLoEscribeDespues() {
        val prefs = PreferenciasSinDisco(preferencias)
        val almacen = almacen(prefs)

        assertFalse(almacen.guardar(TOKENS))
        assertEquals(TOKENS, almacen.leer())
        assertTrue(preferencias.all.isEmpty())

        prefs.disco = true
        assertEquals(TOKENS, almacen.leer())
        assertEquals(TOKENS, almacen().leer())
    }

    @Test
    fun cifrarConFalloPasajeroNoCambiaLaClaveYConFalloContinuoSi() {
        fallosPasajeros(1)
        assertTrue(almacen().guardar(TOKENS))
        assertEquals(0, cifrador.clavesEliminadas)

        fallosPasajeros(3)
        assertTrue(almacen().guardar(TOKENS))
        assertEquals(1, cifrador.clavesEliminadas)
    }

    private companion object {
        val IV = byteArrayOf(1, 2, 3)
        val TOKENS = Tokens("acceso-prueba", "refresco-prueba", 14_400, listOf("chat:read"))
        const val JSON_ANTERIOR =
            """{"access":"acceso-prueba","refresh":"refresco-prueba","expiraEnSeg":14400,"scopes":["chat:read"]}"""

        fun girar(datos: ByteArray) = ByteArray(datos.size) { (datos[it].toInt() xor 0x5A).toByte() }
    }
}
