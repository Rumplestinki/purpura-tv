package dev.purpura.tv.ui.comun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.time.Duration
import java.time.Instant
import javax.xml.parsers.DocumentBuilderFactory

class FormatoHaceTest {

    private val ahora = Instant.parse("2026-12-23T18:00:00Z")

    private fun hace(pasado: Duration) = calcularHace(ahora.minus(pasado), ahora)

    @Test
    fun `menos de un minuto es ahora mismo`() {
        assertEquals(TiempoHace(UnidadHace.AHORA_MISMO), hace(Duration.ZERO))
        assertEquals(TiempoHace(UnidadHace.AHORA_MISMO), hace(Duration.ofSeconds(59)))
    }

    @Test
    fun `un instante futuro es ahora mismo`() {
        assertEquals(TiempoHace(UnidadHace.AHORA_MISMO), hace(Duration.ofSeconds(-1)))
        assertEquals(TiempoHace(UnidadHace.AHORA_MISMO), hace(Duration.ofDays(-400)))
    }

    @Test
    fun `minutos hasta la hora`() {
        assertEquals(TiempoHace(UnidadHace.MINUTOS, 1), hace(Duration.ofSeconds(60)))
        assertEquals(TiempoHace(UnidadHace.MINUTOS, 2), hace(Duration.ofMinutes(2)))
        assertEquals(TiempoHace(UnidadHace.MINUTOS, 59), hace(Duration.ofSeconds(3_599)))
    }

    @Test
    fun `horas hasta el dia`() {
        assertEquals(TiempoHace(UnidadHace.HORAS, 1), hace(Duration.ofHours(1)))
        assertEquals(TiempoHace(UnidadHace.HORAS, 23), hace(Duration.ofHours(24).minusSeconds(1)))
    }

    @Test
    fun `ayer va de 24 a 48 horas`() {
        assertEquals(TiempoHace(UnidadHace.AYER), hace(Duration.ofHours(24)))
        assertEquals(TiempoHace(UnidadHace.AYER), hace(Duration.ofHours(48).minusSeconds(1)))
    }

    @Test
    fun `dias hasta el mes`() {
        assertEquals(TiempoHace(UnidadHace.DIAS, 2), hace(Duration.ofDays(2)))
        assertEquals(TiempoHace(UnidadHace.DIAS, 13), hace(Duration.ofDays(13)))
        assertEquals(TiempoHace(UnidadHace.DIAS, 29), hace(Duration.ofDays(30).minusSeconds(1)))
    }

    @Test
    fun `meses hasta el ano sin llegar nunca a doce`() {
        assertEquals(TiempoHace(UnidadHace.MESES, 1), hace(Duration.ofDays(30)))
        assertEquals(TiempoHace(UnidadHace.MESES, 2), hace(Duration.ofDays(60)))
        assertEquals(TiempoHace(UnidadHace.MESES, 11), hace(Duration.ofDays(364)))
    }

    @Test
    fun `anos`() {
        assertEquals(TiempoHace(UnidadHace.ANOS, 1), hace(Duration.ofDays(365)))
        assertEquals(TiempoHace(UnidadHace.ANOS, 1), hace(Duration.ofDays(729)))
        assertEquals(TiempoHace(UnidadHace.ANOS, 2), hace(Duration.ofDays(730)))
    }

    @Test
    fun `cada unidad tiene su singular y su plural`() {
        val esperados = mapOf(
            "hace_minutos" to ("minuto" to "minutos"),
            "hace_horas" to ("hora" to "horas"),
            "hace_dias" to ("día" to "días"),
            "hace_meses" to ("mes" to "meses"),
            "hace_anos" to ("año" to "años"),
        )
        val textos = leerPlurales()

        esperados.forEach { (nombre, formas) ->
            assertEquals("hace %1\$d ${formas.first}", textos[nombre to "one"])
            assertEquals("hace %1\$d ${formas.second}", textos[nombre to "other"])
        }
    }

    @Test
    fun `la forma corta tambien tiene singular y plural`() {
        val textos = leerPlurales()

        assertEquals("%1\$d mes", textos["hace_meses_corto" to "one"])
        assertEquals("%1\$d meses", textos["hace_meses_corto" to "other"])
        assertEquals("%1\$d año", textos["hace_anos_corto" to "one"])
        assertEquals("%1\$d años", textos["hace_anos_corto" to "other"])
    }

    @Test
    fun `las vistas se acortan desde diez mil`() {
        assertEquals("0", formatearVistasCortas(-3))
        assertEquals("9257", formatearVistasCortas(9_257))
        assertEquals("9999", formatearVistasCortas(9_999))
        assertEquals("10 mil", formatearVistasCortas(10_000))
        assertEquals("12,3 mil", formatearVistasCortas(12_345))
        assertEquals("1,2 M", formatearVistasCortas(1_189_087))
    }

    @Test
    fun `una fecha que no se entiende no da instante`() {
        assertEquals(ahora, leerInstante(" 2026-12-23T18:00:00Z "))
        assertNull(leerInstante(""))
        assertNull(leerInstante("ayer"))
    }

    private fun leerPlurales(): Map<Pair<String, String>, String> {
        val items = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/values/strings_tarjetas.xml"))
            .getElementsByTagName("item")
        return (0 until items.length).map { items.item(it) }.associate { item ->
            val nombre = item.parentNode.attributes.getNamedItem("name").nodeValue
            val cantidad = item.attributes.getNamedItem("quantity").nodeValue
            (nombre to cantidad) to item.textContent
        }
    }
}
