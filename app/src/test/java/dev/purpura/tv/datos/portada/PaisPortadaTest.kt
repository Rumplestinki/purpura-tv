package dev.purpura.tv.datos.portada

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class PaisPortadaTest {

    @Test
    fun laZonaHorariaMandaSobreElIdioma() {
        assertEquals("MX", elegirPais(regionZona = "MX", regionIdioma = "ES"))
    }

    @Test
    fun sinPaisEnLaZonaValeElDelIdioma() {
        assertEquals("AR", elegirPais(regionZona = "001", regionIdioma = "ar"))
        assertEquals("AR", elegirPais(regionZona = null, regionIdioma = "AR"))
    }

    @Test
    fun paisDesconocidoOFueraDeLaTablaNoTieneEtiquetas() {
        assertNull(elegirPais(regionZona = "001", regionIdioma = ""))
        assertNull(elegirPais(regionZona = null, regionIdioma = "419"))
        assertTrue(etiquetasDePais(null).isEmpty())
        assertTrue(etiquetasDePais("JP").isEmpty())
    }

    @Test
    fun lasEtiquetasSeComparanSinAcentosNiMayusculas() {
        val mexico = etiquetasDePais("MX")
        for (etiqueta in listOf("México", "MEXICO", "Mèxico", "mexicano", "Mexicana", "Mexa", "MX")) {
            assertTrue(etiqueta, esDePais(directo("a", etiquetas = listOf("Español", etiqueta)), mexico))
        }
        assertFalse(esDePais(directo("a", etiquetas = listOf("Español", "NuevoMexico", "Perú")), mexico))
        assertTrue(esDePais(directo("a", etiquetas = listOf("España")), etiquetasDePais("ES")))
        assertFalse(esDePais(directo("a", etiquetas = listOf("Español")), etiquetasDePais("ES")))
    }

    @Test
    fun lasEtiquetasDeLaTablaYaEstanNormalizadas() {
        for (pais in Locale.getISOCountries()) {
            for (etiqueta in etiquetasDePais(pais)) assertEquals(etiqueta, normalizarEtiqueta(etiqueta))
        }
    }

    @Test
    fun elIdiomaEsElDelSistemaConElCodigoDeTwitch() {
        assertEquals("es", idiomaTwitch(Locale.forLanguageTag("es-MX")))
        assertEquals("id", idiomaTwitch(Locale.forLanguageTag("id-ID")))
        assertEquals("no", idiomaTwitch(Locale.forLanguageTag("nb-NO")))
        assertEquals("en", idiomaTwitch(Locale.ROOT))
    }
}
