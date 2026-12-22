package dev.purpura.tv.ui.canal

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class FormatoFechaDirectoTest {

    @Test
    fun hoyMananaYOtroDia() {
        assertEquals("Hoy, 20:00", formatear("2026-12-22T20:00:00Z"))
        assertEquals("Mañana, 18:30", formatear("2026-12-23T18:30:00Z"))
        assertEquals("sáb 26 dic, 21:00", formatear("2026-12-26T21:00:00Z"))
    }

    @Test
    fun cambioDeAno() {
        val nochevieja = "2026-12-31T12:00:00Z"
        assertEquals("Mañana, 00:30", formatear("2027-01-01T00:30:00Z", ahora = nochevieja))
        assertEquals("sáb 2 ene, 21:00", formatear("2027-01-02T21:00:00Z", ahora = nochevieja))
    }

    @Test
    fun laMedianocheEsLaDeLaZonaDeLaTv() {
        // 03:00 UTC del 23 son las 21:00 del 22 en Ciudad de México y las 12:00 del 23 en Tokio.
        val inicio = "2026-12-23T03:00:00Z"
        assertEquals("Hoy, 21:00", formatear(inicio, zona = "America/Mexico_City"))
        assertEquals("Mañana, 12:00", formatear(inicio, zona = "Asia/Tokyo"))

        // 06:00 UTC es justo la medianoche en Ciudad de México.
        assertEquals("Hoy, 23:59", formatear("2026-12-23T05:59:00Z", zona = "America/Mexico_City"))
        assertEquals("Mañana, 00:00", formatear("2026-12-23T06:00:00Z", zona = "America/Mexico_City"))
    }

    @Test
    fun formatoDe12Horas() {
        assertEquals("Hoy, 8:05 p. m.", formatear("2026-12-22T20:05:00Z", usar24Horas = false))
        assertEquals("Mañana, 12:00 a. m.", formatear("2026-12-23T00:00:00Z", usar24Horas = false))
    }

    private fun formatear(
        inicio: String,
        ahora: String = "2026-12-22T12:00:00Z",
        zona: String = "UTC",
        usar24Horas: Boolean = true,
    ): String = formatearFechaDirecto(
        inicio = Instant.parse(inicio),
        ahora = Instant.parse(ahora),
        zona = ZoneId.of(zona),
        idioma = Locale.forLanguageTag("es"),
        usar24Horas = usar24Horas,
        textoHoy = "Hoy",
        textoManana = "Mañana",
    ).replace('\u00A0', ' ')
}
