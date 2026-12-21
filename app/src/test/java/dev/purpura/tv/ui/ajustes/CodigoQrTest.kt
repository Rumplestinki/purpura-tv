package dev.purpura.tv.ui.ajustes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodigoQrTest {

    @Test
    fun generarMatrizQrProduceMatrizCuadradaNoVaciaConModulosValidos() {
        val url = "https://www.twitch.tv/activate?device-code=ABCD-EFGH"

        val matriz = generarMatrizQr(url)

        // Versión mínima de QR (21x21) + margen quiet zone por defecto (4 * 2 = 8) -> >= 29
        assertTrue(matriz.tamano >= 29)
        val activos = matriz.totalActivos()
        val total = matriz.tamano * matriz.tamano
        assertTrue("La matriz QR debe contener módulos activos", activos > 0)
        assertTrue("La matriz QR debe contener módulos inactivos", activos < total)

        // Quiet zone: todo el borde exterior debe ser blanco (false)
        for (i in 0 until matriz.tamano) {
            assertFalse(matriz[i, 0])
            assertFalse(matriz[i, matriz.tamano - 1])
            assertFalse(matriz[0, i])
            assertFalse(matriz[matriz.tamano - 1, i])
        }
    }

    @Test
    fun generarMatrizQrRespetaTamanoMinimoSolicitado() {
        val matriz = generarMatrizQr(
            contenido = "https://www.twitch.tv/activate",
            tamanoMinimo = 128,
            margenModulos = 4,
        )

        assertEquals(128, matriz.tamano)
        assertTrue(matriz.totalActivos() > 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun generarMatrizQrConContenidoVacioLanzaExcepcion() {
        generarMatrizQr("   ")
    }
}
