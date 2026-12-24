package dev.purpura.tv.datos.portada

import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.helix.ClipConIdioma
import dev.purpura.tv.datos.helix.ClipDeCanal
import dev.purpura.tv.datos.modelo.Directo

internal fun directo(
    login: String,
    categoria: String = "1",
    espectadores: Int = 100,
    idioma: String? = "es",
    etiquetas: List<String> = emptyList(),
    idCanal: String? = null,
) = Directo(
    login = login,
    nombreVisible = login,
    titulo = "Título",
    categoria = "Juego $categoria",
    espectadores = espectadores,
    miniaturaUrl = "https://img.example/$login.jpg",
    idCanal = idCanal,
    etiquetas = etiquetas,
    idioma = idioma,
    idCategoria = categoria,
)

/** [cuantos] directos llamados `prefijo-1`, `prefijo-2`…, de más a menos vistos desde [desde]. */
internal fun directos(
    prefijo: String,
    cuantos: Int,
    categoria: String = "1",
    desde: Int = 1_000,
    idioma: String = "es",
    etiquetas: List<String> = emptyList(),
) = (1..cuantos).map { directo("$prefijo-$it", categoria, desde - it, idioma, etiquetas) }

internal fun categoria(id: String) = Categoria(id = id, nombre = "Juego $id", caratulaUrl = "caratula-$id")

internal fun clip(id: String, idCanal: String, vistas: Int, idioma: String? = "es") = ClipConIdioma(
    clip = ClipDeCanal(
        clip = Clip(id, "Clip $id", null, 30, vistas, "alguien", "2026-12-23T10:00:00Z"),
        idCanal = idCanal,
        nombreCanal = "Canal $idCanal",
    ),
    idioma = idioma,
)

internal val FilaPortada.logins: List<String>
    get() = when (this) {
        is FilaPortada.DeDirectos -> directos.map { it.login }
        is FilaPortada.DeClips -> clips.map { it.loginCanal }
        is FilaPortada.DeCategorias -> emptyList()
    }
