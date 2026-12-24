package dev.purpura.tv.ui.explorar

import dev.purpura.tv.datos.catalogo.CategoriaCatalogo
import dev.purpura.tv.datos.catalogo.EtiquetaCatalogo
import dev.purpura.tv.datos.catalogo.FiltroDirectos
import dev.purpura.tv.datos.catalogo.FiltrosDisponibles
import dev.purpura.tv.datos.catalogo.IdiomaDirecto
import dev.purpura.tv.datos.catalogo.OrdenDirectos
import dev.purpura.tv.datos.modelo.Directo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FiltrosExplorarTest {

    private val shooter = EtiquetaCatalogo("s", "Shooter")
    private val rpg = EtiquetaCatalogo("r", "RPG")
    private val accion = EtiquetaCatalogo("a", "Acción")

    private fun categoria(id: String) = CategoriaCatalogo(id = id, nombre = "Categoría $id", caratulaUrl = null)

    private fun directo(login: String, vararg etiquetas: String) = Directo(
        login = login,
        nombreVisible = login,
        titulo = "Título",
        categoria = "Just Chatting",
        espectadores = 1,
        etiquetas = etiquetas.toList(),
    )

    @Test
    fun sinLaWebSoloQuedaElAccesoAMusica() {
        assertEquals(AccesoExplorar.entries.toList(), accesosVisibles(webDisponible = true))
        assertEquals(listOf(AccesoExplorar.MUSICA), accesosVisibles(webDisponible = false))
    }

    @Test
    fun quitarFiltrosSoloSaleConAlgunFiltroPuesto() {
        val base = listOf(BotonFiltro.ETIQUETAS, BotonFiltro.ORDEN_CATEGORIAS)
        val ordenadas = EleccionCategorias(orden = OrdenCategorias.RECOMENDADO)

        assertEquals(base, botonesCategorias(FiltrosDisponibles.TODOS, ordenadas))
        assertEquals(
            base + BotonFiltro.QUITAR,
            botonesCategorias(FiltrosDisponibles.TODOS, EleccionCategorias(etiquetas = listOf(rpg))),
        )
    }

    @Test
    fun conLaWebCaidaSeEscondenLosFiltrosQueNoFuncionan() {
        val categorias = EleccionCategorias(etiquetas = listOf(rpg))
        assertEquals(emptyList<BotonFiltro>(), botonesCategorias(FiltrosDisponibles.NINGUNO, categorias))

        val conEtiqueta = EleccionCanales(etiqueta = "esports")
        assertEquals(listOf(BotonFiltro.IDIOMA), botonesCanales(FiltrosDisponibles.SOLO_IDIOMA, conEtiqueta))
        assertEquals(
            listOf(BotonFiltro.IDIOMA, BotonFiltro.QUITAR),
            botonesCanales(FiltrosDisponibles.SOLO_IDIOMA, conEtiqueta.copy(idioma = IdiomaDirecto.ESPANOL)),
        )
    }

    @Test
    fun losFiltrosDeCanalesSeCombinanConLaCategoria() {
        val eleccion = EleccionCanales(IdiomaDirecto.ESPANOL, "DropsActivados", OrdenDirectos.RECIENTES)

        assertEquals(
            FiltroDirectos("21779", IdiomaDirecto.ESPANOL, "DropsActivados", OrdenDirectos.RECIENTES),
            eleccion.aFiltro("21779"),
        )
        assertNull(eleccion.aFiltro().idCategoria)
    }

    @Test
    fun elOrdenDeLasEtiquetasMarcadasNoEsUnCambio() {
        val una = EleccionCategorias(etiquetas = listOf(shooter, rpg))

        assertTrue(mismaEleccion(una, EleccionCategorias(etiquetas = listOf(rpg, shooter))))
        assertFalse(mismaEleccion(una, EleccionCategorias(etiquetas = listOf(rpg))))
        assertFalse(mismaEleccion(una, una.copy(orden = OrdenCategorias.RECOMENDADO)))
    }

    @Test
    fun recomendadoSubeTusCategoriasSinInventarNiPerderNinguna() {
        val lista = listOf("1", "2", "3", "4").map(::categoria)

        assertEquals(
            listOf("4", "2", "1", "3"),
            ordenarRecomendadas(lista, listOf("4", "no-esta", "2")).map { it.id },
        )
        assertEquals(lista, ordenarRecomendadas(lista, emptyList()))
    }

    @Test
    fun lasEtiquetasMasRepetidasNoDistinguenMayusculasNiCuentanDosVecesUnCanal() {
        val directos = listOf(
            directo("a", "Español", "español", "RPG"),
            directo("b", "ESPAÑOL", "Drops"),
            directo("c", "Drops", "español", " "),
        )

        assertEquals(listOf("Español", "Drops", "RPG"), etiquetasMasRepetidas(directos))
    }

    @Test
    fun laEtiquetaElegidaSiempreSaleEnElPanel() {
        assertEquals(listOf("esports", "Drops"), opcionesEtiquetaCanal("esports", listOf("Drops")))
        assertEquals(listOf("Esports"), opcionesEtiquetaCanal("esports", listOf("Esports")))
        assertEquals(listOf("Drops"), opcionesEtiquetaCanal(null, listOf("Drops")))
        assertEquals(listOf(rpg, shooter), opcionesEtiquetas(listOf(rpg), listOf(shooter)))
        assertEquals(listOf(shooter, rpg), opcionesEtiquetas(listOf(rpg), listOf(shooter, rpg)))
    }

    @Test
    fun laEtiquetaEscritaSeLimpia() {
        assertEquals("DropsActivados", limpiarEtiquetaEscrita(" #Drops Activados "))
        assertEquals(LONGITUD_MAX_ETIQUETA, limpiarEtiquetaEscrita("a".repeat(40))?.length)
        assertNull(limpiarEtiquetaEscrita(" # "))
    }

    @Test
    fun elBotonDeEtiquetasResumeLoElegido() {
        assertEquals(ResumenEtiquetas.Ninguna, resumirEtiquetas(emptyList()))
        assertEquals(ResumenEtiquetas.Nombres("Shooter, RPG"), resumirEtiquetas(listOf(shooter, rpg)))
        assertEquals(ResumenEtiquetas.YMas("Shooter", 2), resumirEtiquetas(listOf(shooter, rpg, accion)))
    }

    @Test
    fun laCategoriaAbiertaTomaDeLaListaLoQueLeFalta() {
        val abierta = categoria("1").copy(caratulaUrl = "propia")
        val cargada = categoria("1").copy(espectadores = 50, etiquetas = listOf(rpg))

        assertEquals(cargada.copy(caratulaUrl = "propia"), completarCategoria(abierta, listOf(categoria("2"), cargada)))
        assertEquals(abierta, completarCategoria(abierta, listOf(categoria("2"))))
    }

    @Test
    fun elPanelEmpiezaEnLaElegidaOEnLaPrimera() {
        val opciones = listOf("a", "b", "c").map { OpcionPanel(it, it, elegida = it == "b") }

        assertEquals(1, indiceInicialPanel(opciones))
        assertEquals(0, indiceInicialPanel(opciones.map { it.copy(elegida = false) }))
        assertEquals(0, indiceInicialPanel(emptyList()))
    }
}
