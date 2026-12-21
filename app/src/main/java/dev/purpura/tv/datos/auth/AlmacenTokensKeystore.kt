package dev.purpura.tv.datos.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AlmacenTokensKeystore(
    context: Context,
) : AlmacenTokens {

    private val preferencias = context.applicationContext.getSharedPreferences(
        NOMBRE_PREFERENCIAS,
        Context.MODE_PRIVATE,
    )

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val bloqueo = Any()

    override fun guardar(tokens: Tokens): Boolean {
        synchronized(bloqueo) {
            val textoPlano = json.encodeToString(Tokens.serializer(), tokens).toByteArray(Charsets.UTF_8)
            val cifrado = try {
                cifrar(textoPlano, regenerarSiFalla = true)
            } catch (_: Exception) {
                borrarInterno()
                return false
            }

            preferencias.edit()
                .putString(CLAVE_DATOS, Base64.encodeToString(cifrado.datos, Base64.NO_WRAP))
                .putString(CLAVE_IV, Base64.encodeToString(cifrado.iv, Base64.NO_WRAP))
                .apply()
            return true
        }
    }

    override fun leer(): Tokens? {
        synchronized(bloqueo) {
            val datosB64 = preferencias.getString(CLAVE_DATOS, null)
            val ivB64 = preferencias.getString(CLAVE_IV, null)
            if (datosB64.isNullOrBlank() || ivB64.isNullOrBlank()) {
                if (datosB64 != null || ivB64 != null) {
                    borrarInterno()
                }
                return null
            }

            return try {
                val clave = obtenerClaveExistente() ?: run {
                    borrarInterno()
                    return null
                }
                val datos = Base64.decode(datosB64, Base64.NO_WRAP)
                val iv = Base64.decode(ivB64, Base64.NO_WRAP)
                val cifrador = Cipher.getInstance(TRANSFORMACION)
                cifrador.init(Cipher.DECRYPT_MODE, clave, GCMParameterSpec(LONGITUD_TAG_GCM_BITS, iv))
                val textoPlano = cifrador.doFinal(datos)
                json.decodeFromString(Tokens.serializer(), textoPlano.toString(Charsets.UTF_8))
            } catch (_: Exception) {
                borrarInterno()
                null
            }
        }
    }

    override fun borrar() {
        synchronized(bloqueo) {
            borrarInterno()
        }
    }

    private fun borrarInterno() {
        preferencias.edit()
            .remove(CLAVE_DATOS)
            .remove(CLAVE_IV)
            .apply()
    }

    private fun cifrar(textoPlano: ByteArray, regenerarSiFalla: Boolean): DatosCifrados {
        return try {
            val clave = obtenerOCrearClave()
            val cifrador = Cipher.getInstance(TRANSFORMACION)
            cifrador.init(Cipher.ENCRYPT_MODE, clave)
            DatosCifrados(
                datos = cifrador.doFinal(textoPlano),
                iv = cifrador.iv,
            )
        } catch (e: Exception) {
            if (!regenerarSiFalla) throw e
            eliminarClaveKeystore()
            cifrar(textoPlano, regenerarSiFalla = false)
        }
    }

    private fun obtenerClaveExistente(): SecretKey? {
        val keyStore = cargarKeyStore()
        return keyStore.getKey(ALIAS_CLAVE, null) as? SecretKey
    }

    private fun obtenerOCrearClave(): SecretKey {
        obtenerClaveExistente()?.let { return it }

        val generador = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            PROVEEDOR_KEYSTORE,
        )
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

    private fun eliminarClaveKeystore() {
        runCatching {
            val keyStore = cargarKeyStore()
            if (keyStore.containsAlias(ALIAS_CLAVE)) {
                keyStore.deleteEntry(ALIAS_CLAVE)
            }
        }
    }

    private fun cargarKeyStore(): KeyStore =
        KeyStore.getInstance(PROVEEDOR_KEYSTORE).apply { load(null) }

    private class DatosCifrados(
        val datos: ByteArray,
        val iv: ByteArray,
    )

    companion object {
        const val ALIAS_CLAVE = "purpura_tokens"
        const val NOMBRE_PREFERENCIAS = "purpura_sesion"

        private const val PROVEEDOR_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMACION = "AES/GCM/NoPadding"
        private const val TAMANO_CLAVE_BITS = 256
        private const val LONGITUD_TAG_GCM_BITS = 128
        private const val CLAVE_DATOS = "tokens_cifrados"
        private const val CLAVE_IV = "tokens_iv"
    }
}
