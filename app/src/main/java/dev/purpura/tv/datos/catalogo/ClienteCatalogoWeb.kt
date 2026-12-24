package dev.purpura.tv.datos.catalogo

import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.player.stream.ResolvedorTwitchGql
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Listas públicas de Explorar leídas de la GraphQL web de Twitch.
 *
 * Privacidad: solo lleva el identificador público de la web; nunca el token ni datos de la cuenta.
 *
 * Solo se pide la primera página: con cursor, Twitch exige una comprobación de integridad que esta
 * app no hace. Cualquier respuesta que no sea la esperada se devuelve como `null`.
 */
class ClienteCatalogoWeb(
    cliente: OkHttpClient,
    private val urlGql: HttpUrl = ResolvedorTwitchGql.URL_GQL_PRODUCCION,
    limiteTotalMs: Long = LIMITE_TOTAL_MS,
    private val ahora: () -> Instant = Instant::now,
) {
    private val cliente = cliente.newBuilder()
        .callTimeout(limiteTotalMs, TimeUnit.MILLISECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    internal suspend fun categorias(filtro: FiltroCategorias): List<CategoriaCatalogo>? {
        val variables = buildJsonObject {
            put("limite", LIMITE_CATEGORIAS)
            putJsonObject("opciones") {
                put("sort", ORDEN_CATEGORIAS)
                if (!filtro.estaVacio) put("tags", listaJson(filtro.idsEtiquetas))
            }
        }
        val momento = ahora()
        return consultar(CONSULTA_CATEGORIAS, variables) { datos ->
            datos.games?.edges?.convertir { it?.node?.aCategoria(momento) }
        }?.distinctBy { it.id }
    }

    internal suspend fun etiquetas(): List<EtiquetaCatalogo>? =
        consultar(CONSULTA_ETIQUETAS, buildJsonObject { put("limite", LIMITE_ETIQUETAS) }) { datos ->
            datos.searchCategoryTags?.convertir { it?.aEtiqueta() }
        }?.distinctBy { it.id }

    internal suspend fun directos(filtro: FiltroDirectos): List<Directo>? {
        val idCategoria = filtro.idCategoria?.takeIf { it.isNotBlank() }
        val variables = buildJsonObject {
            if (idCategoria != null) put("id", idCategoria)
            put("limite", if (idCategoria != null) LIMITE_DIRECTOS_CATEGORIA else LIMITE_DIRECTOS)
            putJsonObject("opciones") {
                put("sort", filtro.orden.valorWeb)
                filtro.idioma?.let { put("broadcasterLanguages", listaJson(listOf(it.valorWeb))) }
                filtro.etiqueta?.trim()?.takeIf { it.isNotEmpty() }
                    ?.let { put("freeformTags", listaJson(listOf(it))) }
            }
        }
        val consulta = if (idCategoria != null) CONSULTA_DIRECTOS_CATEGORIA else CONSULTA_DIRECTOS
        return consultar(consulta, variables) { datos ->
            val conexion = if (idCategoria != null) datos.game?.streams else datos.streams
            conexion?.edges?.convertir { it?.node?.aDirecto() }
        }?.distinctBy { it.login.lowercase() }
    }

    private fun listaJson(valores: List<String>) = JsonArray(valores.map(::JsonPrimitive))

    /** Salta lo que no se entiende; si no se entiende nada, el formato cambió y devuelve `null`. */
    private fun <T, R : Any> List<T>.convertir(transformar: (T) -> R?): List<R>? {
        val validos = mapNotNull(transformar)
        return validos.takeIf { isEmpty() || it.isNotEmpty() }
    }

    private suspend fun <T> consultar(
        consulta: String,
        variables: JsonObject,
        extraer: (DatosWebDto) -> T?,
    ): T? {
        val cuerpo = buildJsonObject {
            put("query", consulta)
            put("variables", variables)
        }.toString()
        val peticion = Request.Builder()
            .url(urlGql)
            .header("Client-ID", ResolvedorTwitchGql.CLIENT_ID)
            // Sin esto, los nombres de las etiquetas llegan en inglés.
            .header("Accept-Language", IDIOMA_RESPUESTA)
            .post(cuerpo.toRequestBody(MEDIA_TYPE_JSON))
            .build()
        val texto = pedir(peticion) ?: return null
        return withContext(Dispatchers.Default) {
            try {
                json.decodeFromString<RespuestaWebDto>(texto).data?.let(extraer)
            } catch (_: IllegalArgumentException) {
                null // SerializationException incluida: el formato no es el esperado.
            }
        }
    }

    private suspend fun pedir(peticion: Request): String? = suspendCancellableCoroutine { continuacion ->
        val llamada = cliente.newCall(peticion)
        continuacion.invokeOnCancellation { llamada.cancel() }
        llamada.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuacion.resume(null)

                override fun onResponse(call: Call, response: Response) {
                    val texto = try {
                        response.use { if (it.isSuccessful) it.body.string() else null }
                    } catch (_: IOException) {
                        null
                    }
                    continuacion.resume(texto)
                }
            },
        )
    }

    companion object {
        const val LIMITE_TOTAL_MS = 4_000L

        // Máximos que admite Twitch en cada lista.
        private const val LIMITE_CATEGORIAS = 100
        private const val LIMITE_DIRECTOS = 30
        private const val LIMITE_DIRECTOS_CATEGORIA = 100
        private const val LIMITE_ETIQUETAS = 100

        private const val ORDEN_CATEGORIAS = "VIEWER_COUNT"
        private const val IDIOMA_RESPUESTA = "es-ES"
        private val MEDIA_TYPE_JSON = "application/json; charset=utf-8".toMediaType()

        private const val CONSULTA_CATEGORIAS =
            "query CatalogoCategorias(\$limite:Int!,\$opciones:GameOptions){" +
                "games(first:\$limite,options:\$opciones){edges{node{id name displayName viewersCount " +
                "boxArtURL(width:285,height:380) originalReleaseDate " +
                "tags(tagType:CONTENT){id localizedName}}}}}"

        private const val CONSULTA_ETIQUETAS =
            "query CatalogoEtiquetas(\$limite:Int!){" +
                "searchCategoryTags(userQuery:\"\",limit:\$limite){id localizedName}}"

        private const val CAMPOS_DIRECTOS =
            "edges{node{title viewersCount previewImageURL(width:440,height:248) " +
                "broadcaster{id login displayName profileImageURL(width:70) roles{isPartner} " +
                "broadcastSettings{language}} game{id displayName} freeformTags{name}}}"

        private const val CONSULTA_DIRECTOS =
            "query CatalogoDirectos(\$limite:Int!,\$opciones:StreamOptions){" +
                "streams(first:\$limite,options:\$opciones){$CAMPOS_DIRECTOS}}"

        private const val CONSULTA_DIRECTOS_CATEGORIA =
            "query CatalogoDirectosCategoria(\$id:ID!,\$limite:Int!,\$opciones:GameStreamOptions){" +
                "game(id:\$id){streams(first:\$limite,options:\$opciones){$CAMPOS_DIRECTOS}}}"
    }
}
