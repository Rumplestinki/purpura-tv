package dev.purpura.tv.ui.canal

import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.helix.DirectoProgramado
import dev.purpura.tv.datos.helix.PerfilCanal
import dev.purpura.tv.datos.helix.Vod
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class PestanaCanal {
    Videos,
    Clips,
    AcercaDe,
    Proximos,
}

sealed interface EstadoListaCanal<out T> {
    data object Cargando : EstadoListaCanal<Nothing>
    data object Vacio : EstadoListaCanal<Nothing>
    data class Error(val mensaje: String) : EstadoListaCanal<Nothing>
    data class Lista<T>(
        val elementos: List<T>,
        val cursorSiguiente: String? = null,
        val cargandoMas: Boolean = false,
        val errorPaginacion: String? = null,
    ) : EstadoListaCanal<T> {
        val hayMasPaginas: Boolean
            get() = !cursorSiguiente.isNullOrBlank()
    }
}

sealed interface EstadoPerfilCanal {
    data object Cargando : EstadoPerfilCanal
    data object SinSesion : EstadoPerfilCanal
    data object SesionCaducada : EstadoPerfilCanal
    data class Error(val mensaje: String) : EstadoPerfilCanal
    data class Cargado(val perfil: PerfilCanal) : EstadoPerfilCanal
}

data class EstadoCanal(
    val idCanal: String,
    val perfil: EstadoPerfilCanal = EstadoPerfilCanal.Cargando,
    val pestanaActiva: PestanaCanal = PestanaCanal.Videos,
    val vods: EstadoListaCanal<Vod> = EstadoListaCanal.Cargando,
    val clips: EstadoListaCanal<Clip> = EstadoListaCanal.Cargando,
    val proximos: EstadoListaCanal<DirectoProgramado> = EstadoListaCanal.Cargando,
) {
    /** La pestaña «Próximos» solo existe con al menos un directo por venir. */
    val mostrarProximos: Boolean
        get() = proximos is EstadoListaCanal.Lista
}

internal val LOCALE_ES = Locale.forLanguageTag("es")
private val FORMATO_FECHA_CORTA = DateTimeFormatter.ofPattern("d MMM yyyy", LOCALE_ES)
private val FORMATO_FECHA_LARGA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", LOCALE_ES)

fun formatearFechaCortaCanal(iso: String?): String = formatearFechaIso(iso, FORMATO_FECHA_CORTA)

fun formatearFechaLargaCanal(iso: String?): String = formatearFechaIso(iso, FORMATO_FECHA_LARGA)

private fun formatearFechaIso(iso: String?, formato: DateTimeFormatter): String {
    val limpia = iso?.trim().orEmpty()
    if (limpia.isEmpty()) return ""
    return runCatching {
        Instant.parse(limpia)
            .atZone(ZoneOffset.UTC)
            .toLocalDate()
            .format(formato)
    }.getOrDefault("")
}
