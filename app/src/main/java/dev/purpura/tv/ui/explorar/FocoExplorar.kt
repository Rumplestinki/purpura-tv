package dev.purpura.tv.ui.explorar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester

internal data class DestinoFoco(val clave: String, val indice: Int)

/** La tarjeta de [objetivo] si sigue en la lista; si no, la primera. */
internal fun resolverDestinoFoco(claves: List<String>, objetivo: String?): DestinoFoco? {
    if (claves.isEmpty()) return null
    val indice = claves.indexOf(objetivo).coerceAtLeast(0)
    return DestinoFoco(clave = claves[indice], indice = indice)
}

internal const val CLAVE_PESTANAS = "pestanas"
private const val PREFIJO_FILTRO = "filtro_"

internal fun claveAcceso(acceso: AccesoExplorar): String = "acceso_${acceso.name}"

internal fun claveFiltro(boton: BotonFiltro): String = PREFIJO_FILTRO + boton.name

/**
 * A dónde llevar el foco si estaba en [enfocada] y ese botón ya no sale en [claves]. `null` si no hay
 * que moverlo. Al quitar los filtros se queda en la barra; en lo demás pasa a las pestañas.
 */
internal fun destinoSiSeEsconde(enfocada: String?, claves: List<String>): String? {
    if (enfocada == null || enfocada in claves) return null
    val primerFiltro = claves.firstOrNull { it.startsWith(PREFIJO_FILTRO) }
    val pestanas = CLAVE_PESTANAS.takeIf { it in claves }
    return if (enfocada == claveFiltro(BotonFiltro.QUITAR)) primerFiltro ?: pestanas else pestanas ?: primerFiltro
}

/** Al cerrar un panel se vuelve al botón que lo abrió, si todavía está. */
internal fun destinoTrasPanel(boton: BotonFiltro, claves: List<String>): String? =
    destinoSiSeEsconde(claveFiltro(boton), claves) ?: claveFiltro(boton)

/** Lo que queda justo encima de la primera fila de tarjetas. */
internal fun claveSobreRejilla(claves: List<String>): String =
    claves.firstOrNull { it.startsWith(PREFIJO_FILTRO) } ?: CLAVE_PESTANAS

/** Focos de la cabecera. No es estado de Compose: moverse por ella no recompone la rejilla. */
internal class FocosCabecera {
    private val focos = HashMap<String, FocusRequester>()
    var pestanaActiva: PestanaExplorar = PestanaExplorar.CATEGORIAS

    /** Clave del botón con el foco; `null` si el foco no está en la cabecera. */
    var enfocada: String? = null

    fun dePestana(pestana: PestanaExplorar): FocusRequester = de("pestana_${pestana.name}")

    fun de(clave: String): FocusRequester =
        if (clave == CLAVE_PESTANAS) dePestana(pestanaActiva) else focos.getOrPut(clave) { FocusRequester() }

    fun pedir(clave: String): Boolean = runCatching { de(clave).requestFocus() }.getOrDefault(false)

    fun alCambiarFoco(clave: String, tieneFoco: Boolean) {
        if (tieneFoco) enfocada = clave else if (enfocada == clave) enfocada = null
    }
}

/** `sin_sesion` y `sesion_caducada` ocupan toda la pantalla, sin cabecera. */
internal fun <T> claveDe(estado: EstadoLista<T>): String = when (estado) {
    EstadoLista.Cargando -> "cargando"
    EstadoLista.SinSesion -> "sin_sesion"
    EstadoLista.SesionCaducada -> "sesion_caducada"
    is EstadoLista.Error -> "error"
    is EstadoLista.Listo -> if (estado.elementos.isEmpty()) "listo_vacio" else "listo"
}

internal fun tieneCabecera(claveEstado: String): Boolean =
    claveEstado != "sin_sesion" && claveEstado != "sesion_caducada"

/**
 * Lleva el foco al contenido cuando cambia el estado, salvo que la persona lo tenga en otro sitio.
 * [focoOcupado] se mira al componer, antes de que desaparezca lo que tenía el foco.
 */
@Composable
internal fun SeguirEstadoConFoco(
    claveEstado: String,
    focoInicial: FocusRequester,
    restaurandoFoco: Boolean,
    focoOcupado: () -> Boolean,
) {
    val ocupado = remember(claveEstado) { Snapshot.withoutReadObservation { focoOcupado() } }
    var claveAnterior by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(claveEstado) {
        val previa = claveAnterior
        claveAnterior = claveEstado
        val peticion = decidirPeticionFocoAlCambiarEstado(
            claveAnterior = previa,
            claveNueva = claveEstado,
            focoEnMenu = ocupado,
            restaurandoFoco = restaurandoFoco,
        )
        aplicarPeticionFoco(peticion, focoInicial)
    }
}

internal enum class PeticionFoco { NINGUNA, AL_INSTANTE, TRAS_UN_FOTOGRAMA }

/**
 * Decide si hay que llevar el foco al contenido cuando cambia el estado de la pantalla.
 *
 * Al pasar a «cargando» se pide al instante: desaparece el botón «Reintentar» con el foco puesto y,
 * si se espera, Compose lo manda al menú. Si el usuario estaba en el menú, el foco no se toca.
 */
internal fun decidirPeticionFocoAlCambiarEstado(
    claveAnterior: String?,
    claveNueva: String,
    focoEnMenu: Boolean,
    restaurandoFoco: Boolean = false,
): PeticionFoco = when {
    claveAnterior == null || claveAnterior == claveNueva -> PeticionFoco.NINGUNA
    focoEnMenu || restaurandoFoco -> PeticionFoco.NINGUNA
    claveNueva == "cargando" -> PeticionFoco.AL_INSTANTE
    else -> PeticionFoco.TRAS_UN_FOTOGRAMA
}

internal suspend fun aplicarPeticionFoco(peticion: PeticionFoco, foco: FocusRequester) {
    when (peticion) {
        PeticionFoco.NINGUNA -> return
        PeticionFoco.AL_INSTANTE -> {
            if (runCatching { foco.requestFocus() }.getOrDefault(false)) return
        }
        PeticionFoco.TRAS_UN_FOTOGRAMA -> Unit
    }
    withFrameNanos { }
    if (!runCatching { foco.requestFocus() }.getOrDefault(false)) {
        withFrameNanos { }
        runCatching { foco.requestFocus() }
    }
}
