package dev.purpura.tv.datos.directo

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.helix.InfoDirectoHelix
import dev.purpura.tv.datos.helix.ResultadoHelix
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class RepositorioInfoDirectoTest {

    @Test
    fun sinSesionNoConsultaHelixYDevuelveSinSesion() = runTest {
        var llamadas = 0
        val repo = RepositorioInfoDirecto(
            proveedorSesion = ProveedorFalso(estadoActual = EstadoSesion.SinSesion()),
            fuenteHelix = FuenteFalsa { _, _, _ ->
                llamadas++
                ResultadoHelix.Error("no debe llamarse")
            },
        )

        val resultado = repo.obtener("ibai", incluirUsuario = true)

        assertEquals(ResultadoInfoDirecto.SinSesion, resultado)
        assertEquals(0, llamadas)
    }

    @Test
    fun tras401RenuevaTokenYReintentaUnaVez() = runTest {
        val tokensUsados = mutableListOf<String>()
        val datos = InfoDirectoHelix(
            nombreVisible = "Ibai",
            titulo = "Directo",
            enVivo = true,
            usuarioCargado = true,
            streamCargado = true,
            iniciadoEn = Instant.parse("2026-12-22T10:00:00Z"),
        )
        val repo = RepositorioInfoDirecto(
            proveedorSesion = ProveedorFalso(
                estadoActual = EstadoSesion.Conectado(login = "yo", userId = "1"),
                token = "viejo",
                tokenRenovado = "nuevo",
            ),
            fuenteHelix = FuenteFalsa { token, _, _ ->
                tokensUsados.add(token)
                if (token == "viejo") ResultadoHelix.NoAutorizado else ResultadoHelix.Ok(datos)
            },
        )

        val resultado = repo.obtener("ibai", incluirUsuario = true)

        assertEquals(ResultadoInfoDirecto.Ok(datos), resultado)
        assertEquals(listOf("viejo", "nuevo"), tokensUsados)
    }

    @Test
    fun tras401SinTokenRenovadoDistingueEntreFalloDeRedYSesionCerrada() = runTest {
        assertEquals(ResultadoInfoDirecto.Error, tras401SinTokenRenovado(cierraSesion = false))
        assertEquals(ResultadoInfoDirecto.SinSesion, tras401SinTokenRenovado(cierraSesion = true))
    }

    private suspend fun tras401SinTokenRenovado(cierraSesion: Boolean): ResultadoInfoDirecto {
        val repo = RepositorioInfoDirecto(
            proveedorSesion = ProveedorFalso(
                estadoActual = EstadoSesion.Conectado(login = "yo", userId = "1"),
                token = "viejo",
                tokenRenovado = null,
                cierraSesionAlRenovar = cierraSesion,
            ),
            fuenteHelix = FuenteFalsa { _, _, _ -> ResultadoHelix.NoAutorizado },
        )

        return repo.obtener("ibai", incluirUsuario = true)
    }

    @Test
    fun errorDeHelixDevuelveError() = runTest {
        val repo = RepositorioInfoDirecto(
            proveedorSesion = ProveedorFalso(
                estadoActual = EstadoSesion.Conectado(login = "yo", userId = "1"),
                token = "ok",
            ),
            fuenteHelix = FuenteFalsa { _, _, _ -> ResultadoHelix.Error("red") },
        )

        assertEquals(ResultadoInfoDirecto.Error, repo.obtener("ibai", incluirUsuario = false))
    }

    private class ProveedorFalso(
        override var estadoActual: EstadoSesion,
        private val token: String? = null,
        private val tokenRenovado: String? = null,
        private val cierraSesionAlRenovar: Boolean = false,
    ) : ProveedorSesionInfoDirecto {
        override suspend fun tokenVigente(): String? = token
        override suspend fun renovarToken(tokenRechazado: String): String? {
            if (cierraSesionAlRenovar) estadoActual = EstadoSesion.SinSesion()
            return tokenRenovado
        }
    }

    private class FuenteFalsa(
        private val bloque: suspend (String, String, Boolean) -> ResultadoHelix<InfoDirectoHelix>,
    ) : FuenteInfoDirectoHelix {
        override suspend fun obtenerInfoDirecto(
            accessToken: String,
            loginCanal: String,
            incluirUsuario: Boolean,
        ): ResultadoHelix<InfoDirectoHelix> = bloque(accessToken, loginCanal, incluirUsuario)
    }
}
