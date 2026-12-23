package dev.purpura.tv.datos.auth

import java.util.concurrent.atomic.AtomicReference

/** Hay (o puede haber) tokens guardados, pero ahora mismo no se pueden leer: no es «sin sesión». */
class AlmacenNoDisponibleException(causa: Throwable? = null) :
    Exception("El almacén de la sesión no responde ahora", causa)

interface AlmacenTokens {
    /**
     * Devuelve si los tokens quedaron escritos en disco. Aunque devuelva `false`, [leer] los
     * sigue entregando mientras viva el proceso.
     */
    fun guardar(tokens: Tokens): Boolean

    /**
     * `null` solo si no hay tokens o son irrecuperables.
     * @throws AlmacenNoDisponibleException si el fallo puede ser pasajero.
     */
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
