package dev.purpura.tv.ui.mosaico

import androidx.compose.ui.unit.Dp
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

    /** Ancho de la barra con un botón abierto en una píldora de [pildora], igual que lo reparte la fila. */
    private fun anchoBarra(medidas: MedidasBarraMenu, botones: Int, pildora: Dp): Dp =
        medidas.relleno * 2 + medidas.lado * (botones - 1) + minOf(pildora, medidas.anchoMaxPildora) +
            medidas.hueco * botones + 1.dp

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
                    PosicionSecundarios.entries.forEach { posicion ->
                        (0..3).forEach { secundarios ->
                            val video = calcularDisposicionMosaico(zona, alto, margen.toInt(), secundarios, posicion)
                                .principal
                            comprobarBarra(
                                caso = "$anchoPx $chat $tamano $posicion $secundarios secundarios",
                                video = video,
                                zona = zona,
                                densidad = densidadReal * tamano.factor,
                                margen = margen.toInt(),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun comprobarBarra(caso: String, video: RectanguloMosaico, zona: Int, densidad: Float, margen: Int) {
        val altoBarra = (62 * densidad).toInt()
        (5..8).forEach { botones ->
            val medidas = calcularMedidasBarraMenu((video.ancho / densidad).dp, (zona / densidad).dp, botones)
            val barraMaxima = (anchoBarra(medidas, botones, medidas.anchoMaxPildora).value * densidad).toInt()
            val barraComoda = (anchoBarra(medidas, botones, PILDORA_COMODA).value * densidad).toInt()
            val esquina = colocarBarraMenu(video, barraMaxima, altoBarra, zona, margen)

            assertTrue(caso, medidas.lado >= 40.dp)
            assertTrue(caso, medidas.anchoMaxPildora >= 120.dp)
            // Solo se sale del video grande con los botones ya en su tamaño más chico.
            assertTrue(caso, barraComoda <= video.ancho || medidas.lado == 40.dp)
            assertTrue(caso, esquina.x >= 0 && esquina.x + barraMaxima <= zona)
            assertTrue(caso, esquina.y >= video.y)
            assertEquals(caso, video.abajo - margen, esquina.y + altoBarra)
        }
    }

    /** Principal con 3 secundarios a 1080p y el chat mediano, como se midió en pantalla. */
    private fun video1080pConChat(posicion: PosicionSecundarios): RectanguloMosaico =
        calcularDisposicionMosaico(ZONA_1080P_CON_CHAT, 1048, 16, 3, posicion).principal

    private fun medidas1080pConChat(posicion: PosicionSecundarios, densidad: Float): MedidasBarraMenu =
        calcularMedidasBarraMenu(
            anchoVideo = (video1080pConChat(posicion).ancho / densidad).dp,
            anchoZona = (ZONA_1080P_CON_CHAT / densidad).dp,
            cantidadBotones = BOTONES_PRINCIPAL,
        )

    @Test
    fun enCompactoConSecundariosAUnLadoYChatLaBarraQuedaDentroDelVideo() {
        val densidad = 2f * TamanoInterfaz.COMPACTO.factor
        listOf(PosicionSecundarios.Derecha, PosicionSecundarios.Izquierda).forEach { posicion ->
            val video = video1080pConChat(posicion)
            val medidas = medidas1080pConChat(posicion, densidad)

            assertEquals(934, video.ancho)
            assertEquals(44.dp, medidas.lado)
            assertTrue(anchoBarra(medidas, BOTONES_PRINCIPAL, PILDORA_COMODA).value * densidad <= video.ancho)
        }
    }

    @Test
    fun enGrandeConSecundariosAUnLadoYChatSeSaleLoMinimoSinCortarElTexto() {
        val densidad = 2f * TamanoInterfaz.GRANDE.factor
        listOf(PosicionSecundarios.Derecha, PosicionSecundarios.Izquierda).forEach { posicion ->
            val medidas = medidas1080pConChat(posicion, densidad)
            val sobra = anchoBarra(medidas, BOTONES_PRINCIPAL, 257.dp).value * densidad -
                video1080pConChat(posicion).ancho

            assertEquals(40.dp, medidas.lado)
            assertTrue(medidas.anchoMaxPildora >= PILDORA_COMODA)
            assertEquals(106f, sobra, 1f)
        }
    }

    @Test
    fun enCompactoConSecundariosAbajoOArribaNoSeAchicaNada() {
        listOf(PosicionSecundarios.Abajo, PosicionSecundarios.Arriba).forEach { posicion ->
            assertEquals(46.dp, medidas1080pConChat(posicion, 2f * TamanoInterfaz.COMPACTO.factor).lado)
        }
    }

    @Test
    fun conSitioDeSobraNoSeAchicaNada() {
        assertEquals(46.dp, calcularMedidasBarraMenu(1_000.dp, 1_000.dp, 8).lado)
    }

    @Test
    fun conPocoSitioSeAchicanHuecosYBotonesHasta40() {
        val medidas = calcularMedidasBarraMenu(470.dp, 470.dp, 8)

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

    private companion object {
        const val ZONA_1080P_CON_CHAT = 1_350
        const val BOTONES_PRINCIPAL = 7
    }
}
