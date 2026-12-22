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

    private fun carga(
        buscando: Boolean = false,
        primerFotograma: Boolean = false,
        soloAudio: Boolean = false,
        sonando: Boolean = false,
        almacenando: Boolean = false,
    ) = decidirCargaVisible(buscando, primerFotograma, soloAudio, sonando, almacenando)

    @Test
    fun `buscando el video se ve la carga inicial aunque haya buffer`() {
        assertEquals(CargaVisible.INICIAL, carga(buscando = true, almacenando = true))
    }

    @Test
    fun `llenando el buffer sin fotograma sigue la carga inicial`() {
        assertEquals(CargaVisible.INICIAL, carga(almacenando = true))
        assertEquals(CargaVisible.INICIAL, carga())
    }

    @Test
    fun `con el primer fotograma desaparece la carga`() {
        assertEquals(CargaVisible.NINGUNA, carga(primerFotograma = true))
    }

    @Test
    fun `en solo audio termina al sonar y no con fotograma`() {
        assertEquals(CargaVisible.INICIAL, carga(soloAudio = true))
        assertEquals(CargaVisible.NINGUNA, carga(soloAudio = true, sonando = true))
    }

    @Test
    fun `buffer a mitad de video corto no muestra anillo y largo si`() {
        assertEquals(CargaVisible.NINGUNA, carga(primerFotograma = true, almacenando = false))
        assertEquals(CargaVisible.BUFFER, carga(primerFotograma = true, almacenando = true))
    }

    @Test
    fun `un cambio de canal vuelve a la carga inicial`() {
        assertEquals(CargaVisible.NINGUNA, carga(primerFotograma = true))
        assertEquals(CargaVisible.INICIAL, carga(buscando = true))
    }

    @Test
    fun `en solo audio nunca se dibuja el anillo de buffer`() {
        assertEquals(CargaVisible.NINGUNA, carga(soloAudio = true, sonando = true, almacenando = true))
    }
}
