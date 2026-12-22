package dev.purpura.tv.ui.reproductor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class BloqueInfoDirectoTest {

    @Test
    fun formatearTiempoDirectoCubre59s1hMasDe24hYHoraFutura() {
        val inicio = Instant.parse("2026-12-22T10:00:00Z")

        assertEquals("0:00", formatearTiempoDirecto(inicio, inicio))
        assertEquals("0:59", formatearTiempoDirecto(inicio, inicio.plusSeconds(59)))
        assertEquals("1:00:00", formatearTiempoDirecto(inicio, inicio.plusSeconds(3_600)))
        assertEquals(
            "4:52:33",
            formatearTiempoDirecto(inicio, inicio.plusSeconds(4 * 3_600L + 52 * 60L + 33L)),
        )
        assertEquals(
            "26:03:04",
            formatearTiempoDirecto(inicio, inicio.plusSeconds(26 * 3_600L + 3 * 60L + 4L)),
        )
        // Reloj del dispositivo atrasado respecto a started_at.
        assertEquals("0:00", formatearTiempoDirecto(inicio, inicio.minusSeconds(120)))
    }

    @Test
    fun formatearEspectadoresCompletosUsaSeparadorDeMiles() {
        assertEquals("0", formatearEspectadoresCompletos(0))
        assertEquals("0", formatearEspectadoresCompletos(-5))
        assertEquals("999", formatearEspectadoresCompletos(999))
        assertEquals("39,904", formatearEspectadoresCompletos(39_904))
        assertEquals("1,234,567", formatearEspectadoresCompletos(1_234_567))
    }

    @Test
    fun textosConDatosAusentesNoDejanSeparadoresSueltosNiNull() {
        assertNull(formatearLineaMetadatosDirecto(null, null, null))
        assertNull(formatearLineaMetadatosDirecto("", "   ", null))

        assertEquals(
            "Grand Theft Auto VI | 4:52:33 | 39,904 espectadores",
            formatearLineaMetadatosDirecto("Grand Theft Auto VI", "4:52:33", "39,904 espectadores"),
        )
        assertEquals(
            "Grand Theft Auto VI | 39,904 espectadores",
            formatearLineaMetadatosDirecto("Grand Theft Auto VI", null, "39,904 espectadores"),
        )
        assertEquals(
            "4:52:33 | 39,904 espectadores",
            formatearLineaMetadatosDirecto("", "4:52:33", "39,904 espectadores"),
        )
        assertEquals(
            "Grand Theft Auto VI | 4:52:33",
            formatearLineaMetadatosDirecto("Grand Theft Auto VI", "4:52:33", null),
        )
        assertEquals(
            "Grand Theft Auto VI",
            formatearLineaMetadatosDirecto("Grand Theft Auto VI", null, "  "),
        )
        assertEquals(
            "4:52:33",
            formatearLineaMetadatosDirecto(null, "4:52:33", null),
        )
        assertEquals(
            "39,904 espectadores",
            formatearLineaMetadatosDirecto("   ", "", "39,904 espectadores"),
        )

        val combinaciones = listOf(
            formatearLineaMetadatosDirecto(null, "1:00:00", null),
            formatearLineaMetadatosDirecto("Juego", null, "10 espectadores"),
            formatearLineaMetadatosDirecto("  ", "0:59", "5 espectadores"),
            formatearLineaMetadatosDirecto("Juego", "  ", null),
        ).filterNotNull()

        combinaciones.forEach { linea ->
            assertFalse("No debe contener 'null': $linea", linea.contains("null", ignoreCase = true))
            assertFalse("No debe empezar con separador: $linea", linea.startsWith("|") || linea.startsWith(" |"))
            assertFalse("No debe terminar con separador: $linea", linea.endsWith("|") || linea.endsWith("| "))
            assertFalse("No debe tener separadores dobles: $linea", linea.contains("| |"))
        }
    }

    @Test
    fun resolverNombreYEstadoVisibleNuncaMezclanCanalAnteriorConElNuevo() {
        assertEquals("Ibai", resolverNombreVisibleDirecto("Ibai", "ibai"))
        assertEquals("ibai", resolverNombreVisibleDirecto("   ", "ibai"))
        assertEquals("", resolverNombreVisibleDirecto(null, "   "))

        val estadoAnterior = EstadoInfoDirecto(
            loginCanal = "canal_anterior",
            nombreVisible = "Canal Anterior",
            avatarUrl = "https://cdn.ejemplo.test/ant.png",
            titulo = "Titulo anterior",
            categoria = "Categoria anterior",
            espectadores = 1234,
            iniciadoEn = Instant.parse("2026-12-22T10:00:00Z"),
        )
        val visibleAlCambiar = resolverInfoDirectoVisible(
            estadoActual = estadoAnterior,
            loginCanal = "Canal_Nuevo",
            nombreFallback = "Canal Nuevo",
        )

        assertEquals("canal_nuevo", visibleAlCambiar.loginCanal)
        assertEquals("Canal Nuevo", visibleAlCambiar.nombreVisible)
        assertNull(visibleAlCambiar.avatarUrl)
        assertNull(visibleAlCambiar.titulo)
        assertNull(visibleAlCambiar.categoria)
        assertNull(visibleAlCambiar.espectadores)
        assertNull(visibleAlCambiar.iniciadoEn)

        val visibleMismoCanal = resolverInfoDirectoVisible(
            estadoActual = estadoAnterior,
            loginCanal = "CANAL_ANTERIOR",
            nombreFallback = "Otro",
        )
        assertEquals(estadoAnterior, visibleMismoCanal)
    }
}
