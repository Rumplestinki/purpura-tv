package dev.purpura.tv.ui.explorar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocoExplorarTest {

    @Test
    fun devuelveLaCategoriaAbiertaYSuIndiceSiSigueEnLaLista() {
        val claves = (1..24).map { it.toString() }

        assertEquals(DestinoFoco(clave = "2", indice = 1), resolverDestinoFoco(claves, "2"))
        assertEquals(DestinoFoco(clave = "19", indice = 18), resolverDestinoFoco(claves, "19"))
    }

    @Test
    fun siLaCategoriaYaNoEstaEnLaListaVuelveALaPrimera() {
        val claves = listOf("1", "2", "3")

        assertEquals(DestinoFoco(clave = "1", indice = 0), resolverDestinoFoco(claves, "999"))
        assertEquals(DestinoFoco(clave = "1", indice = 0), resolverDestinoFoco(claves, null))
    }

    @Test
    fun devuelveNullSiLaListaEstaVacia() {
        assertNull(resolverDestinoFoco(emptyList(), "2"))
        assertNull(resolverDestinoFoco(emptyList(), null))
    }

    private val idioma = claveFiltro(BotonFiltro.IDIOMA)
    private val etiqueta = claveFiltro(BotonFiltro.ETIQUETA)
    private val quitar = claveFiltro(BotonFiltro.QUITAR)
    private val irl = claveAcceso(AccesoExplorar.IRL)

    @Test
    fun loQueSigueALaVistaConservaElFoco() {
        assertNull(destinoSiSeEsconde(null, listOf(CLAVE_PESTANAS)))
        assertNull(destinoSiSeEsconde(idioma, listOf(CLAVE_PESTANAS, idioma)))
    }

    @Test
    fun siSeEscondeUnFiltroOUnAccesoElFocoPasaALasPestanas() {
        assertEquals(CLAVE_PESTANAS, destinoSiSeEsconde(etiqueta, listOf(CLAVE_PESTANAS, idioma)))
        assertEquals(CLAVE_PESTANAS, destinoSiSeEsconde(irl, listOf(CLAVE_PESTANAS)))
    }

    @Test
    fun enUnaCategoriaSinPestanasElFocoPasaAlPrimerFiltro() {
        assertEquals(idioma, destinoSiSeEsconde(etiqueta, listOf(idioma)))
    }

    @Test
    fun alQuitarLosFiltrosElFocoSeQuedaEnLaBarra() {
        assertEquals(idioma, destinoSiSeEsconde(quitar, listOf(CLAVE_PESTANAS, idioma, etiqueta)))
        assertEquals(CLAVE_PESTANAS, destinoSiSeEsconde(quitar, listOf(CLAVE_PESTANAS)))
    }

    @Test
    fun alCerrarUnPanelElFocoVuelveASuBotonSiSigueAhi() {
        assertEquals(etiqueta, destinoTrasPanel(BotonFiltro.ETIQUETA, listOf(CLAVE_PESTANAS, idioma, etiqueta)))
        assertEquals(CLAVE_PESTANAS, destinoTrasPanel(BotonFiltro.ETIQUETA, listOf(CLAVE_PESTANAS, idioma)))
    }

    @Test
    fun desdeLaPrimeraFilaSeSubeALosFiltrosOSiNoHayALasPestanas() {
        assertEquals(idioma, claveSobreRejilla(listOf(irl, CLAVE_PESTANAS, idioma, etiqueta)))
        assertEquals(CLAVE_PESTANAS, claveSobreRejilla(listOf(irl, CLAVE_PESTANAS)))
    }

    @Test
    fun arribaDelTodoSoloSeDesplazaParaLoQueNoSeVeEntero() {
        assertTrue(sobraDesplazar(arribaDelTodo = true, inicio = 250f, tamano = 260f, visible = 675f))
        assertFalse(sobraDesplazar(arribaDelTodo = true, inicio = 510f, tamano = 260f, visible = 675f))
        assertFalse(sobraDesplazar(arribaDelTodo = false, inicio = 250f, tamano = 260f, visible = 675f))
    }

    @Test
    fun soloLosAvisosDeSesionOcupanTodaLaPantalla() {
        assertFalse(tieneCabecera(claveDe(EstadoLista.SinSesion)))
        assertFalse(tieneCabecera(claveDe(EstadoLista.SesionCaducada)))
        assertTrue(tieneCabecera(claveDe(EstadoLista.Cargando)))
        assertTrue(tieneCabecera(claveDe(EstadoLista.Error("x"))))
        assertEquals("listo_vacio", claveDe(EstadoLista.Listo(emptyList<String>())))
    }
}
