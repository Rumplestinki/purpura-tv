package dev.purpura.tv.ui.siguiendo

import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.seguidos.EstadoSeguidos
import java.util.Locale
import kotlin.math.floor

/** Las pestañas, en el orden en que se ven. */
enum class PestanaSiguiendo { RESUMEN, EN_VIVO, VIDEOS, CATEGORIAS, CANALES }

/** Las filas de Resumen, en el orden en que salen. */
enum class FilaResumen { EN_VIVO, CONTINUAR_VIENDO, VIDEOS, PROXIMOS, CATEGORIAS }

/** Cuántas tarjetas lleva cada fila de Resumen antes de «Mostrar todo». */
const val MAXIMO_POR_FILA_RESUMEN = 10

/** Cuántos elementos hay para cada fila de Resumen. */
data class ConteoResumen(
    val enVivo: Int = 0,
    val continuarViendo: Int = 0,
    val videos: Int = 0,
    val proximos: Int = 0,
    val categorias: Int = 0,
)

/** Las filas que tienen algo que mostrar; la que no tiene nada no sale. */
fun filasDelResumen(conteo: ConteoResumen): List<FilaResumen> = buildList {
    if (conteo.enVivo > 0) add(FilaResumen.EN_VIVO)
    if (conteo.continuarViendo > 0) add(FilaResumen.CONTINUAR_VIENDO)
    if (conteo.videos > 0) add(FilaResumen.VIDEOS)
    if (conteo.proximos > 0) add(FilaResumen.PROXIMOS)
    if (conteo.categorias > 0) add(FilaResumen.CATEGORIAS)
}

/** Qué enseña Resumen. */
enum class SituacionResumen { FILAS, CARGANDO, ERROR, SESION_CADUCADA, VACIO }

/**
 * Si hay filas, se enseñan. Si no, depende de cómo van las listas: mientras alguna carga son
 * esqueletos; si alguna dice que la sesión caducó, eso; si alguna falló, el error; y si todas
 * respondieron sin nada, un mensaje de «nada que mostrar».
 */
fun situacionResumen(
    conteo: ConteoResumen,
    canales: EstadoSeguidos<*>,
    videos: EstadoSeguidos<*>,
    proximos: EstadoSeguidos<*>,
): SituacionResumen {
    if (filasDelResumen(conteo).isNotEmpty()) return SituacionResumen.FILAS
    val listas = listOf(canales, videos, proximos)
    return when {
        listas.any { it is EstadoSeguidos.SinSesion } -> SituacionResumen.SESION_CADUCADA
        listas.any { it is EstadoSeguidos.Cargando } -> SituacionResumen.CARGANDO
        listas.any { it is EstadoSeguidos.Error } -> SituacionResumen.ERROR
        else -> SituacionResumen.VACIO
    }
}

/** Quien no sigue a nadie: Twitch contestó con cero canales y no hay ningún directo. */
fun noSigueANadie(canales: EstadoSeguidos<*>, hayDirectos: Boolean): Boolean =
    canales is EstadoSeguidos.Vacio && !hayDirectos

/** La pestaña que tiene más de lo que la fila enseña. `null`: la fila no tiene pestaña propia. */
fun pestanaDeFila(fila: FilaResumen): PestanaSiguiendo? = when (fila) {
    FilaResumen.EN_VIVO -> PestanaSiguiendo.EN_VIVO
    FilaResumen.VIDEOS -> PestanaSiguiendo.VIDEOS
    FilaResumen.CATEGORIAS -> PestanaSiguiendo.CATEGORIAS
    FilaResumen.CONTINUAR_VIENDO, FilaResumen.PROXIMOS -> null
}

/**
 * A qué pestaña lleva el «Mostrar todo» de [fila], o `null` si la fila no lo lleva: no tiene pestaña
 * propia o su pestaña no tiene más que enseñar. [hayMas]: quedan elementos por pedir.
 */
fun destinoMostrarTodo(fila: FilaResumen, total: Int, hayMas: Boolean = false): PestanaSiguiendo? {
    val pestana = pestanaDeFila(fila) ?: return null
    return pestana.takeIf { total > MAXIMO_POR_FILA_RESUMEN || hayMas }
}

/** Atrás desde otra pestaña vuelve a Resumen; desde Resumen no hace nada (lo de siempre). */
fun pestanaAlPulsarAtras(activa: PestanaSiguiendo): PestanaSiguiendo? =
    if (activa == PestanaSiguiendo.RESUMEN) null else PestanaSiguiendo.RESUMEN

/** Por qué cambia la pestaña. */
enum class OrigenCambioPestana { OK_EN_PESTANA, ATRAS }

/** A dónde va el foco tras cambiar de pestaña. */
enum class DestinoFocoPestana { NINGUNO, PESTANA_ACTIVA }

/**
 * Con OK el foco ya está en la pestaña y no se toca. Con Atrás venía del contenido que acaba de
 * desaparecer: va a la pestaña, que queda a un «arriba» de lo que se ve. Con el foco en el menú no
 * se toca nunca.
 */
fun destinoFocoAlCambiarPestana(origen: OrigenCambioPestana, focoEnMenu: Boolean): DestinoFocoPestana = when {
    focoEnMenu -> DestinoFocoPestana.NINGUNO
    origen == OrigenCambioPestana.ATRAS -> DestinoFocoPestana.PESTANA_ACTIVA
    else -> DestinoFocoPestana.NINGUNO
}

/**
 * Si hay que llevar el foco al contenido cuando cambia el estado de la pantalla (de «cargando» a la
 * lista, de un error a «cargando»…). Al entrar no: ya lo pide la app. Con el foco en el menú, o al
 * volver del mosaico (que lo lleva al botón), tampoco.
 */
fun debePedirFocoAlCambiarEstado(
    claveAnterior: String?,
    claveNueva: String,
    focoEnMenu: Boolean,
    restaurandoFoco: Boolean,
): Boolean = claveAnterior != null && claveAnterior != claveNueva && !focoEnMenu && !restaurandoFoco

/** La última tarjeta con el foco: la fila y su clave dentro de la fila. */
data class UltimaTarjeta(val fila: String, val clave: String)

/**
 * A qué tarjeta lleva «abajo» desde las pestañas: la última usada si sigue en pantalla y, si no, la
 * primera.
 */
fun tarjetaAlBajar(
    ultima: UltimaTarjeta?,
    primera: UltimaTarjeta?,
    existe: (UltimaTarjeta) -> Boolean,
): UltimaTarjeta? = ultima?.takeIf(existe) ?: primera?.takeIf(existe)

/** Una lista que ya se pidió no se vuelve a pedir hasta que pasen estos milisegundos. */
const val EDAD_MAXIMA_LISTA_MS = 15 * 60_000L

/**
 * Si hay que pedir la lista. Pedirla de nuevo la deja en la primera tanda y encoge lo que se ve, así
 * que no se hace si la lista es reciente. [cargadaEn]: cuándo terminó la última carga (`null`: nunca).
 */
fun debeCargarLista(
    estado: EstadoSeguidos<*>,
    cargadaEn: Long?,
    ahora: Long,
    enCurso: Boolean,
): Boolean {
    if (enCurso) return false
    if (cargadaEn == null) return true
    return when (estado) {
        EstadoSeguidos.Cargando, is EstadoSeguidos.Error, EstadoSeguidos.SinSesion -> true
        is EstadoSeguidos.Lista, EstadoSeguidos.Vacio -> ahora - cargadaEn >= EDAD_MAXIMA_LISTA_MS
    }
}

/** Qué abre OK en un canal de la pestaña Canales. */
enum class DestinoCanal { DIRECTO, PAGINA_DEL_CANAL }

/** OK abre el directo si el canal está en vivo y, si no, su página; OK mantenido, siempre su página. */
fun destinoDeCanal(enVivo: Boolean, pulsacionLarga: Boolean): DestinoCanal =
    if (enVivo && !pulsacionLarga) DestinoCanal.DIRECTO else DestinoCanal.PAGINA_DEL_CANAL

/** Por espectadores y, a igualdad, por nombre; sin repetir canales. Se calcula una vez, no al pintar. */
fun ordenarEnVivoPorEspectadores(directos: List<Directo>): List<Directo> = directos
    .distinctBy { it.login.lowercase(Locale.ROOT) }
    .sortedWith(
        compareByDescending<Directo> { it.espectadores }
            .thenBy { it.nombreVisible.lowercase(Locale.ROOT) }
            .thenBy { it.login },
    )

/**
 * Columnas de una rejilla cuyas miniaturas miden [anchoMiniaturaDp] y van separadas [separacionDp]
 * (la separación visible entre miniaturas), en [anchoDisponibleDp].
 */
fun columnasRejilla(anchoDisponibleDp: Float, anchoMiniaturaDp: Float, separacionDp: Float): Int {
    if (anchoDisponibleDp <= 0f || anchoMiniaturaDp <= 0f) return 1
    val separacion = separacionDp.coerceAtLeast(0f)
    return floor((anchoDisponibleDp + separacion) / (anchoMiniaturaDp + separacion)).toInt().coerceAtLeast(1)
}

/** Cuándo pedir más en una rejilla: al llegar el foco a la última fila. */
fun debeCargarMas(indiceEnfocado: Int, total: Int, columnas: Int, hayMas: Boolean, cargandoMas: Boolean): Boolean {
    if (!hayMas || cargandoMas || total <= 0) return false
    val primeraDeLaUltimaFila = (total - columnas.coerceAtLeast(1)).coerceAtLeast(0)
    return indiceEnfocado >= primeraDeLaUltimaFila
}

/** Twitch todavía no tiene la miniatura de una grabación que se está haciendo ahora. */
private const val MARCA_MINIATURA_PENDIENTE = "404_processing"

/**
 * La miniatura que se enseña en un video. Si la de Twitch está vacía o es la de «procesando»
 * (el canal está en vivo y la grabación sigue en marcha), se usa la de su directo; si tampoco hay,
 * `null`: la tarjeta pinta su fondo liso, nunca una imagen rota.
 */
fun miniaturaDeVideo(miniaturaVideo: String?, miniaturaDirecto: String?): String? {
    val propia = miniaturaVideo?.trim()
    if (!propia.isNullOrEmpty() && !propia.contains(MARCA_MINIATURA_PENDIENTE)) return propia
    return miniaturaDirecto?.trim()?.takeIf { it.isNotEmpty() && !it.contains(MARCA_MINIATURA_PENDIENTE) }
}

/** Un solo próximo directo por canal, el más cercano; el resultado va del más cercano al más lejano. */
fun <T> unoPorCanal(proximos: List<T>, inicio: (T) -> java.time.Instant, canal: (T) -> String): List<T> =
    proximos.sortedBy(inicio).distinctBy(canal)

/** El título de un próximo directo: el suyo; si no trae, su categoría; si tampoco, [alternativa]. */
fun tituloDeProximo(titulo: String, categoria: String, alternativa: String): String =
    titulo.trim().ifEmpty { categoria.trim().ifEmpty { alternativa } }
