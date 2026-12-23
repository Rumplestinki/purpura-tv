package dev.purpura.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import dev.purpura.tv.R
import dev.purpura.tv.player.stream.OrigenStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextosErrorReproductorTest {

    private val directo = OrigenStream.Directo("canal")
    private val vod = OrigenStream.Vod("1")
    private val clip = OrigenStream.Clip("c")

    /** DataSpec necesita un Uri de Android; la excepción solo lo guarda. */
    @Suppress("UNCHECKED_CAST")
    private fun <T> sinValor(): T = null as T

    @OptIn(UnstableApi::class)
    private fun errorHttp(codigo: Int): IOException = HttpDataSource.InvalidResponseCodeException(
        codigo,
        null,
        null,
        emptyMap(),
        sinValor<DataSpec>(),
        ByteArray(0),
    )

    private fun envolver(error: Throwable, veces: Int): Throwable =
        (1..veces).fold(error) { causa, _ -> IOException(causa) }

    @Test
    fun `cada familia de codigos tiene su texto`() {
        assertEquals(R.string.reproductor_error_generico, mapearMotivoError(1999))
        assertEquals(R.string.reproductor_error_red, mapearMotivoError(2000))
        assertEquals(R.string.reproductor_error_red, mapearMotivoError(2999))
        assertEquals(R.string.reproductor_error_formato, mapearMotivoError(3000))
        assertEquals(R.string.reproductor_error_decodificador, mapearMotivoError(4999))
        assertEquals(R.string.reproductor_error_generico, mapearMotivoError(5000))
    }

    @Test
    fun `restringido distingue el directo del resto`() {
        assertEquals(R.string.reproductor_error_directo_restringido, mensajeRestringido(directo))
        assertEquals(R.string.reproductor_error_vod_restringido, mensajeRestringido(vod))
        assertEquals(R.string.reproductor_error_vod_restringido, mensajeRestringido(clip))
    }

    @Test
    fun `no encontrado depende del origen`() {
        assertEquals(R.string.reproductor_error_generico, mensajeNoEncontrado(directo))
        assertEquals(R.string.reproductor_error_vod_no_encontrado, mensajeNoEncontrado(vod))
        assertEquals(R.string.reproductor_error_clip_no_encontrado, mensajeNoEncontrado(clip))
    }

    @Test
    fun `solo un origen sin canal o sin id da el texto de vacio`() {
        listOf(directo, vod, clip).forEach { assertNull(mensajeOrigenVacio(it)) }
        assertEquals(R.string.reproductor_error_canal_vacio, mensajeOrigenVacio(OrigenStream.Directo("")))
        assertEquals(R.string.reproductor_error_vod_vacio, mensajeOrigenVacio(OrigenStream.Vod(" ")))
        assertEquals(R.string.reproductor_error_clip_vacio, mensajeOrigenVacio(OrigenStream.Clip("")))
    }

    @Test
    fun `el codigo http se busca entre las causas`() {
        assertNull(extraerCodigoHttp(null))
        assertNull(extraerCodigoHttp(IOException("sin red")))
        assertEquals(403, extraerCodigoHttp(errorHttp(403)))
        assertEquals(404, extraerCodigoHttp(envolver(errorHttp(404), veces = 3)))
    }

    @Test
    fun `la busqueda del codigo http para a las 16 causas`() {
        assertEquals(500, extraerCodigoHttp(envolver(errorHttp(500), veces = 15)))
        assertNull(extraerCodigoHttp(envolver(errorHttp(500), veces = 16)))
    }
}
