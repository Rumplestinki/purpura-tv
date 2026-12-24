package dev.purpura.tv.ui.comun

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiezasTarjetasTest {

    private val morado = Color(0xFFBF94FF)

    @Test
    fun `el titulo resalta solo su trozo aunque se repita la palabra`() {
        val titulo = componerTitulo(TituloFila("Canales de", "de", "recomendados"), morado)

        assertEquals("Canales de de recomendados", titulo.text)
        val tramo = titulo.spanStyles.single()
        assertEquals(11 to 13, tramo.start to tramo.end)
        assertEquals(morado, tramo.item.color)
    }

    @Test
    fun `los trozos vacios del titulo no dejan espacios`() {
        assertEquals("En vivo ahora", componerTitulo(TituloFila("En vivo ahora"), morado).text)
        assertEquals("Juegos", componerTitulo(TituloFila("", "Juegos"), morado).text)
        assertEquals("Más de IRL", componerTitulo(TituloFila("Más de ", " IRL "), morado).text)
    }

    @Test
    fun `una pestana que ya se ve entera no mueve la barra`() {
        assertEquals(0f, desplazamientoPestana(inicio = 8f, ancho = 100f, anchoVisible = 400f, margen = 8f), 0f)
        assertEquals(0f, desplazamientoPestana(inicio = 292f, ancho = 100f, anchoVisible = 400f, margen = 8f), 0f)
    }

    @Test
    fun `una pestana cortada queda entera y con su margen`() {
        assertEquals(-58f, desplazamientoPestana(inicio = -50f, ancho = 100f, anchoVisible = 400f, margen = 8f), 0f)
        assertEquals(58f, desplazamientoPestana(inicio = 350f, ancho = 100f, anchoVisible = 400f, margen = 8f), 0f)
    }

    @Test
    fun `una pestana mas ancha que la barra se ve desde su principio`() {
        assertEquals(42f, desplazamientoPestana(inicio = 50f, ancho = 900f, anchoVisible = 400f, margen = 8f), 0f)
    }

    @Test
    fun `el progreso queda entre cero y uno`() {
        assertEquals(0f, fraccionVisible(-0.5f), 0f)
        assertEquals(0.4f, fraccionVisible(0.4f), 0f)
        assertEquals(1f, fraccionVisible(1.7f), 0f)
        assertEquals(0f, fraccionVisible(Float.NaN), 0f)
    }

    @Test
    fun `la descripcion se salta los datos que faltan`() {
        assertEquals("Minecraft, 12 espectadores", unirDescripcion("Minecraft", "", "12 espectadores"))
    }

    @Test
    fun `el marco de la tarjeta enfocada no toca a la vecina`() {
        listOf(411 to 891, 640 to 360, 960 to 540, 1067 to 600, 1200 to 675, 1280 to 720, 1920 to 1080)
            .forEach { (ancho, alto) ->
                val d = calcularDimensionesPantalla(ancho.dp, alto.dp)
                val aumento = d.anchoTarjeta.value * (ESCALA_FOCO_TARJETA - 1f) / 2f
                // El borde se dibuja centrado en el contorno: solo sale la mitad.
                val borde = GrosorFocoTarjeta.value * ESCALA_FOCO_TARJETA / 2f
                assertTrue(
                    "$ancho: sale ${aumento + borde} y hay ${d.separacionTarjetas}",
                    aumento + borde <= d.separacionTarjetas.value,
                )
            }
    }

    @Test
    fun `el titulo solo se desliza si tiene foco, no cabe y hay animaciones`() {
        assertTrue(debeDesplazarTitulo(enfocada = true, desborda = true, animaciones = true))
        assertFalse(debeDesplazarTitulo(enfocada = false, desborda = true, animaciones = true))
        assertFalse(debeDesplazarTitulo(enfocada = true, desborda = false, animaciones = true))
        assertFalse(debeDesplazarTitulo(enfocada = true, desborda = true, animaciones = false))
    }

    @Test
    fun `con las animaciones apagadas en el sistema no hay desplazamiento`() {
        assertFalse(animacionesActivas(0f))
        assertFalse(animacionesActivas(-1f))
        assertTrue(animacionesActivas(1f))
        assertTrue(animacionesActivas(0.5f))
    }

    @Test
    fun `la duracion suma las vueltas con su pausa y un margen`() {
        // Cada vuelta: (300 + 100) px a 200 px/s = 2000 ms, más 1000 ms de pausa; dos vueltas y 300 ms de margen.
        assertEquals(
            6300L,
            duracionDesplazamientoMs(300f, 100f, 200f, vueltas = 2, pausaMs = 1000L),
        )
    }

    @Test
    fun `la duracion es cero si no hay velocidad ni vueltas`() {
        assertEquals(0L, duracionDesplazamientoMs(300f, 100f, 0f, vueltas = 2, pausaMs = 1000L))
        assertEquals(0L, duracionDesplazamientoMs(300f, 100f, 200f, vueltas = 0, pausaMs = 1000L))
    }

    @Test
    fun `el texto no cabe solo si supera el ancho del hueco`() {
        assertTrue(textoNoCabe(anchoTextoPx = 400f, anchoHuecoPx = 300f))
        assertFalse(textoNoCabe(anchoTextoPx = 300f, anchoHuecoPx = 300f))
        assertFalse(textoNoCabe(anchoTextoPx = 300.5f, anchoHuecoPx = 300f))
        assertFalse(textoNoCabe(anchoTextoPx = 400f, anchoHuecoPx = 0f))
    }
}
