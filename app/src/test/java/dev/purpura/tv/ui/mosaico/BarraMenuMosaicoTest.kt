package dev.purpura.tv.ui.mosaico

import androidx.compose.ui.unit.dp
import dev.purpura.tv.player.mosaico.PosicionSecundarios
import dev.purpura.tv.ui.comun.TamanoInterfaz
import dev.purpura.tv.ui.comun.calcularAnchoPanelChat
import dev.purpura.tv.ui.reproductor.AnchoChat
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BarraMenuMosaicoTest {

    /** Ancho de la barra con un botón abierto al máximo, igual que lo reparte la fila. */
    private fun anchoTotal(medidas: MedidasBarraMenu, botones: Int): Float =
        (medidas.relleno * 2 + medidas.lado * (botones - 1) + medidas.anchoMaxPildora +
            medidas.hueco * botones + 1.dp).value

    @Test
    fun cabeEnTodasLasTelesTamanosChatsYPosiciones() {
        val anchosChat = listOf(null) + AnchoChat.entries
        // 720p, 1080p y 4K: las tres son 960 x 540 dp.
        listOf(1280, 1920, 3840).forEach { anchoPx ->
            val altoPx = anchoPx * 9 / 16
            val densidadReal = anchoPx / 960f
            anchosChat.forEach { chat ->
                val chatPx = chat?.let { calcularAnchoPanelChat(960.dp, it).value * densidadReal } ?: 0f
                val margen = 10 * densidadReal
                val zona = (anchoPx - chatPx - margen * 2).roundToInt()
                val alto = (altoPx - margen * 2).roundToInt()
                TamanoInterfaz.entries.forEach { tamano ->
                    val densidad = densidadReal * tamano.factor
                    (5..8).forEach { botones ->
                        val medidas = calcularMedidasBarraMenu((zona / densidad).dp, botones)
                        val barraPx = (anchoTotal(medidas, botones) * densidad).toInt()
                        val caso = "$anchoPx $chat $tamano $botones botones"

                        assertTrue(caso, medidas.lado >= 40.dp)
                        assertTrue(caso, medidas.anchoMaxPildora >= 120.dp)
                        assertTrue(caso, barraPx <= zona)
                        comprobarColocacion(caso, zona, alto, barraPx, (62 * densidad).toInt(), margen.toInt())
                    }
                }
            }
        }
    }

    private fun comprobarColocacion(caso: String, zona: Int, alto: Int, ancho: Int, altoBarra: Int, margen: Int) {
        PosicionSecundarios.entries.forEach { posicion ->
            (0..3).forEach { secundarios ->
                val video = calcularDisposicionMosaico(zona, alto, margen, secundarios, posicion).principal
                val esquina = colocarBarraMenu(video, ancho, altoBarra, zona, margen)

                assertTrue("$caso $posicion", esquina.x >= 0 && esquina.x + ancho <= zona)
                assertTrue("$caso $posicion", esquina.y >= video.y)
                assertEquals("$caso $posicion", video.abajo - margen, esquina.y + altoBarra)
            }
        }
    }

    @Test
    fun conSitioDeSobraNoSeAchicaNada() {
        assertEquals(46.dp, calcularMedidasBarraMenu(1_000.dp, 8).lado)
    }

    @Test
    fun conPocoSitioSeAchicanHuecosYBotonesHasta40() {
        val medidas = calcularMedidasBarraMenu(470.dp, 8)

        assertEquals(40.dp, medidas.lado)
        assertEquals(2.dp, medidas.hueco)
    }

    @Test
    fun seCentraEnElVideoGrandeYSoloSeApartaParaNoSalirse() {
        val ancho = RectanguloMosaico(x = 100, y = 0, ancho = 600, alto = 300)
        assertEquals(200, colocarBarraMenu(ancho, 400, 50, 1_000, 10).x)

        val pegadoALaIzquierda = RectanguloMosaico(x = 0, y = 0, ancho = 300, alto = 300)
        assertEquals(0, colocarBarraMenu(pegadoALaIzquierda, 400, 50, 1_000, 10).x)

        val pegadoALaDerecha = RectanguloMosaico(x = 700, y = 0, ancho = 300, alto = 300)
        assertEquals(600, colocarBarraMenu(pegadoALaDerecha, 400, 50, 1_000, 10).x)
    }

    @Test
    fun conVariasElFocoDeLaTiraVaAAuto() {
        assertEquals(0, indiceFocoTira(-1))
        assertEquals(2, indiceFocoTira(2))
    }
}
