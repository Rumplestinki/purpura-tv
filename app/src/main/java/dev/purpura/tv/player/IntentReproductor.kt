package dev.purpura.tv.player

import android.content.Context
import android.content.Intent
import dev.purpura.tv.player.stream.OrigenStream

internal const val EXTRA_LOGIN = "login"
internal const val EXTRA_TIPO = "tipo"
internal const val EXTRA_ID = "id"
internal const val EXTRA_TITULO = "titulo"
internal const val EXTRA_CANAL = "canal"
internal const val EXTRA_MINIATURA_URL = "miniatura_url"

private const val TIPO_DIRECTO = "directo"
private const val TIPO_VOD = "vod"
private const val TIPO_CLIP = "clip"

/** Lo que pide el Intent del reproductor, ya sin espacios sobrantes. */
internal data class PedidoReproductor(
    val origen: OrigenStream,
    val titulo: String,
    val canal: String,
    val miniaturaUrl: String?,
)

/** @param leerTexto devuelve el extra de texto con esa clave, o null si no viene. */
internal fun leerPedido(leerTexto: (String) -> String?): PedidoReproductor = PedidoReproductor(
    origen = extraerOrigen(leerTexto),
    titulo = leerTexto(EXTRA_TITULO)?.trim().orEmpty(),
    canal = leerTexto(EXTRA_CANAL)?.trim().orEmpty(),
    miniaturaUrl = leerTexto(EXTRA_MINIATURA_URL)?.trim()?.takeIf { it.isNotBlank() },
)

private fun extraerOrigen(leerTexto: (String) -> String?): OrigenStream {
    val tipo = leerTexto(EXTRA_TIPO)?.trim().orEmpty()
    return when (tipo) {
        TIPO_VOD -> OrigenStream.Vod(leerTexto(EXTRA_ID)?.trim().orEmpty())
        TIPO_CLIP -> OrigenStream.Clip(leerTexto(EXTRA_ID)?.trim().orEmpty())
        else -> OrigenStream.Directo(leerTexto(EXTRA_LOGIN)?.trim().orEmpty())
    }
}

internal fun crearIntentReproductor(
    context: Context,
    origen: OrigenStream,
    titulo: String,
    canal: String,
    miniaturaUrl: String?,
): Intent = Intent(context, ReproductorActivity::class.java).apply {
    extrasDePedido(origen, titulo, canal, miniaturaUrl).forEach { (clave, valor) ->
        putExtra(clave, valor)
    }
}

/** Los extras que [leerPedido] vuelve a leer; los textos vacíos no se envían. */
internal fun extrasDePedido(
    origen: OrigenStream,
    titulo: String,
    canal: String,
    miniaturaUrl: String?,
): Map<String, String> = buildMap {
    when (origen) {
        is OrigenStream.Directo -> {
            put(EXTRA_TIPO, TIPO_DIRECTO)
            put(EXTRA_LOGIN, origen.login)
        }

        is OrigenStream.Vod -> {
            put(EXTRA_TIPO, TIPO_VOD)
            put(EXTRA_ID, origen.id)
        }

        is OrigenStream.Clip -> {
            put(EXTRA_TIPO, TIPO_CLIP)
            put(EXTRA_ID, origen.id)
        }
    }
    if (titulo.isNotBlank()) {
        put(EXTRA_TITULO, titulo)
    }
    if (canal.isNotBlank()) {
        put(EXTRA_CANAL, canal)
    }
    val miniaturaLimpia = miniaturaUrl?.trim().orEmpty()
    if (miniaturaLimpia.isNotEmpty()) {
        put(EXTRA_MINIATURA_URL, miniaturaLimpia)
    }
}
