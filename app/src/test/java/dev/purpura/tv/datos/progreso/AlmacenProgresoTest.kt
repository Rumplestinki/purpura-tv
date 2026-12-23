package dev.purpura.tv.datos.progreso

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlmacenProgresoTest {

    private class PersistenciaEnMemoria(
        var contenido: String? = null,
    ) : PersistenciaProgreso {
        override fun leer(): String? = contenido
        override fun escribir(valor: String) {
            contenido = valor
        }
    }

    @Test
    fun `guardar y leer persiste y restaura correctamente`() {
        val persistencia = PersistenciaEnMemoria()
        var ahora = 1_000L
        val almacen = AlmacenProgreso(persistencia, reloj = { ahora })

        almacen.guardar(
            idVod = "vod-1",
            titulo = "Directo de prueba",
            canal = "CanalUno",
            miniaturaUrl = "https://static-cdn.jtvnw.net/cf_vods/thumb1.jpg",
            posicionMs = 120_000L,
            duracionMs = 3_600_000L,
        )

        val esperado = listOf(
            ProgresoVod(
                idVod = "vod-1",
                titulo = "Directo de prueba",
                canal = "CanalUno",
                miniaturaUrl = "https://static-cdn.jtvnw.net/cf_vods/thumb1.jpg",
                posicionMs = 120_000L,
                duracionMs = 3_600_000L,
                actualizadoEn = 1_000L,
            ),
        )
        assertEquals(esperado, almacen.progresos.value)
        assertEquals(esperado.first(), almacen.obtenerPorId("vod-1"))

        val almacenNuevo = AlmacenProgreso(persistencia, reloj = { ahora })
        assertEquals(esperado, almacenNuevo.progresos.value)
    }

    @Test
    fun `ordena del mas reciente al mas antiguo`() {
        val persistencia = PersistenciaEnMemoria()
        val almacen = AlmacenProgreso(persistencia)

        almacen.guardar(progreso("v1", actualizadoEn = 100L))
        almacen.guardar(progreso("v2", actualizadoEn = 300L))
        almacen.guardar(progreso("v3", actualizadoEn = 200L))

        assertEquals(listOf("v2", "v3", "v1"), almacen.progresos.value.map { it.idVod })
    }

    @Test
    fun `el mismo vod se actualiza sin duplicarse y sube al inicio`() {
        val persistencia = PersistenciaEnMemoria()
        val almacen = AlmacenProgreso(persistencia)

        almacen.guardar(progreso("v1", posicionMs = 60_000L, actualizadoEn = 100L))
        almacen.guardar(progreso("v2", posicionMs = 90_000L, actualizadoEn = 200L))
        almacen.guardar(
            progreso(
                id = "v1",
                canal = "",
                miniaturaUrl = null,
                posicionMs = 300_000L,
                actualizadoEn = 400L,
            ),
        )

        val lista = almacen.progresos.value
        assertEquals(2, lista.size)
        assertEquals(listOf("v1", "v2"), lista.map { it.idVod })
        assertEquals(300_000L, lista.first().posicionMs)
        assertEquals("Canal v1", lista.first().canal)
        assertEquals("https://img.example/v1.jpg", lista.first().miniaturaUrl)
    }

    @Test
    fun `limita la lista a un maximo de 20 elementos conservando los mas recientes`() {
        val persistencia = PersistenciaEnMemoria()
        val almacen = AlmacenProgreso(persistencia)

        for (i in 1..25) {
            almacen.guardar(progreso("vod-$i", actualizadoEn = i * 1_000L))
        }

        val lista = almacen.progresos.value
        assertEquals(MAX_PROGRESOS_VOD, lista.size)
        assertEquals("vod-25", lista.first().idVod)
        assertEquals("vod-6", lista.last().idVod)
        assertNull(almacen.obtenerPorId("vod-5"))
    }

    @Test
    fun `menos de 30 segundos vistos no se guarda y 30 segundos exactos si`() {
        val persistencia = PersistenciaEnMemoria()
        val almacen = AlmacenProgreso(persistencia)

        almacen.guardar(progreso("corto-0", posicionMs = 0L, duracionMs = 600_000L))
        almacen.guardar(progreso("corto-29", posicionMs = 29_999L, duracionMs = 600_000L))
        assertTrue(almacen.progresos.value.isEmpty())

        almacen.guardar(progreso("valido-30", posicionMs = 30_000L, duracionMs = 600_000L))
        assertEquals(listOf("valido-30"), almacen.progresos.value.map { it.idVod })
    }

    @Test
    fun `al alcanzar el 95 por ciento o mas se considera terminado y se quita`() {
        val persistencia = PersistenciaEnMemoria()
        val almacen = AlmacenProgreso(persistencia)
        val duracion = 1_000_000L

        almacen.guardar(progreso("v1", posicionMs = 940_000L, duracionMs = duracion, actualizadoEn = 100L))
        assertEquals(listOf("v1"), almacen.progresos.value.map { it.idVod })

        almacen.guardar(progreso("v1", posicionMs = 950_000L, duracionMs = duracion, actualizadoEn = 200L))
        assertTrue(almacen.progresos.value.isEmpty())

        almacen.guardar(progreso("v2", posicionMs = 990_000L, duracionMs = duracion, actualizadoEn = 300L))
        assertTrue(almacen.progresos.value.isEmpty())
    }

    @Test
    fun `un directo de 10 horas no se olvida hasta que quedan menos de 5 minutos`() {
        val almacen = AlmacenProgreso(PersistenciaEnMemoria())
        val minuto = 60_000L
        val duracion = 600L * minuto

        listOf(29L, 5L).forEach { restante ->
            almacen.guardar(progreso("largo", posicionMs = duracion - restante * minuto, duracionMs = duracion))
            assertEquals(listOf("largo"), almacen.progresos.value.map { it.idVod })
        }

        almacen.guardar(progreso("largo", posicionMs = duracion - 2L * minuto, duracionMs = duracion))
        assertTrue(almacen.progresos.value.isEmpty())
    }

    @Test
    fun `duracion desconocida cero o negativa no se guarda`() {
        val persistencia = PersistenciaEnMemoria()
        val almacen = AlmacenProgreso(persistencia)

        almacen.guardar(progreso("sin-duracion", posicionMs = 120_000L, duracionMs = 0L))
        almacen.guardar(progreso("duracion-negativa", posicionMs = 120_000L, duracionMs = -5_000L))

        assertTrue(almacen.progresos.value.isEmpty())
    }

    @Test
    fun `json danado devuelve lista vacia sin lanzar excepcion`() {
        val persistencia = PersistenciaEnMemoria(contenido = "{esto no es json valido[[")
        val almacen = AlmacenProgreso(persistencia)

        assertTrue(almacen.progresos.value.isEmpty())
        assertTrue(deserializarProgresos("not-json").isEmpty())
        assertTrue(deserializarProgresos("").isEmpty())
        assertTrue(deserializarProgresos(null).isEmpty())
    }

    @Test
    fun `quitar elimina solo el vod indicado`() {
        val persistencia = PersistenciaEnMemoria()
        val almacen = AlmacenProgreso(persistencia)

        almacen.guardar(progreso("v1", actualizadoEn = 100L))
        almacen.guardar(progreso("v2", actualizadoEn = 200L))
        almacen.guardar(progreso("v3", actualizadoEn = 300L))

        almacen.quitar("v2")

        assertEquals(listOf("v3", "v1"), almacen.progresos.value.map { it.idVod })
        assertNull(almacen.obtenerPorId("v2"))
        val recargado = AlmacenProgreso(persistencia)
        assertEquals(listOf("v3", "v1"), recargado.progresos.value.map { it.idVod })
    }

    @Test
    fun `calcula tiempo restante con y sin horas`() {
        val min = 60_000L
        val hora = 60 * min

        assertEquals(TiempoRestante.MenosDeUnMinuto, calcularTiempoRestante(59 * min + 30_000L, 60 * min))
        assertEquals(TiempoRestante.MenosDeUnMinuto, calcularTiempoRestante(60 * min, 60 * min))
        assertEquals(TiempoRestante.SoloMinutos(1L), calcularTiempoRestante(59 * min, 60 * min))
        assertEquals(TiempoRestante.SoloMinutos(24L), calcularTiempoRestante(36 * min, 60 * min))
        assertEquals(TiempoRestante.SoloHoras(1L), calcularTiempoRestante(30 * min, 90 * min))
        assertEquals(TiempoRestante.HorasYMinutos(1L, 15L), calcularTiempoRestante(45 * min, 2 * hora))
        assertEquals(TiempoRestante.SoloHoras(2L), calcularTiempoRestante(0L, 2 * hora))
        assertEquals(TiempoRestante.HorasYMinutos(2L, 30L), calcularTiempoRestante(30 * min, 3 * hora))
    }

    @Test
    fun `formatea posicion para continuando desde con y sin horas`() {
        assertEquals("00:45", formatearPosicionContinuar(45_000L))
        assertEquals("12:34", formatearPosicionContinuar((12 * 60 + 34) * 1_000L))
        assertEquals("1:05:12", formatearPosicionContinuar((3_600 + 5 * 60 + 12) * 1_000L))
        assertEquals("2:00:00", formatearPosicionContinuar(7_200 * 1_000L))
        assertEquals("00:00", formatearPosicionContinuar(-5_000L))
    }

    @Test
    fun `calcula fraccion de progreso acotada entre 0 y 1`() {
        assertEquals(0f, calcularFraccionProgreso(30_000L, 0L), 0.0001f)
        assertEquals(0.5f, calcularFraccionProgreso(50_000L, 100_000L), 0.0001f)
        assertEquals(1f, calcularFraccionProgreso(120_000L, 100_000L), 0.0001f)
        assertEquals(0f, calcularFraccionProgreso(-10_000L, 100_000L), 0.0001f)
    }

    private fun progreso(
        id: String,
        titulo: String = "Video $id",
        canal: String = "Canal $id",
        miniaturaUrl: String? = "https://img.example/$id.jpg",
        posicionMs: Long = 120_000L,
        duracionMs: Long = 3_600_000L,
        actualizadoEn: Long = 1_000L,
    ) = ProgresoVod(
        idVod = id,
        titulo = titulo,
        canal = canal,
        miniaturaUrl = miniaturaUrl,
        posicionMs = posicionMs,
        duracionMs = duracionMs,
        actualizadoEn = actualizadoEn,
    )
}
