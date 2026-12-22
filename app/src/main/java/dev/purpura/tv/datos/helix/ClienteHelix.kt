package dev.purpura.tv.datos.helix

import dev.purpura.tv.datos.modelo.Directo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

class ClienteHelix internal constructor(
    private val cliente: OkHttpClient,
    private val clientId: String,
    private val baseHelix: HttpUrl,
    private val relojSegundos: () -> Long,
) {

    constructor(
        cliente: OkHttpClient,
        clientId: String,
        baseHelix: HttpUrl = BASE_HELIX_TWITCH.toHttpUrl(),
    ) : this(
        cliente = cliente,
        clientId = clientId,
        baseHelix = baseHelix,
        relojSegundos = { System.currentTimeMillis() / 1_000L },
    )

    private val json = Json {
        ignoreUnknownKeys = true
    }

    suspend fun directosSeguidos(
        accessToken: String,
        userId: String,
        cursor: String? = null,
    ): ResultadoHelix<PaginaDirectos> {
        validarCredenciales(accessToken)?.let { return it }
        if (userId.isEmpty() || !userId.all { it in '0'..'9' }) {
            return ResultadoHelix.Error("ID de usuario no válido")
        }

        val url = construirUrl("streams", "followed")
            .addQueryParameter("user_id", userId)
            .addQueryParameter("first", LIMITE_SEGUIDOS.toString())
            .apply {
                if (!cursor.isNullOrBlank()) {
                    addQueryParameter("after", cursor)
                }
            }
            .build()

        return consultarHelix(url, accessToken, ::decodificarPaginaDirectos)
    }

    suspend fun directosPopulares(
        accessToken: String,
        cursor: String? = null,
        idCategoria: String? = null,
    ): ResultadoHelix<PaginaDirectos> {
        validarCredenciales(accessToken)?.let { return it }

        val url = construirUrl("streams")
            .addQueryParameter("first", LIMITE_POPULARES.toString())
            .apply {
                if (!cursor.isNullOrBlank()) {
                    addQueryParameter("after", cursor)
                }
                if (!idCategoria.isNullOrBlank()) {
                    addQueryParameter("game_id", idCategoria)
                }
            }
            .build()

        return consultarHelix(url, accessToken, ::decodificarPaginaDirectos)
    }

    suspend fun categoriasTop(
        accessToken: String,
        cursor: String? = null,
    ): ResultadoHelix<PaginaCategorias> {
        validarCredenciales(accessToken)?.let { return it }

        val url = construirUrl("games", "top")
            .addQueryParameter("first", LIMITE_CATEGORIAS.toString())
            .apply {
                if (!cursor.isNullOrBlank()) {
                    addQueryParameter("after", cursor)
                }
            }
            .build()

        return consultarHelix(url, accessToken, ::decodificarPaginaCategorias)
    }

    suspend fun buscarCanales(
        accessToken: String,
        consulta: String,
        cursor: String? = null,
    ): ResultadoHelix<PaginaCanalesBusqueda> {
        validarCredenciales(accessToken)?.let { return it }
        val consultaLimpia = validarConsultaBusqueda(consulta)
            ?: return ResultadoHelix.Error(MENSAJE_CONSULTA_INVALIDA)

        val url = construirUrl("search", "channels")
            .addQueryParameter("query", consultaLimpia)
            .addQueryParameter("first", LIMITE_BUSQUEDA.toString())
            .apply {
                if (!cursor.isNullOrBlank()) {
                    addQueryParameter("after", cursor)
                }
            }
            .build()

        return consultarHelix(url, accessToken, ::decodificarPaginaCanalesBusqueda)
    }

    suspend fun buscarCategorias(
        accessToken: String,
        consulta: String,
        cursor: String? = null,
    ): ResultadoHelix<PaginaCategorias> {
        validarCredenciales(accessToken)?.let { return it }
        val consultaLimpia = validarConsultaBusqueda(consulta)
            ?: return ResultadoHelix.Error(MENSAJE_CONSULTA_INVALIDA)

        val url = construirUrl("search", "categories")
            .addQueryParameter("query", consultaLimpia)
            .addQueryParameter("first", LIMITE_BUSQUEDA.toString())
            .apply {
                if (!cursor.isNullOrBlank()) {
                    addQueryParameter("after", cursor)
                }
            }
            .build()

        return consultarHelix(url, accessToken, ::decodificarPaginaCategorias)
    }

    private fun validarConsultaBusqueda(consulta: String): String? {
        val limpia = consulta.trim()
        return limpia.takeIf { it.length in LONGITUD_MIN_CONSULTA..LONGITUD_MAX_CONSULTA }
    }

    private fun validarCredenciales(accessToken: String): ResultadoHelix.Error? {
        if (clientId.isBlank()) {
            return ResultadoHelix.Error("Client ID no configurado")
        }
        if (accessToken.isBlank()) {
            return ResultadoHelix.Error("Token de acceso no válido")
        }
        return null
    }

    private suspend fun <T> consultarHelix(
        url: HttpUrl,
        accessToken: String,
        decodificar: (String) -> ResultadoHelix<T>,
    ): ResultadoHelix<T> = withContext(Dispatchers.IO) {
        val peticion = Request.Builder()
            .url(url)
            .get()
            .header("Client-Id", clientId)
            .header("Authorization", "Bearer $accessToken")
            .build()

        val respuesta = try {
            ejecutarPeticion(peticion)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            return@withContext ResultadoHelix.Error("Error de red al consultar Helix")
        }

        when (respuesta.codigo) {
            401 -> return@withContext ResultadoHelix.NoAutorizado
            429 -> return@withContext ResultadoHelix.LimiteExcedido(
                reintentarEnSeg = calcularReintentarEnSeg(respuesta.ratelimitReset),
            )
        }

        if (respuesta.codigo !in 200..299) {
            return@withContext ResultadoHelix.Error("Error HTTP ${respuesta.codigo} al consultar Helix")
        }

        decodificar(respuesta.cuerpo)
    }

    private fun decodificarPaginaDirectos(cuerpo: String): ResultadoHelix<PaginaDirectos> {
        val dto = try {
            json.decodeFromString<RespuestaStreamsHelixDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        } catch (_: IllegalArgumentException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }

        val directos = dto.data.mapNotNull { it.aDirecto() }
        val cursorSiguiente = dto.pagination?.cursor?.takeIf { it.isNotBlank() }
        return ResultadoHelix.Ok(
            PaginaDirectos(
                directos = directos,
                cursorSiguiente = cursorSiguiente,
            ),
        )
    }

    private fun decodificarPaginaCategorias(cuerpo: String): ResultadoHelix<PaginaCategorias> {
        val dto = try {
            json.decodeFromString<RespuestaCategoriasHelixDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        } catch (_: IllegalArgumentException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }

        val categorias = dto.data.mapNotNull { it.aCategoria() }
        val cursorSiguiente = dto.pagination?.cursor?.takeIf { it.isNotBlank() }
        return ResultadoHelix.Ok(
            PaginaCategorias(
                categorias = categorias,
                cursorSiguiente = cursorSiguiente,
            ),
        )
    }

    private fun decodificarPaginaCanalesBusqueda(cuerpo: String): ResultadoHelix<PaginaCanalesBusqueda> {
        val dto = try {
            json.decodeFromString<RespuestaCanalesBusquedaHelixDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        } catch (_: IllegalArgumentException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }

        val canales = dto.data.mapNotNull { it.aCanalBusqueda() }
        val cursorSiguiente = dto.pagination?.cursor?.takeIf { it.isNotBlank() }
        return ResultadoHelix.Ok(
            PaginaCanalesBusqueda(
                canales = canales,
                cursorSiguiente = cursorSiguiente,
            ),
        )
    }

    private fun CanalBusquedaHelixDto.aCanalBusqueda(): CanalBusqueda? {
        val idLimpio = id?.trim().orEmpty()
        val loginLimpio = broadcasterLogin?.trim().orEmpty()
        if (idLimpio.isEmpty() || loginLimpio.isEmpty()) return null

        val nombreVisibleLimpio = displayName?.trim()?.takeIf { it.isNotEmpty() } ?: loginLimpio
        val avatar = thumbnailUrl?.trim()?.takeIf { it.isNotEmpty() }

        return CanalBusqueda(
            id = idLimpio,
            login = loginLimpio,
            nombreVisible = nombreVisibleLimpio,
            avatarUrl = avatar,
            enVivo = isLive,
            titulo = title.orEmpty(),
            categoria = gameName.orEmpty(),
        )
    }

    private fun CategoriaHelixDto.aCategoria(): Categoria? {
        val idLimpio = id?.trim().orEmpty()
        val nombreLimpio = name?.trim().orEmpty()
        if (idLimpio.isEmpty() || nombreLimpio.isEmpty()) return null

        val caratula = boxArtUrl
            ?.takeIf { it.isNotBlank() }
            ?.replace("{width}", ANCHO_CARATULA)
            ?.replace("{height}", ALTO_CARATULA)
            ?.replace(TAMANO_CARATULA_BUSQUEDA, "${ANCHO_CARATULA}x${ALTO_CARATULA}")

        return Categoria(
            id = idLimpio,
            nombre = nombreLimpio,
            caratulaUrl = caratula,
        )
    }

    private fun StreamHelixDto.aDirecto(): Directo? {
        val loginLimpio = userLogin?.trim().orEmpty()
        if (loginLimpio.isEmpty()) return null

        val nombreVisibleLimpio = userName?.takeIf { it.isNotBlank() } ?: loginLimpio
        val miniatura = thumbnailUrl
            ?.takeIf { it.isNotBlank() }
            ?.replace("{width}", ANCHO_MINIATURA)
            ?.replace("{height}", ALTO_MINIATURA)

        return Directo(
            login = loginLimpio,
            nombreVisible = nombreVisibleLimpio,
            titulo = title.orEmpty(),
            categoria = gameName.orEmpty(),
            espectadores = viewerCount.coerceAtLeast(0),
            miniaturaUrl = miniatura,
        )
    }

    private fun calcularReintentarEnSeg(encabezadoReset: String?): Long? {
        val resetEpochSeg = encabezadoReset?.trim()?.toLongOrNull() ?: return null
        return (resetEpochSeg - relojSegundos()).coerceAtLeast(0L)
    }

    private fun construirUrl(vararg segmentos: String): HttpUrl.Builder {
        val builder = baseHelix.newBuilder()
        val segmentosExistentes = baseHelix.encodedPathSegments
        if (segmentosExistentes.size > 1 && segmentosExistentes.last().isEmpty()) {
            builder.removePathSegment(segmentosExistentes.lastIndex)
        }
        for (segmento in segmentos) {
            builder.addPathSegment(segmento)
        }
        return builder
    }

    private fun ejecutarPeticion(peticion: Request): RespuestaHttp {
        val llamada = cliente.newCall(peticion)
        return try {
            llamada.execute().use { respuesta ->
                RespuestaHttp(
                    codigo = respuesta.code,
                    cuerpo = respuesta.body.string(),
                    ratelimitReset = respuesta.header(CABECERA_RATELIMIT_RESET),
                )
            }
        } catch (e: CancellationException) {
            llamada.cancel()
            throw e
        }
    }

    private data class RespuestaHttp(
        val codigo: Int,
        val cuerpo: String,
        val ratelimitReset: String?,
    )

    companion object {
        const val BASE_HELIX_TWITCH = "https://api.twitch.tv/helix/"
        private const val LIMITE_SEGUIDOS = 100
        private const val LIMITE_POPULARES = 40
        private const val LIMITE_CATEGORIAS = 40
        private const val LIMITE_BUSQUEDA = 20
        private const val LONGITUD_MIN_CONSULTA = 2
        private const val LONGITUD_MAX_CONSULTA = 100
        private const val ANCHO_MINIATURA = "440"
        private const val ALTO_MINIATURA = "248"
        private const val ANCHO_CARATULA = "285"
        private const val ALTO_CARATULA = "380"
        private const val TAMANO_CARATULA_BUSQUEDA = "52x72"
        private const val CABECERA_RATELIMIT_RESET = "Ratelimit-Reset"
        private const val MENSAJE_CONSULTA_INVALIDA = "La consulta debe tener entre 2 y 100 caracteres"
    }
}
