package dev.purpura.tv.ui.ajustes

import dev.purpura.tv.datos.auth.EstadoSesion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocoAlConectarTest {

    private val conectado = EstadoSesion.Conectado(login = "usuario", userId = "1")

    @Test
    fun `al pasar de esperar aprobacion a conectado el foco va al color elegido`() {
        assertTrue(debeEnfocarColorAlConectar(EstadoSesion.EsperandoAprobacion::class, conectado))
    }

    @Test
    fun `al pasar de restaurando a conectado tambien va al color elegido`() {
        assertTrue(debeEnfocarColorAlConectar(EstadoSesion.Restaurando::class, conectado))
    }

    @Test
    fun `si ya estaba conectado no se mueve el foco`() {
        assertFalse(debeEnfocarColorAlConectar(EstadoSesion.Conectado::class, conectado))
    }

    @Test
    fun `si el nuevo estado no es conectado no se enfoca el color`() {
        assertFalse(debeEnfocarColorAlConectar(EstadoSesion.Conectado::class, EstadoSesion.SinSesion()))
        assertFalse(debeEnfocarColorAlConectar(EstadoSesion.SinSesion::class, EstadoSesion.PidiendoCodigo))
    }
}
