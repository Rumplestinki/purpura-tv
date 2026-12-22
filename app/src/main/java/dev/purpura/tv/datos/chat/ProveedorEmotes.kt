package dev.purpura.tv.datos.chat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.coroutines.coroutineContext

open class ProveedorEmotes(
    private val cliente: OkHttpClient,
    urlBase7Tv: String = URL_BASE_7TV,
    urlBaseBttv: String = URL_BASE_BTTV,
    urlBaseFfz: String = URL_BASE_FFZ,
    private val dispatcherIo: CoroutineDispatcher = Dispatchers.IO,
) {
    private val base7Tv = urlBase7Tv.trimEnd('/')
    private val baseBttv = urlBaseBttv.trimEnd('/')
    private val baseFfz = urlBaseFfz.trimEnd('/')

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Volatile
    private var idCanalActual: String? = null

    @Volatile
    private var canal7Tv: Map<String, Segmento.Emote> = emptyMap()

    @Volatile
    private var canalBttv: Map<String, Segmento.Emote> = emptyMap()

    @Volatile
    private var canalFfz: Map<String, Segmento.Emote> = emptyMap()

    @Volatile
    private var globales7Tv: Map<String, Segmento.Emote> = emptyMap()

    @Volatile
    private var globalesBttv: Map<String, Segmento.Emote> = emptyMap()

    @Volatile
    private var globalesFfz: Map<String, Segmento.Emote> = emptyMap()

    open suspend fun cargarGlobales() = coroutineScope {
        val tarea7Tv = async(dispatcherIo) { cargar7TvGlobal() }
        val tareaBttv = async(dispatcherIo) { cargarBttvGlobal() }
        val tareaFfz = async(dispatcherIo) { cargarFfzGlobal() }

        tarea7Tv.await()?.let { globales7Tv = it }
        tareaBttv.await()?.let { globalesBttv = it }
        tareaFfz.await()?.let { globalesFfz = it }
    }

    open suspend fun cargarCanal(idCanal: String) {
        val idLimpio = idCanal.trim()
        if (idLimpio.isEmpty()) return

        if (idCanalActual != idLimpio) {
            idCanalActual = idLimpio
            canal7Tv = emptyMap()
            canalBttv = emptyMap()
            canalFfz = emptyMap()
        }

        coroutineScope {
            val tarea7Tv = async(dispatcherIo) { cargar7TvCanal(idLimpio) }
            val tareaBttv = async(dispatcherIo) { cargarBttvCanal(idLimpio) }
            val tareaFfz = async(dispatcherIo) { cargarFfzCanal(idLimpio) }

            val resultado7Tv = tarea7Tv.await()
            val resultadoBttv = tareaBttv.await()
            val resultadoFfz = tareaFfz.await()

            if (idCanalActual == idLimpio) {
                resultado7Tv?.let { canal7Tv = it }
                resultadoBttv?.let { canalBttv = it }
                resultadoFfz?.let { canalFfz = it }
            }
        }
    }

    open fun buscar(nombre: String): Segmento.Emote? {
        if (nombre.isEmpty()) return null
        return canal7Tv[nombre]
            ?: canalBttv[nombre]
            ?: canalFfz[nombre]
            ?: globales7Tv[nombre]
            ?: globalesBttv[nombre]
            ?: globalesFfz[nombre]
    }

    private suspend fun cargar7TvGlobal(): Map<String, Segmento.Emote>? =
        cargarSeguro("$base7Tv/emote-sets/global") { cuerpo ->
            val conjunto = json.decodeFromString<ConjuntoEmotes7TvDto>(cuerpo)
            mapearEmotes7Tv(conjunto.emotes)
        }

    private suspend fun cargar7TvCanal(idCanal: String): Map<String, Segmento.Emote>? =
        cargarSeguro("$base7Tv/users/twitch/$idCanal") { cuerpo ->
            val usuario = json.decodeFromString<Usuario7TvDto>(cuerpo)
            mapearEmotes7Tv(usuario.emoteSet?.emotes)
        }

    private suspend fun cargarBttvGlobal(): Map<String, Segmento.Emote>? =
        cargarSeguro("$baseBttv/emotes/global") { cuerpo ->
            val lista = json.decodeFromString<List<EmoteBttvDto>>(cuerpo)
            mapearEmotesBttv(lista)
        }

    private suspend fun cargarBttvCanal(idCanal: String): Map<String, Segmento.Emote>? =
        cargarSeguro("$baseBttv/users/twitch/$idCanal") { cuerpo ->
            val usuario = json.decodeFromString<UsuarioBttvDto>(cuerpo)
            val mapa = LinkedHashMap<String, Segmento.Emote>()
            agregarEmotesBttv(mapa, usuario.sharedEmotes)
            agregarEmotesBttv(mapa, usuario.channelEmotes)
            mapa
        }

    private suspend fun cargarFfzGlobal(): Map<String, Segmento.Emote>? =
        cargarSeguro("$baseFfz/set/global") { cuerpo ->
            val respuesta = json.decodeFromString<RespuestaGlobalFfzDto>(cuerpo)
            val sets = respuesta.sets.orEmpty()
            val idsPorDefecto = respuesta.defaultSets.orEmpty()
            val conjuntosSeleccionados = if (idsPorDefecto.isNotEmpty()) {
                idsPorDefecto.mapNotNull { sets[it.toString()] }
            } else {
                sets.values.toList()
            }
            mapearConjuntosFfz(conjuntosSeleccionados)
        }

    private suspend fun cargarFfzCanal(idCanal: String): Map<String, Segmento.Emote>? =
        cargarSeguro("$baseFfz/room/id/$idCanal") { cuerpo ->
            val respuesta = json.decodeFromString<RespuestaCanalFfzDto>(cuerpo)
            mapearConjuntosFfz(respuesta.sets.orEmpty().values)
        }

    private suspend fun cargarSeguro(
        url: String,
        parsear: (String) -> Map<String, Segmento.Emote>,
    ): Map<String, Segmento.Emote>? = withContext(dispatcherIo) {
        try {
            val cuerpo = descargarTexto(url) ?: return@withContext null
            parsear(cuerpo)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            coroutineContext.ensureActive()
            null
        }
    }

    private suspend fun descargarTexto(url: String): String? = withContext(dispatcherIo) {
        val peticion = Request.Builder().url(url).get().build()
        val llamada = cliente.newCall(peticion)
        val handle = coroutineContext[Job]?.invokeOnCompletion { causa ->
            if (causa != null) llamada.cancel()
        }
        try {
            llamada.execute().use { respuesta ->
                if (!respuesta.isSuccessful) return@withContext null
                respuesta.body.string()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            coroutineContext.ensureActive()
            null
        } finally {
            handle?.dispose()
        }
    }

    private fun mapearEmotes7Tv(emotes: List<Emote7TvDto>?): Map<String, Segmento.Emote> {
        if (emotes.isNullOrEmpty()) return emptyMap()
        val mapa = LinkedHashMap<String, Segmento.Emote>(emotes.size)
        for (emote in emotes) {
            if (emote.id.isBlank() || emote.name.isBlank()) continue
            mapa[emote.name] = Segmento.Emote(
                nombre = emote.name,
                url = "https://cdn.7tv.app/emote/${emote.id}/2x.webp",
                origen = OrigenEmote.SEVEN_TV,
            )
        }
        return mapa
    }

    private fun mapearEmotesBttv(emotes: List<EmoteBttvDto>?): Map<String, Segmento.Emote> {
        val mapa = LinkedHashMap<String, Segmento.Emote>()
        agregarEmotesBttv(mapa, emotes)
        return mapa
    }

    private fun agregarEmotesBttv(
        destino: MutableMap<String, Segmento.Emote>,
        emotes: List<EmoteBttvDto>?,
    ) {
        if (emotes.isNullOrEmpty()) return
        for (emote in emotes) {
            if (emote.id.isBlank() || emote.code.isBlank()) continue
            destino[emote.code] = Segmento.Emote(
                nombre = emote.code,
                url = "https://cdn.betterttv.net/emote/${emote.id}/2x",
                origen = OrigenEmote.BTTV,
            )
        }
    }

    private fun mapearConjuntosFfz(conjuntos: Collection<ConjuntoFfzDto>): Map<String, Segmento.Emote> {
        if (conjuntos.isEmpty()) return emptyMap()
        val mapa = LinkedHashMap<String, Segmento.Emote>()
        for (conjunto in conjuntos) {
            for (emote in conjunto.emoticons.orEmpty()) {
                if (emote.name.isBlank()) continue
                val url = seleccionarMejorUrlFfz(emote.urls.orEmpty()) ?: continue
                mapa[emote.name] = Segmento.Emote(
                    nombre = emote.name,
                    url = url,
                    origen = OrigenEmote.FFZ,
                )
            }
        }
        return mapa
    }

    companion object {
        const val URL_BASE_7TV = "https://7tv.io/v3"
        const val URL_BASE_BTTV = "https://api.betterttv.net/3/cached"
        const val URL_BASE_FFZ = "https://api.frankerfacez.com/v1"

        internal fun seleccionarMejorUrlFfz(urls: Map<String, String?>): String? {
            val seleccionada = urls.entries
                .mapNotNull { (escala, url) ->
                    val limpia = url?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    (escala.toIntOrNull() ?: 0) to limpia
                }
                .maxByOrNull { it.first }
                ?.second
                ?: return null
            return if (seleccionada.startsWith("//")) {
                "https:$seleccionada"
            } else {
                seleccionada
            }
        }
    }
}
