package dev.purpura.tv.player.mosaico

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControladorEtiquetasMosaicoTest {

    private val flecha = 20L
    private val ok = 23L
    private val atras = 4L

    private fun oculto(): ControladorEtiquetasMosaico =
        ControladorEtiquetasMosaico().also { assertTrue(it.ocultarPorInactividad()) }

    @Test
    fun ocultaPorInactividadSoloUnaVez() {
        val controlador = ControladorEtiquetasMosaico()

        assertTrue(controlador.visibles)
        assertTrue(controlador.ocultarPorInactividad())
        assertFalse(controlador.visibles)
        assertFalse(controlador.ocultarPorInactividad())
    }

    @Test
    fun conEtiquetasVisiblesLasTeclasNoSeConsumenYRearmanElTemporizador() {
        val controlador = ControladorEtiquetasMosaico()

        val resultado = controlador.procesarTecla(
            flecha, CategoriaTeclaMosaico.DIRECCION, TipoAccionTeclaMosaico.DOWN,
        )

        assertFalse(resultado.consumido)
        assertTrue(resultado.mostrarYReiniciarTemporizador)
    }

    @Test
    fun laPrimeraFlechaConEtiquetasOcultasSoloLasMuestraYConsumeLaPulsacionEntera() {
        val controlador = oculto()

        val bajada = controlador.procesarTecla(
            flecha, CategoriaTeclaMosaico.DIRECCION, TipoAccionTeclaMosaico.DOWN,
        )
        assertTrue(bajada.consumido)
        assertTrue(bajada.mostrarYReiniciarTemporizador)
        assertTrue(controlador.visibles)

        val repeticion = controlador.procesarTecla(
            flecha, CategoriaTeclaMosaico.DIRECCION, TipoAccionTeclaMosaico.DOWN, repeatCount = 1,
        )
        assertTrue(repeticion.consumido)

        val subida = controlador.procesarTecla(
            flecha, CategoriaTeclaMosaico.DIRECCION, TipoAccionTeclaMosaico.UP,
        )
        assertTrue(subida.consumido)

        // La siguiente pulsación ya actúa normal
        val siguiente = controlador.procesarTecla(
            flecha, CategoriaTeclaMosaico.DIRECCION, TipoAccionTeclaMosaico.DOWN,
        )
        assertFalse(siguiente.consumido)
    }

    @Test
    fun okConEtiquetasOcultasLasMuestraYNoSeConsumeParaQueActue() {
        val controlador = oculto()

        val bajada = controlador.procesarTecla(
            ok, CategoriaTeclaMosaico.CONFIRMACION, TipoAccionTeclaMosaico.DOWN,
        )
        assertFalse(bajada.consumido)
        assertTrue(bajada.mostrarYReiniciarTemporizador)
        assertTrue(controlador.visibles)

        repeat(5) { vuelta ->
            assertFalse(
                controlador.procesarTecla(
                    ok, CategoriaTeclaMosaico.CONFIRMACION, TipoAccionTeclaMosaico.DOWN,
                    repeatCount = vuelta + 1,
                ).consumido,
            )
        }
        assertFalse(
            controlador.procesarTecla(ok, CategoriaTeclaMosaico.CONFIRMACION, TipoAccionTeclaMosaico.UP)
                .consumido,
        )
    }

    @Test
    fun okLargoConEtiquetasRecienMostradasNoQuedaAMedias() {
        // Etiquetas visibles justo antes de la pulsación: actúa normal desde la primera bajada
        val controlador = oculto()
        controlador.procesarTecla(flecha, CategoriaTeclaMosaico.DIRECCION, TipoAccionTeclaMosaico.DOWN)
        controlador.procesarTecla(flecha, CategoriaTeclaMosaico.DIRECCION, TipoAccionTeclaMosaico.UP)

        val bajada = controlador.procesarTecla(
            ok, CategoriaTeclaMosaico.CONFIRMACION, TipoAccionTeclaMosaico.DOWN,
        )
        val repeticion = controlador.procesarTecla(
            ok, CategoriaTeclaMosaico.CONFIRMACION, TipoAccionTeclaMosaico.DOWN, repeatCount = 1,
        )
        val subida = controlador.procesarTecla(
            ok, CategoriaTeclaMosaico.CONFIRMACION, TipoAccionTeclaMosaico.UP,
        )

        assertFalse(bajada.consumido)
        assertFalse(repeticion.consumido)
        assertFalse(subida.consumido)
    }

    @Test
    fun atrasNuncaSeConsumeNiConEtiquetasOcultas() {
        val controlador = oculto()

        val resultado = controlador.procesarTecla(
            atras, CategoriaTeclaMosaico.ATRAS, TipoAccionTeclaMosaico.DOWN,
        )

        assertFalse(resultado.consumido)
        assertFalse(controlador.visibles)
    }

    @Test
    fun otrasTeclasMuestranLasEtiquetasSinConsumirse() {
        val controlador = oculto()

        val resultado = controlador.procesarTecla(
            24L, CategoriaTeclaMosaico.OTRA, TipoAccionTeclaMosaico.DOWN,
        )

        assertFalse(resultado.consumido)
        assertTrue(resultado.mostrarYReiniciarTemporizador)
        assertTrue(controlador.visibles)
    }

    @Test
    fun conUnMenuAbiertoNoSeOcultanNiSeConsumenTeclas() {
        val controlador = ControladorEtiquetasMosaico()
        controlador.actualizarMenuAbierto(true)

        assertFalse(controlador.ocultarPorInactividad())
        assertTrue(controlador.visibles)

        val resultado = controlador.procesarTecla(
            ok, CategoriaTeclaMosaico.CONFIRMACION, TipoAccionTeclaMosaico.DOWN,
        )
        assertFalse(resultado.consumido)
        assertFalse(resultado.mostrarYReiniciarTemporizador)
    }

    @Test
    fun alVolverConUnMenuAbiertoLasFlechasSiguenMoviendoElFoco() {
        val controlador = ControladorEtiquetasMosaico()
        controlador.actualizarMenuAbierto(true)

        controlador.reanudar(menuAbiertoAhora = true)

        assertFalse(controlador.ocultarPorInactividad())
        val flecha = controlador.procesarTecla(
            codigoTecla = 20L,
            categoria = CategoriaTeclaMosaico.DIRECCION,
            accion = TipoAccionTeclaMosaico.DOWN,
        )
        assertFalse(flecha.consumido)
    }

    @Test
    fun alVolverConLasEtiquetasOcultasSeMuestranYLaPrimeraFlechaActua() {
        val controlador = ControladorEtiquetasMosaico()
        assertTrue(controlador.ocultarPorInactividad())

        controlador.reanudar(menuAbiertoAhora = false)

        assertTrue(controlador.visibles)
        val flecha = controlador.procesarTecla(
            codigoTecla = 20L,
            categoria = CategoriaTeclaMosaico.DIRECCION,
            accion = TipoAccionTeclaMosaico.DOWN,
        )
        assertFalse(flecha.consumido)
        assertTrue(controlador.ocultarPorInactividad())
    }

    @Test
    fun alCerrarElMenuLasEtiquetasQuedanVisiblesYPidenRearmarElTemporizador() {
        val controlador = ControladorEtiquetasMosaico()
        controlador.actualizarMenuAbierto(true)

        assertTrue(controlador.actualizarMenuAbierto(false))
        assertTrue(controlador.visibles)
        assertTrue(controlador.ocultarPorInactividad())
        // Sin cambio de estado no hay nada que rearmar
        assertFalse(controlador.actualizarMenuAbierto(false))
    }
}
