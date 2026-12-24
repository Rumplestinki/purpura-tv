package dev.purpura.tv.ui.inicio

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.purpura.tv.ui.comun.DimensionesPantalla

internal const val PROPORCION_MAXIMA_CARRUSEL = 0.45f
private const val PROPORCION_MINIATURA = 16f / 9f

/** Ancho del panel de datos respecto al de la miniatura. */
private const val PROPORCION_PANEL = 0.62f

/** Lo que ocupa la tarjeta del centro; el resto deja ver las vecinas. */
private const val PROPORCION_CENTRO = 0.8f
private const val PROPORCION_VECINA = 0.86f
internal val AltoPuntosCarrusel = 16.dp

internal enum class TeclaCarrusel { IZQUIERDA, DERECHA }

internal sealed interface AccionCarrusel {
    data class IrA(val indice: Int) : AccionCarrusel

    /** La tecla se queda en el carrusel sin hacer nada. */
    data object Ignorar : AccionCarrusel

    /** La tecla sigue su camino: a la izquierda del primero está el menú. */
    data object Salir : AccionCarrusel
}

internal fun decidirTeclaCarrusel(tecla: TeclaCarrusel, indice: Int, total: Int): AccionCarrusel = when (tecla) {
    TeclaCarrusel.IZQUIERDA -> if (indice > 0) AccionCarrusel.IrA(indice - 1) else AccionCarrusel.Salir
    TeclaCarrusel.DERECHA -> if (indice < total - 1) AccionCarrusel.IrA(indice + 1) else AccionCarrusel.Ignorar
}

/** Qué destacado queda en el centro al llegar una lista: el mismo o, si ya no está, su vecino. */
internal fun elegirDestacado(anteriores: List<String>, actuales: List<String>, elegido: String?): String? = when {
    actuales.isEmpty() -> null
    elegido == null -> actuales.first()
    elegido in actuales -> elegido
    else -> buscarVecino(idsAnteriores = anteriores, idsActuales = actuales, idPerdido = elegido)
}

/** Qué destacado está en el centro. Vive en la pantalla: sobrevive a que el carrusel salga de la vista. */
@Stable
internal class EstadoCarrusel {
    private var elegido: String? by mutableStateOf(null)
    private var logins: List<String> = emptyList()

    fun indiceEn(actuales: List<String>): Int =
        actuales.indexOf(elegirDestacado(logins, actuales, elegido)).coerceAtLeast(0)

    /** Tras pintar una lista, recuerda lo que se ve para encontrarlo en la siguiente. */
    fun fijar(actuales: List<String>) {
        elegido = elegirDestacado(logins, actuales, elegido)
        logins = actuales
    }

    fun elegir(login: String) {
        elegido = login
    }
}

internal data class MedidasCarrusel(
    val ancho: Dp,
    val altoTarjeta: Dp,
    val anchoMiniatura: Dp,
    val anchoPanel: Dp,
    val altoVecina: Dp,
    val anchoVecina: Dp,
) {
    val anchoCentro: Dp get() = anchoMiniatura + anchoPanel
    val altoTotal: Dp get() = altoTarjeta + AltoPuntosCarrusel
}

internal fun calcularMedidasCarrusel(dimensiones: DimensionesPantalla): MedidasCarrusel {
    val ancho = (dimensiones.anchoPantalla - dimensiones.anchoMenuCerrado - dimensiones.margenHorizontal * 2)
        .coerceAtLeast(160.dp)
    val altoMaximo = dimensiones.altoPantalla * PROPORCION_MAXIMA_CARRUSEL - AltoPuntosCarrusel
    val anchoMiniatura = minOf(
        altoMaximo * PROPORCION_MINIATURA,
        ancho * PROPORCION_CENTRO / (1f + PROPORCION_PANEL),
    )
    val altoTarjeta = anchoMiniatura / PROPORCION_MINIATURA
    val altoVecina = altoTarjeta * PROPORCION_VECINA
    return MedidasCarrusel(
        ancho = ancho,
        altoTarjeta = altoTarjeta,
        anchoMiniatura = anchoMiniatura,
        anchoPanel = anchoMiniatura * PROPORCION_PANEL,
        altoVecina = altoVecina,
        anchoVecina = altoVecina * PROPORCION_MINIATURA,
    )
}

private val TAMANO_EN_URL = Regex("-\\d+x\\d+(?=\\.[a-z]+(\\?|$))")

/** Twitch da la miniatura del tamaño que diga la dirección; la de las tarjetas se vería borrosa aquí. */
internal fun miniaturaDeTamano(url: String, ancho: Int, alto: Int): String =
    url.replace(TAMANO_EN_URL, "-${ancho}x$alto")
