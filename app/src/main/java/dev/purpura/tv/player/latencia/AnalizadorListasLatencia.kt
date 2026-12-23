package dev.purpura.tv.player.latencia

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.hls.playlist.DefaultHlsPlaylistParserFactory
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParserFactory
import androidx.media3.exoplayer.upstream.ParsingLoadable
import java.io.IOException
import java.io.InputStream

/** Envuelve el analizador de listas de Media3 para que vea los segmentos adelantados de Twitch. */
@OptIn(UnstableApi::class)
internal class AnalizadorListasLatencia(
    private val estado: EstadoLatencia,
    private val base: HlsPlaylistParserFactory = DefaultHlsPlaylistParserFactory(),
) : HlsPlaylistParserFactory {

    override fun createPlaylistParser(): ParsingLoadable.Parser<HlsPlaylist> =
        envolver(base.createPlaylistParser())

    override fun createPlaylistParser(
        multivariantPlaylist: HlsMultivariantPlaylist,
        previousMediaPlaylist: HlsMediaPlaylist?,
    ): ParsingLoadable.Parser<HlsPlaylist> =
        envolver(base.createPlaylistParser(multivariantPlaylist, previousMediaPlaylist))

    private fun envolver(analizador: ParsingLoadable.Parser<HlsPlaylist>) =
        ParsingLoadable.Parser<HlsPlaylist> { uri, entrada -> analizar(analizador, uri, entrada) }

    private fun analizar(
        analizador: ParsingLoadable.Parser<HlsPlaylist>,
        uri: Uri,
        entrada: InputStream,
    ): HlsPlaylist {
        val original = entrada.readBytes()
        val adaptada = estado.interpretar(original.decodeToString())
            ?: return analizador.parse(uri, original.inputStream())
        return try {
            analizador.parse(uri, adaptada.byteInputStream())
        } catch (_: IOException) {
            usarOriginal(analizador, uri, original)
        } catch (_: RuntimeException) {
            usarOriginal(analizador, uri, original)
        }
    }

    /** Un fallo con la lista adaptada nunca tumba el directo: se sigue como sin esta función. */
    private fun usarOriginal(
        analizador: ParsingLoadable.Parser<HlsPlaylist>,
        uri: Uri,
        original: ByteArray,
    ): HlsPlaylist {
        estado.descartar()
        return analizador.parse(uri, original.inputStream())
    }
}
