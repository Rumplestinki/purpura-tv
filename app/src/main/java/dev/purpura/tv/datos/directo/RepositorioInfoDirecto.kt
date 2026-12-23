package dev.purpura.tv.datos.directo

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.InfoDirectoHelix
import dev.purpura.tv.datos.helix.ResultadoHelix

sealed interface ResultadoInfoDirecto {
    data class Ok(val datos: InfoDirectoHelix) : ResultadoInfoDirecto
    data object SinSesion : ResultadoInfoDirecto
    data object Error : ResultadoInfoDirecto
}

internal interface ProveedorSesionInfoDirecto {
    val estadoActual: EstadoSesion
    suspend fun tokenVigente(): String?
    suspend fun renovarToken(tokenRechazado: String): String?
}

internal interface FuenteInfoDirectoHelix {
    suspend fun obtenerInfoDirecto(
        accessToken: String,
        loginCanal: String,
        incluirUsuario: Boolean,
    ): ResultadoHelix<InfoDirectoHelix>
}

class RepositorioInfoDirecto internal constructor(
    private val proveedorSesion: ProveedorSesionInfoDirecto,
    private val fuenteHelix: FuenteInfoDirectoHelix,
) {

    constructor(
        gestorSesion: GestorSesion,
        clienteHelix: ClienteHelix,
    ) : this(
        proveedorSesion = object : ProveedorSesionInfoDirecto {
            override val estadoActual: EstadoSesion
                get() = gestorSesion.estado.value

            override suspend fun tokenVigente(): String? = gestorSesion.tokenVigente()

            override suspend fun renovarToken(tokenRechazado: String): String? =
                gestorSesion.renovarToken(tokenRechazado)
        },
        fuenteHelix = object : FuenteInfoDirectoHelix {
            override suspend fun obtenerInfoDirecto(
                accessToken: String,
                loginCanal: String,
                incluirUsuario: Boolean,
            ): ResultadoHelix<InfoDirectoHelix> = clienteHelix.obtenerInfoDirecto(
                accessToken = accessToken,
                loginCanal = loginCanal,
                incluirUsuario = incluirUsuario,
            )
        },
    )

    suspend fun obtener(
        loginCanal: String,
        incluirUsuario: Boolean,
    ): ResultadoInfoDirecto {
        val loginLimpio = loginCanal.trim()
        if (loginLimpio.isEmpty()) return ResultadoInfoDirecto.Error

        if (proveedorSesion.estadoActual !is EstadoSesion.Conectado) {
            return ResultadoInfoDirecto.SinSesion
        }

        val tokenInicial = proveedorSesion.tokenVigente()
        if (tokenInicial.isNullOrBlank()) {
            return sinToken()
        }

        var resultado = fuenteHelix.obtenerInfoDirecto(
            accessToken = tokenInicial,
            loginCanal = loginLimpio,
            incluirUsuario = incluirUsuario,
        )
        if (resultado is ResultadoHelix.NoAutorizado) {
            val tokenRenovado = proveedorSesion.renovarToken(tokenInicial)
            if (tokenRenovado.isNullOrBlank()) {
                return sinToken()
            }
            resultado = fuenteHelix.obtenerInfoDirecto(
                accessToken = tokenRenovado,
                loginCanal = loginLimpio,
                incluirUsuario = incluirUsuario,
            )
        }

        return when (resultado) {
            is ResultadoHelix.Ok -> ResultadoInfoDirecto.Ok(resultado.datos)
            ResultadoHelix.NoAutorizado -> ResultadoInfoDirecto.SinSesion
            is ResultadoHelix.LimiteExcedido,
            is ResultadoHelix.Error,
            -> ResultadoInfoDirecto.Error
        }
    }

    // Sin token pero con la sesión abierta: Twitch no contestó, no es que haya caducado.
    private fun sinToken(): ResultadoInfoDirecto =
        if (proveedorSesion.estadoActual is EstadoSesion.Conectado) {
            ResultadoInfoDirecto.Error
        } else {
            ResultadoInfoDirecto.SinSesion
        }
}
