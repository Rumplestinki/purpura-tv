package dev.purpura.tv.ui.ajustes

import dev.purpura.tv.datos.auth.EstadoSesion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.reflect.KClass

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

    private fun decidir(
        anterior: KClass<out EstadoSesion>,
        actual: EstadoSesion,
        enMenu: Boolean = false,
        enCuenta: Boolean = true,
    ) = decidirFocoAlCambiarSesion(anterior, actual, enMenu, enCuenta)

    private val cambios = listOf(
        EstadoSesion.EsperandoAprobacion::class to conectado,
        EstadoSesion.Restaurando::class to EstadoSesion.SinConexion,
        EstadoSesion.Conectado::class to EstadoSesion.SinSesion(),
    )

    @Test
    fun `con el foco en el menu o en el dialogo de salir no se mueve`() {
        cambios.forEach { (anterior, actual) ->
            assertEquals(FocoTrasCambioSesion.NINGUNO, decidir(anterior, actual, enMenu = true))
        }
    }

    @Test
    fun `con el foco en otro ajuste como Avisos no se mueve`() {
        cambios.forEach { (anterior, actual) ->
            assertEquals(FocoTrasCambioSesion.NINGUNO, decidir(anterior, actual, enCuenta = false))
        }
    }

    @Test
    fun `con el foco en Cuenta al conectar va al color y si no al boton nuevo`() {
        assertEquals(
            FocoTrasCambioSesion.COLOR_ELEGIDO,
            decidir(EstadoSesion.EsperandoAprobacion::class, conectado),
        )
        assertEquals(
            FocoTrasCambioSesion.CUENTA,
            decidir(EstadoSesion.SinSesion::class, EstadoSesion.PidiendoCodigo),
        )
        assertEquals(
            FocoTrasCambioSesion.CUENTA,
            decidir(EstadoSesion.Conectado::class, EstadoSesion.SinSesion()),
        )
    }

    @Test
    fun `sin cambio de estado no se mueve`() {
        assertEquals(FocoTrasCambioSesion.NINGUNO, decidir(EstadoSesion.Conectado::class, conectado))
    }
}
