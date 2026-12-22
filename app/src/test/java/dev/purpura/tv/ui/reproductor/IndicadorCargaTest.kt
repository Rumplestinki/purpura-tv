package dev.purpura.tv.ui.reproductor

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IndicadorCargaTest {
    @Test
    fun `el retraso del anillo de buffer es de 500 ms`() {
        assertEquals(500L, RETRASO_ANILLO_BUFFER_MS)
    }

    @Test
    fun `el anillo respeta el tamano minimo en pantallas bajas`() {
        val medidas = medidasAnillo(100.dp)
        assertEquals(40.dp, medidas.diametro)
    }

    @Test
    fun `el anillo respeta el tamano maximo en pantallas altas`() {
        val medidas = medidasAnillo(2000.dp)
        assertEquals(88.dp, medidas.diametro)
    }

    @Test
    fun `el grosor es proporcional al diametro y visible`() {
        val medidas = medidasAnillo(540.dp)
        assertTrue(medidas.grosor.value >= 3f)
        assertTrue(medidas.grosor < medidas.diametro / 5)
    }
}
