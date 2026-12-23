package dev.purpura.tv.ui.inicio

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.ui.siguiendo.EstadoSiguiendo
import org.junit.Assert.assertEquals
import org.junit.Test

class EstadoPantallaInicioTest {

    @Test
    fun `restaurando sesion sin contenido muestra carga y no bienvenida`() {
        assertEquals(
            EstadoPantallaInicio.CARGANDO,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(),
                estadoDirectos = EstadoSiguiendo.Cargando,
                estadoSesion = EstadoSesion.Restaurando,
            ),
        )
        assertEquals(
            EstadoPantallaInicio.CARGANDO,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(),
                estadoDirectos = EstadoSiguiendo.SinSesion,
                estadoSesion = EstadoSesion.Restaurando,
            ),
        )
    }

    @Test
    fun `sin sesion y sin videos a medias muestra bienvenida`() {
        assertEquals(
            EstadoPantallaInicio.BIENVENIDA,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(),
                estadoDirectos = EstadoSiguiendo.SinSesion,
                estadoSesion = EstadoSesion.SinSesion(),
            ),
        )
        assertEquals(
            EstadoPantallaInicio.BIENVENIDA,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(),
                estadoDirectos = EstadoSiguiendo.SinSesion,
                estadoSesion = EstadoSesion.EsperandoAprobacion(
                    codigoUsuario = "ABCD-1234",
                    urlVerificacion = "https://www.twitch.tv/activate",
                    expiraEnSeg = 600,
                ),
            ),
        )
        assertEquals(
            EstadoPantallaInicio.BIENVENIDA,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(),
                estadoDirectos = EstadoSiguiendo.SinSesion,
                estadoSesion = EstadoSesion.Error("Error de red"),
            ),
        )
        assertEquals(
            EstadoPantallaInicio.BIENVENIDA,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(),
                estadoDirectos = EstadoSiguiendo.SesionCaducada,
                estadoSesion = EstadoSesion.Conectado(login = "usuario", userId = "1"),
            ),
        )
    }

    @Test
    fun `con sesion y vacio muestra estado vacio con explorar directos`() {
        val conectado = EstadoSesion.Conectado(login = "usuario", userId = "1")

        assertEquals(
            EstadoPantallaInicio.VACIO_CON_SESION,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(),
                estadoDirectos = EstadoSiguiendo.Listo(
                    enVivo = emptyList(),
                    recomendados = emptyList(),
                ),
                estadoSesion = conectado,
            ),
        )
    }

    @Test
    fun `si fallan los directos y no hay videos a medias muestra el error`() {
        listOf(EstadoSesion.Conectado(login = "usuario", userId = "1"), null).forEach { sesion ->
            assertEquals(
                EstadoPantallaInicio.ERROR,
                resolverEstadoPantallaInicio(
                    filas = FilasInicio(),
                    estadoDirectos = EstadoSiguiendo.Error("Fallo temporal"),
                    estadoSesion = sesion,
                ),
            )
        }
    }

    @Test
    fun `si fallan los directos con videos a medias se quedan sus filas`() {
        assertEquals(
            EstadoPantallaInicio.CONTENIDO,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(continuarViendo = listOf("v1")),
                estadoDirectos = EstadoSiguiendo.Error("Fallo temporal"),
                estadoSesion = EstadoSesion.Conectado(login = "usuario", userId = "1"),
            ),
        )
    }

    @Test
    fun `con sesion y cargando directos sin videos muestra carga`() {
        assertEquals(
            EstadoPantallaInicio.CARGANDO,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(),
                estadoDirectos = EstadoSiguiendo.Cargando,
                estadoSesion = EstadoSesion.Conectado(login = "usuario", userId = "1"),
            ),
        )
    }

    @Test
    fun `con videos a medias muestra contenido sin importar el estado de sesion`() {
        val filasConVod = FilasInicio(continuarViendo = listOf("vod1"))

        assertEquals(
            EstadoPantallaInicio.CONTENIDO,
            resolverEstadoPantallaInicio(
                filas = filasConVod,
                estadoDirectos = EstadoSiguiendo.SinSesion,
                estadoSesion = EstadoSesion.SinSesion(),
            ),
        )
        assertEquals(
            EstadoPantallaInicio.CONTENIDO,
            resolverEstadoPantallaInicio(
                filas = filasConVod,
                estadoDirectos = EstadoSiguiendo.Cargando,
                estadoSesion = EstadoSesion.Restaurando,
            ),
        )
        assertEquals(
            EstadoPantallaInicio.CONTENIDO,
            resolverEstadoPantallaInicio(
                filas = filasConVod,
                estadoDirectos = EstadoSiguiendo.Listo(emptyList(), emptyList()),
                estadoSesion = EstadoSesion.Conectado(login = "usuario", userId = "1"),
            ),
        )
    }

    @Test
    fun `sin estado de sesion explicito resuelve segun estado de directos`() {
        assertEquals(
            EstadoPantallaInicio.CARGANDO,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(),
                estadoDirectos = EstadoSiguiendo.Cargando,
            ),
        )
        assertEquals(
            EstadoPantallaInicio.BIENVENIDA,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(),
                estadoDirectos = EstadoSiguiendo.SinSesion,
            ),
        )
        assertEquals(
            EstadoPantallaInicio.VACIO_CON_SESION,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(),
                estadoDirectos = EstadoSiguiendo.Listo(emptyList(), emptyList()),
            ),
        )
    }

    @Test
    fun `sin conexion y sin videos a medias muestra reintento y nunca la bienvenida`() {
        listOf(EstadoSiguiendo.Cargando, EstadoSiguiendo.SinSesion, EstadoSiguiendo.Error("x")).forEach {
            assertEquals(
                EstadoPantallaInicio.SIN_CONEXION,
                resolverEstadoPantallaInicio(
                    filas = FilasInicio(),
                    estadoDirectos = it,
                    estadoSesion = EstadoSesion.SinConexion,
                ),
            )
        }
    }

    @Test
    fun `sin conexion con videos a medias se muestran como siempre`() {
        assertEquals(
            EstadoPantallaInicio.CONTENIDO,
            resolverEstadoPantallaInicio(
                filas = FilasInicio(continuarViendo = listOf("v1")),
                estadoDirectos = EstadoSiguiendo.Error("x"),
                estadoSesion = EstadoSesion.SinConexion,
            ),
        )
    }
}
