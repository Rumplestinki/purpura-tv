package dev.purpura.tv.player.mosaico

import dev.purpura.tv.ui.mosaico.RectanguloMosaico
import dev.purpura.tv.ui.mosaico.calcularDisposicionMosaico
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DisposicionMosaicoTest {

    private data class PantallaPrueba(
        val nombre: String,
        val ancho: Int,
        val alto: Int,
        val espaciado: Int,
    )

    private val pantallas = listOf(
        PantallaPrueba("720p", 1280, 720, 8),
        PantallaPrueba("1080p", 1920, 1080, 12),
        PantallaPrueba("4K", 3840, 2160, 24),
    )

    @Test
    fun cuatroPosicionesConDosYCuatroDirectosRespetan16a9LimitesYSinSolapamientos() {
        val cantidadesSecundarios = listOf(1, 2, 3) // 2, 3 y 4 directos

        pantallas.forEach { pantalla ->
            cantidadesSecundarios.forEach { cantidadSec ->
                PosicionSecundarios.entries.forEach { posicion ->
                    val disposicion = calcularDisposicionMosaico(
                        anchoTotal = pantalla.ancho,
                        altoTotal = pantalla.alto,
                        espaciado = pantalla.espaciado,
                        cantidadSecundarios = cantidadSec,
                        posicion = posicion,
                    )

                    assertEquals(cantidadSec, disposicion.secundarios.size)
                    val todos = listOf(disposicion.principal) + disposicion.secundarios

                    // Todos dentro de los límites y en 16:9
                    todos.forEach { rect ->
                        assertTrue("${pantalla.nombre} $posicion: ancho > 0", rect.ancho > 0)
                        assertTrue("${pantalla.nombre} $posicion: alto > 0", rect.alto > 0)
                        assertTrue("${pantalla.nombre} $posicion: x >= 0", rect.x >= 0)
                        assertTrue("${pantalla.nombre} $posicion: y >= 0", rect.y >= 0)
                        assertTrue(
                            "${pantalla.nombre} $posicion: derecha <= ancho",
                            rect.derecha <= pantalla.ancho,
                        )
                        assertTrue(
                            "${pantalla.nombre} $posicion: abajo <= alto",
                            rect.abajo <= pantalla.alto,
                        )
                        val relacion = rect.ancho.toFloat() / rect.alto.toFloat()
                        assertTrue(
                            "${pantalla.nombre} $posicion: relación 16:9 esperada (~1.778), real=$relacion",
                            abs(relacion - (16f / 9f)) < 0.03f,
                        )
                    }

                    // Ningún par de recuadros se solapa
                    for (i in todos.indices) {
                        for (j in i + 1 until todos.size) {
                            assertFalse(
                                "${pantalla.nombre} $posicion: solapamiento entre $i y $j",
                                seSolapan(todos[i], todos[j]),
                            )
                        }
                    }

                    // Ubicación relativa y proporciones esperadas
                    when (posicion) {
                        PosicionSecundarios.Derecha -> {
                            disposicion.secundarios.forEach { sec ->
                                assertTrue(sec.x >= disposicion.principal.derecha + pantalla.espaciado - 1)
                            }
                            assertColumnaVertical(disposicion.secundarios, pantalla.espaciado)
                            val proporcionAncho = disposicion.secundarios.first().ancho.toFloat() /
                                (pantalla.ancho - pantalla.espaciado).toFloat()
                            assertTrue(
                                "${pantalla.nombre} Derecha: ancho secundario ~30%, real=$proporcionAncho",
                                proporcionAncho in 0.25f..0.32f,
                            )
                        }

                        PosicionSecundarios.Izquierda -> {
                            disposicion.secundarios.forEach { sec ->
                                assertTrue(disposicion.principal.x >= sec.derecha + pantalla.espaciado - 1)
                            }
                            assertColumnaVertical(disposicion.secundarios, pantalla.espaciado)
                            val proporcionAncho = disposicion.secundarios.first().ancho.toFloat() /
                                (pantalla.ancho - pantalla.espaciado).toFloat()
                            assertTrue(
                                "${pantalla.nombre} Izquierda: ancho secundario ~30%, real=$proporcionAncho",
                                proporcionAncho in 0.25f..0.32f,
                            )
                        }

                        PosicionSecundarios.Abajo -> {
                            disposicion.secundarios.forEach { sec ->
                                assertTrue(sec.y >= disposicion.principal.abajo + pantalla.espaciado - 1)
                            }
                            assertFilaHorizontal(disposicion.secundarios, pantalla.espaciado)
                            assertCentradoHorizontalmente(disposicion.principal, pantalla.ancho)
                            val proporcionAlto = disposicion.secundarios.first().alto.toFloat() /
                                (pantalla.alto - pantalla.espaciado).toFloat()
                            assertTrue(
                                "${pantalla.nombre} Abajo: alto secundario ~28%, real=$proporcionAlto",
                                proporcionAlto in 0.24f..0.30f,
                            )
                        }

                        PosicionSecundarios.Arriba -> {
                            disposicion.secundarios.forEach { sec ->
                                assertTrue(disposicion.principal.y >= sec.abajo + pantalla.espaciado - 1)
                            }
                            assertFilaHorizontal(disposicion.secundarios, pantalla.espaciado)
                            assertCentradoHorizontalmente(disposicion.principal, pantalla.ancho)
                            val proporcionAlto = disposicion.secundarios.first().alto.toFloat() /
                                (pantalla.alto - pantalla.espaciado).toFloat()
                            assertTrue(
                                "${pantalla.nombre} Arriba: alto secundario ~28%, real=$proporcionAlto",
                                proporcionAlto in 0.24f..0.30f,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun sinSecundariosPrincipalOcupaPantallaCompletaEn16a9() {
        val disposicion = calcularDisposicionMosaico(
            anchoTotal = 1920,
            altoTotal = 1080,
            espaciado = 12,
            cantidadSecundarios = 0,
            posicion = PosicionSecundarios.Abajo,
        )

        assertTrue(disposicion.secundarios.isEmpty())
        assertEquals(RectanguloMosaico(0, 0, 1920, 1080), disposicion.principal)
    }

    private fun assertColumnaVertical(
        secundarios: List<RectanguloMosaico>,
        espaciado: Int,
    ) {
        for (i in 1 until secundarios.size) {
            assertEquals(secundarios[0].x, secundarios[i].x)
            assertEquals(secundarios[i - 1].abajo + espaciado, secundarios[i].y)
        }
    }

    private fun assertFilaHorizontal(
        secundarios: List<RectanguloMosaico>,
        espaciado: Int,
    ) {
        for (i in 1 until secundarios.size) {
            assertEquals(secundarios[0].y, secundarios[i].y)
            assertEquals(secundarios[i - 1].derecha + espaciado, secundarios[i].x)
        }
    }

    private fun assertCentradoHorizontalmente(
        rect: RectanguloMosaico,
        anchoTotal: Int,
    ) {
        val margenIzquierdo = rect.x
        val margenDerecho = anchoTotal - rect.derecha
        assertTrue(
            "Principal centrado horizontalmente: izq=$margenIzquierdo, der=$margenDerecho",
            abs(margenIzquierdo - margenDerecho) <= 1,
        )
    }

    private fun seSolapan(a: RectanguloMosaico, b: RectanguloMosaico): Boolean =
        a.x < b.derecha && a.derecha > b.x && a.y < b.abajo && a.abajo > b.y
}
