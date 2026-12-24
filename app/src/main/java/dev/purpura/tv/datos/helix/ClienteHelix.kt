package dev.purpura.tv.datos.helix

import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.perfiles.PerfilesCanales
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.DateTimeException
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale
import kotlin.math.roundToInt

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

    internal val json = Json {
        ignoreUnknownKeys = true
    }

    /** Fotos y socios ya pedidos. Vive aquí para que la compartan todos los repositorios. */
    internal val perfiles = PerfilesCanales(
        fuente = { accessToken, ids -> perfilesDeCanales(accessToken, ids) },
    )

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
        val categorias = listOfNotNull(idCategoria?.takeIf { it.isNotBlank() })
        return directosFiltrados(
            accessToken = accessToken,
            filtros = FiltrosDirectos(idsCategoria = categorias),
            cursor = cursor,
            limite = LIMITE_POPULARES,
        )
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
        soloEnVivo: Boolean = false,
    ): ResultadoHelix<PaginaCanalesBusqueda> {
        validarCredenciales(accessToken)?.let { return it }
        val consultaLimpia = validarConsultaBusqueda(consulta)
            ?: return ResultadoHelix.Error(MENSAJE_CONSULTA_INVALIDA)

        val url = construirUrl("search", "channels")
            .addQueryParameter("query", consultaLimpia)
            .addQueryParameter("first", LIMITE_BUSQUEDA.toString())
            .apply {
                if (soloEnVivo) {
                    addQueryParameter("live_only", "true")
                }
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

    suspend fun obtenerCanal(
        accessToken: String,
        idCanal: String,
    ): ResultadoHelix<PerfilCanal> {
        validarCredenciales(accessToken)?.let { return it }
        if (idCanal.isEmpty() || !idCanal.all { it in '0'..'9' }) {
            return ResultadoHelix.Error("ID de canal no válido")
        }

        val urlUsuario = construirUrl("users")
            .addQueryParameter("id", idCanal)
            .build()
        val urlCanal = construirUrl("channels")
            .addQueryParameter("broadcaster_id", idCanal)
            .build()
        val urlStream = construirUrl("streams")
            .addQueryParameter("user_id", idCanal)
            .build()
        val urlSeguidores = construirUrl("channels", "followers")
            .addQueryParameter("broadcaster_id", idCanal)
            .addQueryParameter("first", "1")
            .build()

        val (resUsuario, resCanal, resStream, resSeguidores) = coroutineScope {
            val usuarioDeferred = async {
                consultarHelix(urlUsuario, accessToken, ::decodificarUsuario)
            }
            val canalDeferred = async {
                consultarHelix(urlCanal, accessToken, ::decodificarCanalInfo)
            }
            val streamDeferred = async {
                consultarHelix(urlStream, accessToken, ::decodificarPrimerStream)
            }
            val seguidoresDeferred = async {
                consultarHelix(urlSeguidores, accessToken, ::decodificarTotalSeguidores)
            }
            CuadrupleCanal(
                usuario = usuarioDeferred.await(),
                canal = canalDeferred.await(),
                stream = streamDeferred.await(),
                seguidores = seguidoresDeferred.await(),
            )
        }

        if (
            resUsuario is ResultadoHelix.NoAutorizado ||
            resCanal is ResultadoHelix.NoAutorizado ||
            resStream is ResultadoHelix.NoAutorizado
        ) {
            return ResultadoHelix.NoAutorizado
        }

        val usuario = when (resUsuario) {
            is ResultadoHelix.Ok -> resUsuario.datos
                ?: return ResultadoHelix.Error("Canal no encontrado")
            is ResultadoHelix.LimiteExcedido -> return resUsuario
            is ResultadoHelix.Error -> return resUsuario
            ResultadoHelix.NoAutorizado -> return ResultadoHelix.NoAutorizado
        }

        val idLimpio = usuario.id?.trim().orEmpty()
        val loginLimpio = usuario.login?.trim().orEmpty()
        if (idLimpio.isEmpty() || loginLimpio.isEmpty()) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }

        // Sin esta respuesta no se sabe si está en directo: se repite una vez antes de dar el error.
        val resStreamFinal = if (resStream is ResultadoHelix.Ok) {
            resStream
        } else {
            consultarHelix(urlStream, accessToken, ::decodificarPrimerStream)
        }
        val streamInfo = when (resStreamFinal) {
            is ResultadoHelix.Ok -> resStreamFinal.datos
            is ResultadoHelix.LimiteExcedido -> return resStreamFinal
            is ResultadoHelix.Error -> return resStreamFinal
            ResultadoHelix.NoAutorizado -> return ResultadoHelix.NoAutorizado
        }

        val canalInfo = (resCanal as? ResultadoHelix.Ok)?.datos
        val totalSeguidores = (resSeguidores as? ResultadoHelix.Ok)?.datos

        val enVivo = streamInfo != null
        val titulo = streamInfo?.title?.takeIf { it.isNotBlank() }
            ?: canalInfo?.title.orEmpty()
        val categoria = streamInfo?.gameName?.takeIf { it.isNotBlank() }
            ?: canalInfo?.gameName.orEmpty()

        return ResultadoHelix.Ok(
            PerfilCanal(
                id = idLimpio,
                login = loginLimpio,
                nombreVisible = usuario.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: loginLimpio,
                descripcion = usuario.description?.trim().orEmpty(),
                avatarUrl = usuario.profileImageUrl?.trim()?.takeIf { it.isNotEmpty() },
                bannerUrl = usuario.offlineImageUrl?.trim()?.takeIf { it.isNotEmpty() },
                creadoEn = usuario.createdAt?.trim()?.takeIf { it.isNotEmpty() },
                titulo = titulo,
                categoria = categoria,
                enVivo = enVivo,
                espectadores = streamInfo?.viewerCount?.coerceAtLeast(0) ?: 0,
                seguidores = totalSeguidores?.coerceAtLeast(0),
            ),
        )
    }

    suspend fun listarVods(
        accessToken: String,
        idCanal: String,
        cursor: String? = null,
    ): ResultadoHelix<PaginaVods> {
        validarCredenciales(accessToken)?.let { return it }
        if (idCanal.isEmpty() || !idCanal.all { it in '0'..'9' }) {
            return ResultadoHelix.Error("ID de canal no válido")
        }

        val url = construirUrl("videos")
            .addQueryParameter("user_id", idCanal)
            .addQueryParameter("type", "archive")
            .addQueryParameter("first", LIMITE_CONTENIDO_CANAL.toString())
            .apply {
                if (!cursor.isNullOrBlank()) {
                    addQueryParameter("after", cursor)
                }
            }
            .build()

        return consultarHelix(url, accessToken, ::decodificarPaginaVods)
    }

    suspend fun listarClips(
        accessToken: String,
        idCanal: String,
        cursor: String? = null,
    ): ResultadoHelix<PaginaClips> {
        validarCredenciales(accessToken)?.let { return it }
        if (idCanal.isEmpty() || !idCanal.all { it in '0'..'9' }) {
            return ResultadoHelix.Error("ID de canal no válido")
        }

        val url = construirUrl("clips")
            .addQueryParameter("broadcaster_id", idCanal)
            .addQueryParameter("first", LIMITE_CONTENIDO_CANAL.toString())
            .apply {
                if (!cursor.isNullOrBlank()) {
                    addQueryParameter("after", cursor)
                }
            }
            .build()

        return consultarHelix(url, accessToken, ::decodificarPaginaClips)
    }

    /** Directos por venir o en curso, por fecha. Un canal sin calendario (404) da una lista vacía. */
    suspend fun listarProximos(
        accessToken: String,
        idCanal: String,
    ): ResultadoHelix<List<DirectoProgramado>> {
        validarCredenciales(accessToken)?.let { return it }
        if (idCanal.isEmpty() || !idCanal.all { it in '0'..'9' }) {
            return ResultadoHelix.Error("ID de canal no válido")
        }

        val url = construirUrl("schedule")
            .addQueryParameter("broadcaster_id", idCanal)
            .addQueryParameter("first", LIMITE_PROXIMOS.toString())
            .build()

        return consultarHelix(
            url = url,
            accessToken = accessToken,
            siNoExiste = ResultadoHelix.Ok(emptyList()),
            decodificar = ::decodificarCalendario,
        )
    }

    /** Insignias globales de chat (`chat/badges/global`), mapeadas de `"set/version"` a `image_url_2x`. */
    suspend fun insigniasGlobales(
        accessToken: String,
    ): ResultadoHelix<Map<String, String>> {
        validarCredenciales(accessToken)?.let { return it }

        val url = construirUrl("chat", "badges", "global").build()
        return consultarHelix(url, accessToken, ::decodificarInsignias)
    }

    /** Insignias propias de un canal (`chat/badges?broadcaster_id=...`), de `"set/version"` a `image_url_2x`. */
    suspend fun insigniasCanal(
        accessToken: String,
        idCanal: String,
    ): ResultadoHelix<Map<String, String>> {
        validarCredenciales(accessToken)?.let { return it }
        if (idCanal.isEmpty() || !idCanal.all { it in '0'..'9' }) {
            return ResultadoHelix.Error("ID de canal no válido")
        }

        val url = construirUrl("chat", "badges")
            .addQueryParameter("broadcaster_id", idCanal)
            .build()
        return consultarHelix(url, accessToken, ::decodificarInsignias)
    }

    /** Cheermotes de un canal (`bits/cheermotes?broadcaster_id=...`), por prefijo y nivel. */
    suspend fun cheermotes(
        accessToken: String,
        idCanal: String,
    ): ResultadoHelix<CheermotesHelix> {
        validarCredenciales(accessToken)?.let { return it }
        if (idCanal.isEmpty() || !idCanal.all { it in '0'..'9' }) {
            return ResultadoHelix.Error("ID de canal no válido")
        }

        val url = construirUrl("bits", "cheermotes")
            .addQueryParameter("broadcaster_id", idCanal)
            .build()
        return consultarHelix(url, accessToken, ::decodificarCheermotes)
    }

    /**
     * Consulta la información del directo actual del canal ([streams?user_login=…]) y, si
     * [incluirUsuario] es `true`, también su nombre y foto ([users?login=…]) en paralelo.
     */
    suspend fun obtenerInfoDirecto(
        accessToken: String,
        loginCanal: String,
        incluirUsuario: Boolean = true,
    ): ResultadoHelix<InfoDirectoHelix> {
        validarCredenciales(accessToken)?.let { return it }
        val loginLimpio = loginCanal.trim().lowercase(Locale.ROOT)
        if (loginLimpio.isEmpty() || loginLimpio.any { it.isWhitespace() }) {
            return ResultadoHelix.Error("Canal no válido")
        }

        val urlStream = construirUrl("streams")
            .addQueryParameter("user_login", loginLimpio)
            .build()

        if (!incluirUsuario) {
            return when (val resStream = consultarHelix(urlStream, accessToken, ::decodificarPrimerStream)) {
                is ResultadoHelix.Ok -> ResultadoHelix.Ok(
                    construirInfoDirecto(
                        stream = resStream.datos,
                        usuario = null,
                        streamCargado = true,
                        usuarioCargado = false,
                    ),
                )
                ResultadoHelix.NoAutorizado -> ResultadoHelix.NoAutorizado
                is ResultadoHelix.LimiteExcedido -> resStream
                is ResultadoHelix.Error -> resStream
            }
        }

        val urlUsuario = construirUrl("users")
            .addQueryParameter("login", loginLimpio)
            .build()

        val (resStream, resUsuario) = coroutineScope {
            val streamDeferred = async {
                consultarHelix(urlStream, accessToken, ::decodificarPrimerStream)
            }
            val usuarioDeferred = async {
                consultarHelix(urlUsuario, accessToken, ::decodificarUsuario)
            }
            streamDeferred.await() to usuarioDeferred.await()
        }

        if (resStream is ResultadoHelix.NoAutorizado || resUsuario is ResultadoHelix.NoAutorizado) {
            return ResultadoHelix.NoAutorizado
        }

        val streamOk = resStream is ResultadoHelix.Ok
        val usuarioOk = resUsuario is ResultadoHelix.Ok
        if (!streamOk && !usuarioOk) {
            return when {
                resStream is ResultadoHelix.LimiteExcedido -> resStream
                resUsuario is ResultadoHelix.LimiteExcedido -> resUsuario
                resStream is ResultadoHelix.Error -> resStream
                resUsuario is ResultadoHelix.Error -> resUsuario
                else -> ResultadoHelix.Error("Error al consultar Helix")
            }
        }

        val stream = (resStream as? ResultadoHelix.Ok)?.datos
        val usuario = (resUsuario as? ResultadoHelix.Ok)?.datos
        return ResultadoHelix.Ok(
            construirInfoDirecto(
                stream = stream,
                usuario = usuario,
                streamCargado = streamOk,
                usuarioCargado = usuarioOk,
            ),
        )
    }

    private fun construirInfoDirecto(
        stream: StreamHelixDto?,
        usuario: UsuarioHelixDto?,
        streamCargado: Boolean,
        usuarioCargado: Boolean,
    ): InfoDirectoHelix {
        val nombreUsuario = usuario?.displayName?.trim()?.takeIf { it.isNotEmpty() }
        val nombreStream = stream?.userName?.trim()?.takeIf { it.isNotEmpty() }
        val avatar = usuario?.profileImageUrl?.trim()?.takeIf { it.isNotEmpty() }
        val enVivo = stream != null
        return InfoDirectoHelix(
            nombreVisible = nombreUsuario ?: nombreStream,
            avatarUrl = avatar,
            titulo = stream?.title?.trim()?.takeIf { it.isNotEmpty() },
            categoria = stream?.gameName?.trim()?.takeIf { it.isNotEmpty() },
            espectadores = stream?.viewerCount?.coerceAtLeast(0),
            iniciadoEn = leerInstante(stream?.startedAt),
            enVivo = enVivo,
            usuarioCargado = usuarioCargado,
            streamCargado = streamCargado,
        )
    }

    private fun validarConsultaBusqueda(consulta: String): String? {
        val limpia = consulta.trim()
        return limpia.takeIf { it.length in LONGITUD_MIN_CONSULTA..LONGITUD_MAX_CONSULTA }
    }

    internal fun validarCredenciales(accessToken: String): ResultadoHelix.Error? {
        if (clientId.isBlank()) {
            return ResultadoHelix.Error("Client ID no configurado")
        }
        if (accessToken.isBlank()) {
            return ResultadoHelix.Error("Token de acceso no válido")
        }
        return null
    }

    internal suspend fun <T> consultarHelix(
        url: HttpUrl,
        accessToken: String,
        decodificar: (String) -> ResultadoHelix<T>,
        siNoExiste: ResultadoHelix<T>? = null,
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

        if (respuesta.codigo == 404 && siNoExiste != null) {
            return@withContext siNoExiste
        }

        if (respuesta.codigo !in 200..299) {
            return@withContext ResultadoHelix.Error("Error HTTP ${respuesta.codigo} al consultar Helix")
        }

        decodificar(respuesta.cuerpo)
    }

    internal fun decodificarPaginaDirectos(cuerpo: String): ResultadoHelix<PaginaDirectos> {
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

    private fun decodificarUsuario(cuerpo: String): ResultadoHelix<UsuarioHelixDto?> {
        val dto = try {
            json.decodeFromString<RespuestaUsuariosHelixDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        } catch (_: IllegalArgumentException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }
        return ResultadoHelix.Ok(dto.data.firstOrNull())
    }

    private fun decodificarCanalInfo(cuerpo: String): ResultadoHelix<CanalInfoHelixDto?> {
        val dto = try {
            json.decodeFromString<RespuestaCanalesInfoHelixDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        } catch (_: IllegalArgumentException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }
        return ResultadoHelix.Ok(dto.data.firstOrNull())
    }

    private fun decodificarPrimerStream(cuerpo: String): ResultadoHelix<StreamHelixDto?> {
        val dto = try {
            json.decodeFromString<RespuestaStreamsHelixDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        } catch (_: IllegalArgumentException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }
        return ResultadoHelix.Ok(dto.data.firstOrNull())
    }

    private fun decodificarTotalSeguidores(cuerpo: String): ResultadoHelix<Int?> {
        val dto = try {
            json.decodeFromString<RespuestaSeguidoresCanalHelixDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        } catch (_: IllegalArgumentException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }
        return ResultadoHelix.Ok(dto.total)
    }

    private fun decodificarPaginaVods(cuerpo: String): ResultadoHelix<PaginaVods> {
        val dto = try {
            json.decodeFromString<RespuestaVideosHelixDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        } catch (_: IllegalArgumentException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }

        val vods = dto.data.mapNotNull { it.aVod() }
        val cursorSiguiente = dto.pagination?.cursor?.takeIf { it.isNotBlank() }
        return ResultadoHelix.Ok(
            PaginaVods(
                vods = vods,
                cursorSiguiente = cursorSiguiente,
            ),
        )
    }

    private fun decodificarPaginaClips(cuerpo: String): ResultadoHelix<PaginaClips> {
        val dto = try {
            json.decodeFromString<RespuestaClipsHelixDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        } catch (_: IllegalArgumentException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }

        val clips = dto.data.mapNotNull { it.aClip() }
        val cursorSiguiente = dto.pagination?.cursor?.takeIf { it.isNotBlank() }
        return ResultadoHelix.Ok(
            PaginaClips(
                clips = clips,
                cursorSiguiente = cursorSiguiente,
            ),
        )
    }

    private fun decodificarInsignias(cuerpo: String): ResultadoHelix<Map<String, String>> {
        val dto = try {
            json.decodeFromString<RespuestaInsigniasHelixDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        } catch (_: IllegalArgumentException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }

        val mapa = LinkedHashMap<String, String>()
        for (conjunto in dto.data) {
            val setId = conjunto.setId?.trim().orEmpty()
            if (setId.isEmpty()) continue
            for (version in conjunto.versions) {
                val versionId = version.id?.trim().orEmpty()
                val url = version.imageUrl2x?.trim().orEmpty()
                if (versionId.isEmpty() || !esUrlInsigniaValida(url)) continue
                mapa["$setId/$versionId"] = url
            }
        }
        return ResultadoHelix.Ok(mapa)
    }

    private fun decodificarCheermotes(cuerpo: String): ResultadoHelix<CheermotesHelix> {
        val dto = try {
            json.decodeFromString<RespuestaCheermotesHelixDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        } catch (_: IllegalArgumentException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }

        val mapa = LinkedHashMap<String, List<NivelCheermote>>()
        for (cheermote in dto.data) {
            val prefijo = cheermote.prefix?.trim()?.lowercase(Locale.ROOT).orEmpty()
            if (prefijo.isEmpty()) continue
            val niveles = cheermote.tiers.mapNotNull { nivel ->
                val minBits = nivel.minBits?.takeIf { it >= 0 } ?: return@mapNotNull null
                val dark = nivel.images?.dark
                // La app no decodifica GIF: primero la estática, y la animada solo si falta
                val url = listOf(dark?.static?.get("2"), dark?.animated?.get("2"))
                    .mapNotNull { it?.trim() }
                    .firstOrNull(::esUrlHttps)
                    ?: return@mapNotNull null
                NivelCheermote(minBits, url, parsearColorCheermote(nivel.color))
            }.sortedBy { it.minBits }
            if (niveles.isNotEmpty()) mapa[prefijo] = niveles
        }
        return ResultadoHelix.Ok(mapa)
    }

    private fun esUrlHttps(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        return parsed.scheme == "https" && parsed.username.isEmpty() && parsed.password.isEmpty()
    }

    private fun parsearColorCheermote(valor: String?): Int {
        val hex = valor?.trim()?.removePrefix("#").orEmpty()
        val rgb = if (hex.length == 6) hex.toIntOrNull(16) else null
        return (0xFF shl 24) or (rgb ?: COLOR_CHEERMOTE_POR_DEFECTO)
    }

    private fun decodificarCalendario(cuerpo: String): ResultadoHelix<List<DirectoProgramado>> {
        val dto = try {
            json.decodeFromString<RespuestaCalendarioHelixDto>(cuerpo)
        } catch (_: SerializationException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        } catch (_: IllegalArgumentException) {
            return ResultadoHelix.Error("Respuesta inválida de Helix")
        }

        val ahora = Instant.ofEpochSecond(relojSegundos())
        val inicioVacaciones = leerInstante(dto.data?.vacation?.startTime)
        val finVacaciones = leerInstante(dto.data?.vacation?.endTime)
        val proximos = dto.data?.segments.orEmpty()
            .filter { it.canceledUntil.isNullOrBlank() }
            .mapNotNull { it.aDirectoProgramado() }
            // Sin hora de fin no se sabe si sigue en curso: solo cuenta mientras no haya empezado.
            .filter { (it.fin ?: it.inicio) > ahora }
            .filterNot {
                inicioVacaciones != null && finVacaciones != null &&
                    it.inicio >= inicioVacaciones && it.inicio < finVacaciones
            }
            .distinctBy { it.id }
            .sortedBy { it.inicio }
        return ResultadoHelix.Ok(proximos)
    }

    private fun SegmentoCalendarioHelixDto.aDirectoProgramado(): DirectoProgramado? {
        val idLimpio = id?.trim().orEmpty()
        val inicio = leerInstante(startTime)
        if (idLimpio.isEmpty() || inicio == null) return null

        return DirectoProgramado(
            id = idLimpio,
            inicio = inicio,
            fin = leerInstante(endTime),
            titulo = title?.trim().orEmpty(),
            categoria = category?.name?.trim().orEmpty(),
        )
    }

    internal fun leerInstante(texto: String?): Instant? {
        val limpio = texto?.trim().orEmpty()
        if (limpio.isEmpty()) return null
        return try {
            OffsetDateTime.parse(limpio).toInstant()
        } catch (_: DateTimeException) {
            null
        }
    }

    internal fun VideoHelixDto.aVod(): Vod? {
        val idLimpio = id?.trim().orEmpty()
        if (idLimpio.isEmpty()) return null

        val miniatura = thumbnailUrl
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.replace("%{width}x%{height}", TAMANO_MINIATURA_VOD)
            ?.replace("%{width}", ANCHO_MINIATURA_VOD)
            ?.replace("%{height}", ALTO_MINIATURA_VOD)
            ?.replace("{width}x{height}", TAMANO_MINIATURA_VOD)
            ?.replace("{width}", ANCHO_MINIATURA_VOD)
            ?.replace("{height}", ALTO_MINIATURA_VOD)

        val fecha = createdAt?.trim()?.takeIf { it.isNotEmpty() }
            ?: publishedAt?.trim().orEmpty()

        return Vod(
            id = idLimpio,
            titulo = title?.trim().orEmpty(),
            miniaturaUrl = miniatura,
            duracion = formatearDuracionHelix(duration),
            fecha = fecha,
            vistas = viewCount.coerceAtLeast(0),
        )
    }

    internal fun ClipHelixDto.aClip(): Clip? {
        val idLimpio = id?.trim().orEmpty()
        if (idLimpio.isEmpty()) return null

        val miniatura = thumbnailUrl?.trim()?.takeIf { it.isNotEmpty() }
        val duracionSeg = if (duration.isFinite() && duration >= 0.0) {
            duration.roundToInt()
        } else {
            0
        }

        return Clip(
            id = idLimpio,
            titulo = title?.trim().orEmpty(),
            miniaturaUrl = miniatura,
            duracionSegundos = duracionSeg,
            vistas = viewCount.coerceAtLeast(0),
            creador = creatorName?.trim().orEmpty(),
            fecha = createdAt?.trim().orEmpty(),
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
        val idCanalLimpio = userId?.trim()?.takeIf { it.isNotEmpty() }

        return Directo(
            login = loginLimpio,
            nombreVisible = nombreVisibleLimpio,
            titulo = title.orEmpty(),
            categoria = gameName.orEmpty(),
            espectadores = (viewerCount ?: 0).coerceAtLeast(0),
            miniaturaUrl = miniatura,
            idCanal = idCanalLimpio,
            etiquetas = tags.orEmpty().mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) },
            idioma = language?.trim()?.takeIf { it.isNotEmpty() },
            idCategoria = gameId?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    private fun calcularReintentarEnSeg(encabezadoReset: String?): Long? {
        val resetEpochSeg = encabezadoReset?.trim()?.toLongOrNull() ?: return null
        return (resetEpochSeg - relojSegundos()).coerceAtLeast(0L)
    }

    internal fun construirUrl(vararg segmentos: String): HttpUrl.Builder {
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

    private data class CuadrupleCanal(
        val usuario: ResultadoHelix<UsuarioHelixDto?>,
        val canal: ResultadoHelix<CanalInfoHelixDto?>,
        val stream: ResultadoHelix<StreamHelixDto?>,
        val seguidores: ResultadoHelix<Int?>,
    )

    companion object {
        const val BASE_HELIX_TWITCH = "https://api.twitch.tv/helix/"
        private const val LIMITE_SEGUIDOS = 100
        private const val LIMITE_POPULARES = 40
        private const val LIMITE_CATEGORIAS = 40
        private const val LIMITE_BUSQUEDA = 20
        private const val LIMITE_CONTENIDO_CANAL = 20
        private const val LIMITE_PROXIMOS = 10
        private const val LONGITUD_MIN_CONSULTA = 2
        private const val LONGITUD_MAX_CONSULTA = 100
        private const val ANCHO_MINIATURA = "440"
        private const val ALTO_MINIATURA = "248"
        private const val ANCHO_MINIATURA_VOD = "320"
        private const val ALTO_MINIATURA_VOD = "180"
        private const val TAMANO_MINIATURA_VOD = "${ANCHO_MINIATURA_VOD}x${ALTO_MINIATURA_VOD}"
        private const val ANCHO_CARATULA = "285"
        private const val ALTO_CARATULA = "380"
        private const val TAMANO_CARATULA_BUSQUEDA = "52x72"
        private const val CABECERA_RATELIMIT_RESET = "Ratelimit-Reset"
        private const val COLOR_CHEERMOTE_POR_DEFECTO = 0x979797
        private const val HOST_INSIGNIAS_TWITCH = "static-cdn.jtvnw.net"
        private const val MENSAJE_CONSULTA_INVALIDA = "La consulta debe tener entre 2 y 100 caracteres"

        internal fun esUrlInsigniaValida(url: String): Boolean {
            val limpia = url.trim()
            if (limpia.isEmpty()) return false
            val parsed = limpia.toHttpUrlOrNull() ?: return false
            return parsed.scheme == "https" &&
                parsed.host.equals(HOST_INSIGNIAS_TWITCH, ignoreCase = true) &&
                parsed.username.isEmpty() &&
                parsed.password.isEmpty()
        }
    }
}
