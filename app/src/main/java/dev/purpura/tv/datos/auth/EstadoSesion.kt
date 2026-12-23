package dev.purpura.tv.datos.auth

sealed interface EstadoSesion {
    data object Restaurando : EstadoSesion

    data class SinSesion(
        val mensaje: String? = null,
    ) : EstadoSesion

    /** Se pulsó iniciar sesión y Twitch aún no ha dado el código. */
    data object PidiendoCodigo : EstadoSesion

    data class EsperandoAprobacion(
        val codigoUsuario: String,
        val urlVerificacion: String,
        val expiraEnSeg: Int,
        /** Cuándo caduca, en el reloj de [GestorSesion] (tiempo desde el arranque del aparato). */
        val caducaEnMs: Long = 0L,
    ) : EstadoSesion

    data class Conectado(
        val login: String,
        val userId: String,
        val puedeEscribir: Boolean = false,
    ) : EstadoSesion

    /** Hay sesión guardada pero Twitch no contesta; se sigue intentando solo. */
    data object SinConexion : EstadoSesion

    data class Error(
        val mensaje: String,
    ) : EstadoSesion
}

sealed interface EstadoAmpliacion {
    data object Inactiva : EstadoAmpliacion

    data class EsperandoAprobacion(
        val codigoUsuario: String,
        val urlVerificacion: String,
        val expiraEnSeg: Int,
    ) : EstadoAmpliacion

    data class Error(
        val mensaje: String,
    ) : EstadoAmpliacion

    data object Concedida : EstadoAmpliacion
}
