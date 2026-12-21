package dev.purpura.tv.datos.auth

import java.util.concurrent.atomic.AtomicReference

interface AlmacenTokens {
    fun guardar(tokens: Tokens): Boolean
    fun leer(): Tokens?
    fun borrar()
}

class AlmacenTokensMemoria(
    inicial: Tokens? = null,
) : AlmacenTokens {

    private val referencia = AtomicReference(inicial)

    override fun guardar(tokens: Tokens): Boolean {
        referencia.set(tokens)
        return true
    }

    override fun leer(): Tokens? = referencia.get()

    override fun borrar() {
        referencia.set(null)
    }
}
