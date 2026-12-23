package dev.purpura.tv.ui.avisos

import dev.purpura.tv.datos.modelo.Directo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DecisionAvisoTest {

    private fun directo(login: String, espectadores: Int = 1_000, titulo: String = "") = Directo(
        login = login,
        nombreVisible = login,
        titulo = titulo,
        categoria = "Just Chatting",
        espectadores = espectadores,
        miniaturaUrl = null,
    )

    private fun decidir(
        nuevos: List<Directo> = emptyList(),
        pendientes: List<DirectoPendiente> = emptyList(),
        enPantalla: List<String> = emptyList(),
        panelAbierto: Boolean = false,
        ahoraMs: Long = 0L,
    ) = decidirAviso(
        pendientes = pendientes,
        nuevos = nuevos,
        canalesEnPantalla = enPantalla,
        panelAbierto = panelAbierto,
        ahoraMs = ahoraMs,
    )

    @Test
    fun viendoElDeMasPublicoSeAnunciaElOtroSinContarElQueSeVe() {
        val aviso = decidir(
            nuevos = listOf(directo("a", 5_000), directo("b", 800)),
            enPantalla = listOf("a"),
        ).mostrar

        assertEquals("b", aviso?.directo?.login)
        assertEquals(0, aviso?.otros)
    }

    @Test
    fun viendoElDeMenosPublicoNoCuentaEnYNMas() {
        val aviso = decidir(
            nuevos = listOf(directo("a", 800), directo("b", 5_000)),
            enPantalla = listOf("A"),
        ).mostrar

        assertEquals("b", aviso?.directo?.login)
        assertEquals(0, aviso?.otros)
    }

    @Test
    fun enElMosaicoSeQuitanTodosLosSuyos() {
        val aviso = decidir(
            nuevos = listOf(directo("a", 900), directo("b", 800), directo("c", 10), directo("d", 20)),
            enPantalla = listOf("a", " B "),
        ).mostrar

        assertEquals(listOf("d", "c"), aviso?.directos?.map { it.login })
        assertEquals(1, aviso?.otros)
    }

    @Test
    fun siTodosSeEstanViendoNoHayAviso() {
        val decision = decidir(nuevos = listOf(directo("a")), enPantalla = listOf("a"))

        assertNull(decision.mostrar)
        assertTrue(decision.pendientes.isEmpty())
    }

    @Test
    fun conPanelAbiertoSeGuardaYAlCerrarSale() {
        val guardado = decidir(nuevos = listOf(directo("a")), panelAbierto = true, ahoraMs = 1_000L)
        assertNull(guardado.mostrar)

        val alCerrar = decidir(pendientes = guardado.pendientes, ahoraMs = 60_000L)
        assertEquals("a", alCerrar.mostrar?.directo?.login)
        assertTrue(alCerrar.pendientes.isEmpty())
    }

    @Test
    fun dosGuardadosSeJuntanSinRepetirCanalYConLosDatosMasNuevos() {
        val primero = decidir(
            nuevos = listOf(directo("a", 100, "viejo"), directo("b", 500)),
            panelAbierto = true,
        )
        val segundo = decidir(
            nuevos = listOf(directo("A", 900, "nuevo"), directo("c", 50)),
            pendientes = primero.pendientes,
            panelAbierto = true,
            ahoraMs = 120_000L,
        )

        val aviso = decidir(pendientes = segundo.pendientes, ahoraMs = 130_000L).mostrar

        assertEquals(listOf("A", "b", "c"), aviso?.directos?.map { it.login })
        assertEquals("nuevo", aviso?.directo?.titulo)
    }

    @Test
    fun elGuardadoCaducaPasadosCincoMinutosPeroNoElQueLlegoDespues() {
        val pendientes = listOf(
            DirectoPendiente(directo("viejo", 9_000), llegadaMs = 0L),
            DirectoPendiente(directo("reciente"), llegadaMs = 200_000L),
        )

        val justoALosCinco = decidir(pendientes = pendientes, ahoraMs = VIGENCIA_AVISO_PENDIENTE_MS)
        assertEquals(2, justoALosCinco.mostrar?.directos?.size)

        val pasados = decidir(pendientes = pendientes, ahoraMs = VIGENCIA_AVISO_PENDIENTE_MS + 1L)
        assertEquals(listOf("reciente"), pasados.mostrar?.directos?.map { it.login })
    }

    @Test
    fun elGuardadoQueSeAnadioAlMosaicoYaNoSeAnuncia() {
        val guardado = decidir(nuevos = listOf(directo("a")), panelAbierto = true)

        assertNull(decidir(pendientes = guardado.pendientes, enPantalla = listOf("a")).mostrar)
    }
}
