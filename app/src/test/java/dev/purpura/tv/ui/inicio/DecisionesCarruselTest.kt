package dev.purpura.tv.ui.inicio

import androidx.compose.ui.unit.dp
import dev.purpura.tv.ui.comun.calcularDimensionesPantalla
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DecisionesCarruselTest {

    @Test
    fun `izquierda y derecha cambian de destacado y en los limites no dan la vuelta`() {
        assertEquals(AccionCarrusel.IrA(1), decidirTeclaCarrusel(TeclaCarrusel.DERECHA, 0, 3))
        assertEquals(AccionCarrusel.IrA(1), decidirTeclaCarrusel(TeclaCarrusel.IZQUIERDA, 2, 3))
        assertEquals(AccionCarrusel.Ignorar, decidirTeclaCarrusel(TeclaCarrusel.DERECHA, 2, 3))
        assertEquals(AccionCarrusel.Salir, decidirTeclaCarrusel(TeclaCarrusel.IZQUIERDA, 0, 3))
        assertEquals(AccionCarrusel.Ignorar, decidirTeclaCarrusel(TeclaCarrusel.DERECHA, 0, 1))
        assertEquals(AccionCarrusel.Salir, decidirTeclaCarrusel(TeclaCarrusel.IZQUIERDA, 0, 1))
    }

    @Test
    fun `al cambiar la lista sigue el mismo destacado o su vecino`() {
        val antes = listOf("a", "b", "c")
        assertEquals("a", elegirDestacado(emptyList(), antes, elegido = null))
        assertEquals("b", elegirDestacado(antes, listOf("x", "c", "b"), elegido = "b"))
        assertEquals("c", elegirDestacado(antes, listOf("a", "c"), elegido = "b"))
        assertEquals("b", elegirDestacado(antes, listOf("b", "a"), elegido = "c"))
        assertEquals("x", elegirDestacado(antes, listOf("x"), elegido = "b"))
        assertNull(elegirDestacado(antes, emptyList(), elegido = "b"))
    }

    @Test
    fun `el estado conserva lo que se veia aunque nadie lo haya movido`() {
        val estado = EstadoCarrusel()
        estado.fijar(listOf("a", "b", "c"))
        assertEquals(1, estado.indiceEn(listOf("x", "a", "b")))

        estado.elegir("c")
        assertEquals(2, estado.indiceEn(listOf("a", "b", "c")))
        estado.fijar(listOf("a", "b"))
        assertEquals(1, estado.indiceEn(listOf("a", "b")))
        assertEquals(0, estado.indiceEn(emptyList()))
    }

    @Test
    fun `ocupa como mucho el 45 por ciento del alto y deja ver las vecinas`() {
        listOf(640 to 360, 960 to 540, 1200 to 675, 1280 to 720, 1920 to 1080).forEach { (ancho, alto) ->
            val medidas = calcularMedidasCarrusel(calcularDimensionesPantalla(ancho.dp, alto.dp))
            assertTrue("$ancho", medidas.altoTotal.value <= alto * 0.45f + 0.01f)
            assertTrue("$ancho", medidas.altoTotal.value >= alto * 0.35f)
            assertTrue("$ancho", (medidas.ancho - medidas.anchoCentro).value / 2 >= 40f)
        }
    }

    @Test
    fun `la miniatura se pide al tamano del carrusel sin tocar el resto de la direccion`() {
        val base = "https://static-cdn.jtvnw.net/previews-ttv/live_user_canal-10x20"
        assertEquals(
            "$base-758x426.jpg?t=5",
            miniaturaDeTamano("$base-440x248.jpg?t=5", 758, 426),
        )
        assertEquals("$base-758x426.jpg", miniaturaDeTamano("$base-440x248.jpg", 758, 426))
        assertEquals("https://img.example/foto.png", miniaturaDeTamano("https://img.example/foto.png", 758, 426))
    }
}
