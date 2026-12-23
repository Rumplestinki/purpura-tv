package dev.purpura.tv.player.mosaico

import dev.purpura.tv.player.mosaico.BotonMenuMosaico.AGREGAR
import dev.purpura.tv.player.mosaico.BotonMenuMosaico.CALIDAD
import dev.purpura.tv.player.mosaico.BotonMenuMosaico.CALIDAD_DEMAS
import dev.purpura.tv.player.mosaico.BotonMenuMosaico.CHAT
import dev.purpura.tv.player.mosaico.BotonMenuMosaico.HACER_PRINCIPAL
import dev.purpura.tv.player.mosaico.BotonMenuMosaico.POSICION
import dev.purpura.tv.player.mosaico.BotonMenuMosaico.QUITAR
import dev.purpura.tv.player.mosaico.BotonMenuMosaico.REINTENTAR
import dev.purpura.tv.player.mosaico.BotonMenuMosaico.SONIDO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuMosaicoTest {

    private fun gestorCon(vararg logins: String) = GestorMosaico(logins.map { CanalMosaico(it, it) })

    @Test
    fun elPrincipalOfreceLaCalidadDeLosDemasYNoHacersePrincipal() {
        val estado = gestorCon("p", "a", "b").estado.value

        assertEquals(
            listOf(SONIDO, CALIDAD, QUITAR, CALIDAD_DEMAS, POSICION, CHAT, AGREGAR),
            estado.botonesMenu("p"),
        )
        assertEquals(CALIDAD, estado.botonInicialMenu("p"))
    }

    @Test
    fun elSecundarioOfreceHacersePrincipalYNoLaCalidadDeLosDemas() {
        assertEquals(
            listOf(SONIDO, CALIDAD, HACER_PRINCIPAL, QUITAR, POSICION, CHAT, AGREGAR),
            gestorCon("p", "a").estado.value.botonesMenu("a"),
        )
    }

    @Test
    fun elCaidoEmpiezaPorReintentar() {
        val gestor = gestorCon("p", "a")
        gestor.marcarDesconectado("a")
        gestor.actualizarEstadoRecuadro("p", EstadoRecuadro.Error)

        listOf("a", "p").forEach { login ->
            assertEquals(REINTENTAR, gestor.estado.value.botonesMenu(login).first())
            assertEquals(REINTENTAR, gestor.estado.value.botonInicialMenu(login))
        }
    }

    @Test
    fun conUnSoloDirectoNoSalenPosicionNiLaCalidadDeLosDemas() {
        assertEquals(
            listOf(SONIDO, CALIDAD, QUITAR, CHAT, AGREGAR),
            gestorCon("p").estado.value.botonesMenu("p"),
        )
    }

    @Test
    fun siAlQuitarUnDirectoDesapareceElBotonEnfocadoElFocoVaACalidad() {
        val gestor = gestorCon("p", "a")
        listOf(POSICION, CALIDAD_DEMAS, CHAT).forEach {
            assertEquals(it, gestor.estado.value.botonConFoco("p", it))
        }

        gestor.quitar("a")

        listOf(POSICION, CALIDAD_DEMAS).forEach {
            assertEquals(CALIDAD, gestor.estado.value.botonConFoco("p", it))
        }
        assertEquals(CHAT, gestor.estado.value.botonConFoco("p", CHAT))
    }

    @Test
    fun unRecuadroQueYaNoEstaNoTieneBotones() {
        assertTrue(gestorCon("p").estado.value.botonesMenu("otro").isEmpty())
    }

    @Test
    fun losBotonesDeCadaGrupoVanSeguidos() {
        val grupos = BotonMenuMosaico.entries.map { it.grupo }
        assertEquals(grupos.sorted(), grupos)
    }

    @Test
    fun cadaBotonMarcaLosRecuadrosALosQueAfecta() {
        val estado = gestorCon("p", "a", "b").estado.value

        listOf(REINTENTAR, SONIDO, CALIDAD, HACER_PRINCIPAL, QUITAR).forEach {
            assertEquals(listOf("a"), estado.recuadrosMarcados("a", it))
        }
        listOf(CALIDAD_DEMAS, POSICION).forEach {
            assertEquals(listOf("a", "b"), estado.recuadrosMarcados("p", it))
        }
        listOf(CHAT, AGREGAR).forEach {
            assertTrue(estado.recuadrosMarcados("p", it).isEmpty())
        }
    }

    @Test
    fun laTiraEsDelDirectoODeLosDemasYSeCierraSinCerrarElMenu() {
        val gestor = gestorCon("p", "a")
        gestor.abrirMenuOpciones("p")
        assertNull(gestor.estado.value.botonConTiraAbierta)

        gestor.abrirSelectorCalidad("p", paraLosDemas = true)
        assertEquals(CALIDAD_DEMAS, gestor.estado.value.botonConTiraAbierta)

        gestor.cerrarSelectorCalidad()
        assertNull(gestor.estado.value.botonConTiraAbierta)
        assertEquals("p", gestor.estado.value.menuOpcionesLogin)

        gestor.abrirSelectorCalidad("p")
        assertEquals(CALIDAD, gestor.estado.value.botonConTiraAbierta)
    }

    @Test
    fun conCalidadesMezcladasNoHayValorComunParaLosDemas() {
        val gestor = gestorCon("p", "a", "b")
        gestor.seleccionarCalidadSecundario("a", CalidadSecundario.P720)

        // El menú lo muestra como «Varias».
        assertNull(gestor.estado.value.calidadDemasComun)
    }
}
