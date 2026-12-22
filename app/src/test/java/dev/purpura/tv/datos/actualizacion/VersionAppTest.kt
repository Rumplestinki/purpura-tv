package dev.purpura.tv.datos.actualizacion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionAppTest {

    @Test
    fun comparaNumerosYNoTexto() {
        assertTrue(VersionApp.analizar("0.10.0")!! > VersionApp.analizar("0.9.1")!!)
        assertTrue(VersionApp.analizar("1.0.0")!! > VersionApp.analizar("0.99.99")!!)
        assertTrue(VersionApp.analizar("0.2.1")!! > VersionApp.analizar("0.2.0")!!)
        assertEquals(VersionApp.analizar("0.2.0"), VersionApp.analizar("0.2.0"))
    }

    @Test
    fun aceptaLaVDelante() {
        assertEquals(VersionApp(0, 3, 0), VersionApp.analizar("v0.3.0"))
        assertEquals("0.3.0", VersionApp.analizar("v0.3.0").toString())
    }

    @Test
    fun rechazaLoQueNoSeaNNN() {
        listOf("", "  ", "0.3", "0.3.0.1", "v", "a.b.c", "0.3.0-beta", "V0.3.0", "0.3.x", "-1.0.0", "0. 3.0")
            .forEach { assertNull("«$it» debería rechazarse", VersionApp.analizar(it)) }
        assertNull(VersionApp.analizar(null))
    }
}
