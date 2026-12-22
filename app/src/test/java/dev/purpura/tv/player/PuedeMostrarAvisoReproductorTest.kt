package dev.purpura.tv.player

import dev.purpura.tv.datos.avisos.AvisoDirecto
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.player.stream.OrigenStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PuedeMostrarAvisoReproductorTest {

    private fun crearAviso(login: String) = AvisoDirecto(
        directo = Directo(
            login = login,
            nombreVisible = login,
            titulo = "Directo de $login",
            categoria = "Just Chatting",
            espectadores = 2_000,
            miniaturaUrl = null,
        ),
        otros = 0,
    )

    @Test
    fun mismoCanalConMayusculasDistintasNoSeMuestra() {
        assertFalse(
            puedeMostrarAvisoEnReproductor(
                aviso = crearAviso("Ibai"),
                origenActual = OrigenStream.Directo("ibai"),
                panelEscribirAbierto = false,
                listaCalidadAbierta = false,
            ),
        )
        assertFalse(
            puedeMostrarAvisoEnReproductor(
                aviso = crearAviso("midudev"),
                origenActual = OrigenStream.Directo("MIDUDEV"),
                panelEscribirAbierto = false,
                listaCalidadAbierta = false,
            ),
        )
    }

    @Test
    fun directoDistintoSinBloqueosSiSeMuestra() {
        assertTrue(
            puedeMostrarAvisoEnReproductor(
                aviso = crearAviso("midudev"),
                origenActual = OrigenStream.Directo("ibai"),
                panelEscribirAbierto = false,
                listaCalidadAbierta = false,
            ),
        )
    }

    @Test
    fun conPanelDeEscribirAbiertoNoSeMuestra() {
        assertFalse(
            puedeMostrarAvisoEnReproductor(
                aviso = crearAviso("midudev"),
                origenActual = OrigenStream.Directo("ibai"),
                panelEscribirAbierto = true,
                listaCalidadAbierta = false,
            ),
        )
    }

    @Test
    fun conListaDeCalidadesAbiertaNoSeMuestra() {
        assertFalse(
            puedeMostrarAvisoEnReproductor(
                aviso = crearAviso("midudev"),
                origenActual = OrigenStream.Directo("ibai"),
                panelEscribirAbierto = false,
                listaCalidadAbierta = true,
            ),
        )
    }

    @Test
    fun enVodSeMuestraSalvoCondicionBloqueante() {
        assertTrue(
            puedeMostrarAvisoEnReproductor(
                aviso = crearAviso("ibai"),
                origenActual = OrigenStream.Vod("234567890"),
                panelEscribirAbierto = false,
                listaCalidadAbierta = false,
            ),
        )
        assertFalse(
            puedeMostrarAvisoEnReproductor(
                aviso = crearAviso("ibai"),
                origenActual = OrigenStream.Vod("234567890"),
                panelEscribirAbierto = false,
                listaCalidadAbierta = true,
            ),
        )
    }

    @Test
    fun enClipSeMuestraSalvoCondicionBloqueante() {
        assertTrue(
            puedeMostrarAvisoEnReproductor(
                aviso = crearAviso("ibai"),
                origenActual = OrigenStream.Clip("ClipGenial123"),
                panelEscribirAbierto = false,
                listaCalidadAbierta = false,
            ),
        )
        assertFalse(
            puedeMostrarAvisoEnReproductor(
                aviso = crearAviso("ibai"),
                origenActual = OrigenStream.Clip("ClipGenial123"),
                panelEscribirAbierto = false,
                listaCalidadAbierta = true,
            ),
        )
    }
}
