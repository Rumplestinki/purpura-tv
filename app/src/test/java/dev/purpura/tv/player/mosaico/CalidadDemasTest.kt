package dev.purpura.tv.player.mosaico

import dev.purpura.tv.player.PistaVideo
import dev.purpura.tv.player.mosaico.CalidadSecundario.AUTO
import dev.purpura.tv.player.mosaico.CalidadSecundario.P360
import dev.purpura.tv.player.mosaico.CalidadSecundario.P480
import dev.purpura.tv.player.mosaico.CalidadSecundario.P720
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalidadDemasTest {

    /** Principal «p» con todas las resoluciones y los secundarios indicados, sin pistas aún. */
    private fun gestorCon(vararg secundarios: String): GestorMosaico =
        GestorMosaico((listOf("p") + secundarios).map { CanalMosaico(it, it) }).apply {
            pistas("p", 1080, 720, 480, 360)
        }

    private fun GestorMosaico.pistas(login: String, vararg alturas: Int) = actualizarPistasDisponibles(
        login,
        alturas.mapIndexed { indice, alto ->
            PistaVideo(alto = alto, fps = 30f, bitrate = alto * 2_000, indiceGrupo = 0, indicePista = indice)
        },
    )

    private fun GestorMosaico.calidad(login: String) = estado.value.buscarPorLogin(login)?.calidadEfectiva
    private val GestorMosaico.comun get() = estado.value.calidadDemasComun

    @Test
    fun ponLaMismaATodosYSoloDevuelveLosQueCambian() {
        val gestor = gestorCon("a", "b")
        gestor.seleccionarCalidadSecundario("a", P720)
        assertNull(gestor.comun)

        assertEquals(listOf("b"), gestor.seleccionarCalidadDemas(P720))

        assertEquals(P720, gestor.calidad("a"))
        assertEquals(P720, gestor.calidad("b"))
        assertEquals(P720, gestor.comun)
        assertTrue(gestor.seleccionarCalidadDemas(P720).isEmpty())
    }

    @Test
    fun conResolucionesMezcladasCadaUnoTomaLaMasCercanaYCuentaComoIgual() {
        val gestor = gestorCon("a", "b", "c")
        gestor.pistas("a", 720, 480)
        gestor.pistas("b", 480, 360)
        gestor.pistas("c", 720)

        assertEquals(listOf(AUTO, P360, P480, P720), gestor.estado.value.opcionesCalidadDemas)

        gestor.seleccionarCalidadDemas(P720)
        assertEquals(listOf(P720, P480, P720), listOf("a", "b", "c").map { gestor.calidad(it) })
        assertEquals(P720, gestor.comun)

        // Sin ninguna por debajo, la más baja que tenga.
        gestor.seleccionarCalidadDemas(P360)
        assertEquals(listOf(P480, P360, P720), listOf("a", "b", "c").map { gestor.calidad(it) })
        assertEquals(P360, gestor.comun)
    }

    @Test
    fun soloSeOfrecenLasQueTieneAlgunoYElSinResolucionesConocidasQuedaEnAuto() {
        val gestor = gestorCon("a", "b")
        gestor.pistas("a", 480)
        gestor.pistas("b", 1080)

        assertEquals(listOf(AUTO, P480), gestor.estado.value.opcionesCalidadDemas)
        gestor.seleccionarCalidadDemas(P480)

        assertEquals(AUTO, gestor.calidad("b"))
        assertEquals(P480, gestor.comun)
    }

    @Test
    fun autoTambienSePuedePonerATodos() {
        val gestor = gestorCon("a", "b")

        gestor.seleccionarCalidadDemas(AUTO)

        assertEquals(AUTO, gestor.calidad("a"))
        assertEquals(AUTO, gestor.comun)
    }

    @Test
    fun elAnadidoDespuesLaToma() {
        val gestor = gestorCon("a")
        gestor.seleccionarCalidadDemas(P720)
        gestor.agregar(CanalMosaico("b", "b"))
        assertEquals(P720, gestor.calidad("b"))

        gestor.pistas("b", 1080, 480)
        assertEquals(P480, gestor.calidad("b"))
        assertEquals(P720, gestor.comun)
    }

    @Test
    fun elPrincipalLaTomaAlPasarASecundario() {
        val gestor = gestorCon("a", "b")
        gestor.pistas("p", 1080, 480)
        gestor.seleccionarCalidadDemas(P360)

        gestor.intercambiarConPrincipal("a")

        assertEquals(P480, gestor.calidad("p"))
        assertEquals(P360, gestor.comun)
    }

    @Test
    fun cambiarUnoAManoSoloAfectaAEseYLosDemasLaRecuerdan() {
        val gestor = gestorCon("a", "b")
        gestor.seleccionarCalidadDemas(P360)

        gestor.seleccionarCalidadSecundario("a", P720)
        assertEquals(P720, gestor.calidad("a"))
        assertEquals(P360, gestor.calidad("b"))
        assertNull(gestor.comun)

        // Ni unas pistas nuevas ni pasar por principal le quitan lo elegido a mano.
        gestor.pistas("a", 720, 480, 360)
        gestor.intercambiarConPrincipal("a")
        gestor.intercambiarConPrincipal("p")
        assertEquals(P720, gestor.calidad("a"))

        gestor.agregar(CanalMosaico("c", "c"))
        assertEquals(P360, gestor.calidad("c"))
    }

    @Test
    fun laBajadaAutomaticaMandaYElComunReflejaLaReal() {
        val gestor = gestorCon("a", "b")
        gestor.pistas("a", 720, 480, 360)
        gestor.pistas("b", 720, 480, 360)
        gestor.seleccionarCalidadDemas(P720)

        gestor.manejarFalloSecundario("a", causa = CausaDegradacion.Tirones)
        assertEquals(P480, gestor.calidad("a"))
        assertNull(gestor.comun)

        gestor.manejarFalloSecundario("b", causa = CausaDegradacion.Tirones)
        assertEquals(P480, gestor.comun)

        // Volver a leer las pistas no le devuelve la que no aguantó; pedirla otra vez, sí.
        gestor.pistas("a", 720, 480, 360)
        assertEquals(P480, gestor.calidad("a"))
        gestor.seleccionarCalidadDemas(P720)
        assertEquals(P720, gestor.calidad("a"))
    }

    @Test
    fun laBajadaPorElPrincipalTampocoSeDeshaceAlLlegarPistas() {
        val gestor = gestorCon("a", "b")
        gestor.seleccionarCalidadDemas(P720)

        gestor.bajarSecundariosUnEscalon()
        gestor.pistas("a", 720, 480, 360)

        assertEquals(P480, gestor.calidad("a"))
        assertEquals(P480, gestor.comun)
    }

    @Test
    fun lasPistasQueLleganTardeUsanLaPedidaYNoLaRebajada() {
        val gestor = gestorCon("a")
        gestor.seleccionarCalidadDemas(P720)

        gestor.pistas("a", 480)
        assertEquals(P480, gestor.calidad("a"))

        gestor.pistas("a", 720, 480)
        assertEquals(P720, gestor.calidad("a"))
    }

    @Test
    fun laRecomendacionDelAparatoQueLlegaTardeNoLaPisa() {
        val gestor = gestorCon("a", "b")
        gestor.seleccionarCalidadDemas(P720)

        gestor.aplicarCalidadInicialRecomendada(P360)

        assertEquals(P720, gestor.comun)
    }

    @Test
    fun conUnSoloSecundarioFuncionaIgualYSinSecundariosNoHaceNada() {
        val uno = gestorCon("a")
        assertEquals(listOf("a"), uno.seleccionarCalidadDemas(P360))
        assertEquals(P360, uno.comun)

        val ninguno = gestorCon()
        val antes = ninguno.estado.value
        assertTrue(ninguno.seleccionarCalidadDemas(P360).isEmpty())
        assertEquals(antes, ninguno.estado.value)
        assertTrue(antes.opcionesCalidadDemas.isEmpty())
        assertNull(antes.calidadDemasComun)
    }

    @Test
    fun noCierraElMenuNiElSelector() {
        val gestor = gestorCon("a")
        gestor.abrirMenuOpciones("a")
        gestor.abrirSelectorCalidad("a")

        gestor.seleccionarCalidadDemas(P360)

        assertEquals("a", gestor.estado.value.menuOpcionesLogin)
        assertEquals("a", gestor.estado.value.selectorCalidadLogin)
    }
}
