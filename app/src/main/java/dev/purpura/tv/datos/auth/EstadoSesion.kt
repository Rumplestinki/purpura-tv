package dev.purpura.tv.datos.auth

sealed interface EstadoSesion {
    data object Restaurando : EstadoSesion

    data class SinSesion(
        val mensaje: String? = null,
    ) : EstadoSesion

    data class EsperandoAprobacion(
        val codigoUsuario: String,
        val urlVerificacion: String,
        val expiraEnSeg: Int,
    ) : EstadoSesion

    data class Conectado(
        val login: String,
        val userId: String,
    ) : EstadoSesion

    data class Error(
        val mensaje: String,
    ) : EstadoSesion
}
