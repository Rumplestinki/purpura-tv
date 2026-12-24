package dev.purpura.tv.datos.helix

import okhttp3.HttpUrl
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Máximo de Helix, tanto de resultados por página como de valores repetidos de un filtro. */
internal const val MAXIMO_HELIX = 100
private const val LIMITE_CONTENIDO = 20
private const val PARTNER = "partner"
private const val RESPUESTA_INVALIDA = "Respuesta inválida de Helix"
private val FOTO_GRANDE = Regex("-300x300(\\.[A-Za-z0-9]+)$")

/** Directos que cumplen todos los [filtros], de más a menos vistos. */
suspend fun ClienteHelix.directosFiltrados(
    accessToken: String,
    filtros: FiltrosDirectos = FiltrosDirectos(),
    cursor: String? = null,
    limite: Int = MAXIMO_HELIX,
): ResultadoHelix<PaginaDirectos> {
    validarCredenciales(accessToken)?.let { return it }
    val porParametro = listOf(
        "game_id" to filtros.idsCategoria,
        "language" to filtros.idiomas,
        "user_id" to filtros.idsCanal,
    ).map { (nombre, valores) -> nombre to valores.map(String::trim).distinct() }
    if (porParametro.any { (_, valores) -> valores.size > MAXIMO_HELIX || "" in valores }) {
        return ResultadoHelix.Error("Filtros no válidos")
    }

    val url = construirUrl("streams")
        .conPagina(cursor, limite)
        .apply {
            for ((nombre, valores) in porParametro) {
                valores.forEach { addQueryParameter(nombre, it) }
            }
        }
        .build()

    return consultarHelix(url, accessToken, this::decodificarPaginaDirectos)
}

/** Canales que sigue el usuario, del más reciente al más antiguo. */
suspend fun ClienteHelix.canalesSeguidos(
    accessToken: String,
    userId: String,
    cursor: String? = null,
    limite: Int = MAXIMO_HELIX,
): ResultadoHelix<PaginaCanalesSeguidos> {
    validarCredenciales(accessToken)?.let { return it }
    if (!esIdHelix(userId)) return ResultadoHelix.Error("ID de usuario no válido")

    val url = construirUrl("channels", "followed")
        .addQueryParameter("user_id", userId)
        .conPagina(cursor, limite)
        .build()

    return consultarHelix(url, accessToken, { cuerpo ->
        leerRespuesta<RespuestaCanalesSeguidosHelixDto, _>(cuerpo) { dto ->
            PaginaCanalesSeguidos(
                canales = dto.data.mapNotNull { it.aCanalSeguido(leerInstante(it.followedAt)) },
                total = dto.total?.coerceAtLeast(0),
                cursorSiguiente = dto.pagination.siguiente(),
            )
        }
    })
}

/** Clips de una categoría creados entre [desde] y [hasta], de más a menos vistos. */
suspend fun ClienteHelix.clipsDeCategoria(
    accessToken: String,
    idCategoria: String,
    desde: Instant,
    hasta: Instant,
    cursor: String? = null,
    limite: Int = LIMITE_CONTENIDO,
): ResultadoHelix<PaginaClipsDeCanales> {
    validarCredenciales(accessToken)?.let { return it }
    if (!esIdHelix(idCategoria)) return ResultadoHelix.Error("ID de categoría no válido")
    if (desde >= hasta) return ResultadoHelix.Error("Fechas no válidas")

    val url = construirUrl("clips")
        .addQueryParameter("game_id", idCategoria)
        .addQueryParameter("started_at", desde.truncatedTo(ChronoUnit.SECONDS).toString())
        .addQueryParameter("ended_at", hasta.truncatedTo(ChronoUnit.SECONDS).toString())
        .conPagina(cursor, limite)
        .build()

    return consultarHelix(url, accessToken, { cuerpo ->
        leerRespuesta<RespuestaClipsHelixDto, _>(cuerpo) { dto ->
            PaginaClipsDeCanales(
                clips = dto.data.mapNotNull { it.aClip()?.conCanal(it) },
                cursorSiguiente = dto.pagination.siguiente(),
            )
        }
    })
}

/** Directos pasados de un canal, como `listarVods`, pero cada uno con su dueño y su fecha. */
suspend fun ClienteHelix.videosDeCanal(
    accessToken: String,
    idCanal: String,
    cursor: String? = null,
    limite: Int = LIMITE_CONTENIDO,
): ResultadoHelix<PaginaVideosDeCanal> {
    validarCredenciales(accessToken)?.let { return it }
    if (!esIdHelix(idCanal)) return ResultadoHelix.Error("ID de canal no válido")

    val url = construirUrl("videos")
        .addQueryParameter("user_id", idCanal)
        .addQueryParameter("type", "archive")
        .conPagina(cursor, limite)
        .build()

    return consultarHelix(url, accessToken, { cuerpo ->
        leerRespuesta<RespuestaVideosHelixDto, _>(cuerpo) { dto ->
            PaginaVideosDeCanal(
                videos = dto.data.mapNotNull {
                    it.aVod()?.conCanal(it, leerInstante(it.createdAt) ?: leerInstante(it.publishedAt))
                },
                cursorSiguiente = dto.pagination.siguiente(),
            )
        }
    })
}

/** Perfiles por id de canal, de 1 a 100 por petición. Los que Twitch no conoce no salen en el mapa. */
internal suspend fun ClienteHelix.perfilesDeCanales(
    accessToken: String,
    ids: List<String>,
): ResultadoHelix<Map<String, PerfilBreve>> {
    validarCredenciales(accessToken)?.let { return it }
    if (ids.size !in 1..MAXIMO_HELIX || !ids.all(::esIdHelix)) {
        return ResultadoHelix.Error("ID de canal no válido")
    }

    val url = construirUrl("users")
        .apply { ids.forEach { addQueryParameter("id", it) } }
        .build()

    return consultarHelix(url, accessToken, { cuerpo ->
        leerRespuesta<RespuestaUsuariosHelixDto, _>(cuerpo) { dto ->
            dto.data.mapNotNull { it.aPerfilBreve() }.toMap()
        }
    })
}

internal fun esIdHelix(id: String): Boolean = id.isNotEmpty() && id.all { it in '0'..'9' }

/** La misma foto en 70x70 si Twitch la ofrece; con otro formato de URL, la original. */
internal fun fotoPequena(url: String?): String? =
    url?.trim()?.takeIf { it.isNotEmpty() }?.replace(FOTO_GRANDE, "-70x70$1")

private fun HttpUrl.Builder.conPagina(cursor: String?, limite: Int): HttpUrl.Builder = apply {
    addQueryParameter("first", limite.coerceIn(1, MAXIMO_HELIX).toString())
    if (!cursor.isNullOrBlank()) addQueryParameter("after", cursor)
}

private fun PaginacionHelixDto?.siguiente(): String? = this?.cursor?.takeIf { it.isNotBlank() }

// SerializationException es una IllegalArgumentException.
private inline fun <reified D, T> ClienteHelix.leerRespuesta(
    cuerpo: String,
    transformar: (D) -> T,
): ResultadoHelix<T> {
    val dto = try {
        json.decodeFromString<D>(cuerpo)
    } catch (_: IllegalArgumentException) {
        return ResultadoHelix.Error(RESPUESTA_INVALIDA)
    }
    return ResultadoHelix.Ok(transformar(dto))
}

private fun UsuarioHelixDto.aPerfilBreve(): Pair<String, PerfilBreve>? {
    val idLimpio = id?.trim().orEmpty()
    val loginLimpio = login?.trim().orEmpty()
    if (idLimpio.isEmpty() || loginLimpio.isEmpty()) return null
    return idLimpio to PerfilBreve(
        login = loginLimpio,
        avatarUrl = fotoPequena(profileImageUrl),
        esPartner = broadcasterType?.trim() == PARTNER,
    )
}

private fun CanalSeguidoHelixDto.aCanalSeguido(seguidoDesde: Instant?): CanalSeguido? {
    val idLimpio = broadcasterId?.trim().orEmpty()
    val loginLimpio = broadcasterLogin?.trim().orEmpty()
    if (idLimpio.isEmpty() || loginLimpio.isEmpty()) return null
    return CanalSeguido(
        id = idLimpio,
        login = loginLimpio,
        nombreVisible = broadcasterName?.trim()?.takeIf { it.isNotEmpty() } ?: loginLimpio,
        seguidoDesde = seguidoDesde,
    )
}

private fun Clip.conCanal(dto: ClipHelixDto): ClipDeCanal? {
    val idCanal = dto.broadcasterId?.trim().orEmpty()
    if (idCanal.isEmpty()) return null
    return ClipDeCanal(clip = this, idCanal = idCanal, nombreCanal = dto.broadcasterName?.trim().orEmpty())
}

private fun Vod.conCanal(dto: VideoHelixDto, creadoEn: Instant?): VideoDeCanal? {
    val idCanal = dto.userId?.trim().orEmpty()
    val login = dto.userLogin?.trim().orEmpty()
    if (idCanal.isEmpty() || login.isEmpty()) return null
    return VideoDeCanal(
        vod = this,
        idCanal = idCanal,
        loginCanal = login,
        nombreCanal = dto.userName?.trim()?.takeIf { it.isNotEmpty() } ?: login,
        creadoEn = creadoEn,
    )
}
