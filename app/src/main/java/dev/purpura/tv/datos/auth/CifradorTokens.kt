package dev.purpura.tv.datos.auth

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class DatosCifrados(
    val datos: ByteArray,
    val iv: ByteArray,
)

/** Los datos no se van a poder descifrar nunca: la clave ya no existe o no es la suya. */
internal class DatosIrrecuperablesException(causa: Throwable? = null) :
    Exception("La sesión guardada no se puede descifrar", causa)

internal interface CifradorTokens {
    fun cifrar(textoPlano: ByteArray): DatosCifrados

    /** @throws DatosIrrecuperablesException si reintentar no sirve; otra excepción puede ser pasajera. */
    fun descifrar(cifrado: DatosCifrados): ByteArray

    fun eliminarClave()
}

/** AES-256-GCM con una clave que no sale de Android Keystore. */
internal class CifradorKeystore : CifradorTokens {

    override fun cifrar(textoPlano: ByteArray): DatosCifrados {
        val cifrador = Cipher.getInstance(TRANSFORMACION)
        cifrador.init(Cipher.ENCRYPT_MODE, obtenerClaveExistente() ?: crearClave())
        return DatosCifrados(datos = cifrador.doFinal(textoPlano), iv = cifrador.iv)
    }

    override fun descifrar(cifrado: DatosCifrados): ByteArray = try {
        val clave = obtenerClaveExistente() ?: throw DatosIrrecuperablesException()
        val cifrador = Cipher.getInstance(TRANSFORMACION)
        cifrador.init(Cipher.DECRYPT_MODE, clave, GCMParameterSpec(LONGITUD_TAG_GCM_BITS, cifrado.iv))
        cifrador.doFinal(cifrado.datos)
    } catch (e: Exception) {
        // Keystore envuelve la causa real (p. ej. en UnrecoverableKeyException).
        val definitiva = generateSequence<Throwable>(e) { it.cause }.take(PROFUNDIDAD_CAUSAS).any {
            it is AEADBadTagException || it is KeyPermanentlyInvalidatedException
        }
        throw if (definitiva) DatosIrrecuperablesException(e) else e
    }

    override fun eliminarClave() {
        val keyStore = cargarKeyStore()
        if (keyStore.containsAlias(ALIAS_CLAVE)) keyStore.deleteEntry(ALIAS_CLAVE)
    }

    private fun obtenerClaveExistente(): SecretKey? =
        cargarKeyStore().getKey(ALIAS_CLAVE, null) as? SecretKey

    private fun crearClave(): SecretKey {
        val generador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVEEDOR_KEYSTORE)
        val especificacion = KeyGenParameterSpec.Builder(
            ALIAS_CLAVE,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(TAMANO_CLAVE_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()

        generador.init(especificacion)
        return generador.generateKey()
    }

    private fun cargarKeyStore(): KeyStore =
        KeyStore.getInstance(PROVEEDOR_KEYSTORE).apply { load(null) }

    private companion object {
        const val ALIAS_CLAVE = "purpura_tokens"
        const val PROVEEDOR_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMACION = "AES/GCM/NoPadding"
        const val TAMANO_CLAVE_BITS = 256
        const val LONGITUD_TAG_GCM_BITS = 128
        const val PROFUNDIDAD_CAUSAS = 10
    }
}
