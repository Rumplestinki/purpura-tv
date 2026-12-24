package dev.purpura.tv.ui.explorar

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.purpura.tv.R
import dev.purpura.tv.datos.catalogo.IdiomaDirecto
import dev.purpura.tv.datos.catalogo.OrdenDirectos
import dev.purpura.tv.ui.comun.formatearEspectadores
import dev.purpura.tv.ui.comun.formatearEspectadoresCompleto

@StringRes
internal fun textoAcceso(acceso: AccesoExplorar): Int = when (acceso) {
    AccesoExplorar.IRL -> R.string.explorar_acceso_irl
    AccesoExplorar.MUSICA -> R.string.explorar_acceso_musica
    AccesoExplorar.CREATIVE -> R.string.explorar_acceso_creative
    AccesoExplorar.ESPORTS -> R.string.explorar_acceso_esports
}

@DrawableRes
internal fun iconoAcceso(acceso: AccesoExplorar): Int = when (acceso) {
    AccesoExplorar.IRL -> R.drawable.ic_acceso_irl
    AccesoExplorar.MUSICA -> R.drawable.ic_acceso_musica
    AccesoExplorar.CREATIVE -> R.drawable.ic_acceso_creative
    AccesoExplorar.ESPORTS -> R.drawable.ic_acceso_esports
}

@StringRes
internal fun textoPestana(pestana: PestanaExplorar): Int = when (pestana) {
    PestanaExplorar.CATEGORIAS -> R.string.explorar_pestana_categorias
    PestanaExplorar.CANALES -> R.string.explorar_pestana_canales
}

@StringRes
internal fun textoOrden(orden: OrdenCategorias): Int = when (orden) {
    OrdenCategorias.MAS_ESPECTADORES -> R.string.explorar_orden_mas_espectadores
    OrdenCategorias.RECOMENDADO -> R.string.explorar_orden_recomendado
}

@StringRes
internal fun textoOrden(orden: OrdenDirectos): Int = when (orden) {
    OrdenDirectos.MAS_ESPECTADORES -> R.string.explorar_orden_mas_espectadores
    OrdenDirectos.MENOS_ESPECTADORES -> R.string.explorar_orden_menos_espectadores
    OrdenDirectos.RECIENTES -> R.string.explorar_orden_recientes
}

@StringRes
internal fun textoIdioma(idioma: IdiomaDirecto?): Int = when (idioma) {
    null -> R.string.explorar_idioma_todos
    IdiomaDirecto.ESPANOL -> R.string.explorar_idioma_espanol
    IdiomaDirecto.INGLES -> R.string.explorar_idioma_ingles
    IdiomaDirecto.PORTUGUES -> R.string.explorar_idioma_portugues
    IdiomaDirecto.FRANCES -> R.string.explorar_idioma_frances
    IdiomaDirecto.ALEMAN -> R.string.explorar_idioma_aleman
    IdiomaDirecto.ITALIANO -> R.string.explorar_idioma_italiano
    IdiomaDirecto.CATALAN -> R.string.explorar_idioma_catalan
    IdiomaDirecto.JAPONES -> R.string.explorar_idioma_japones
    IdiomaDirecto.COREANO -> R.string.explorar_idioma_coreano
    IdiomaDirecto.CHINO -> R.string.explorar_idioma_chino
    IdiomaDirecto.RUSO -> R.string.explorar_idioma_ruso
    IdiomaDirecto.POLACO -> R.string.explorar_idioma_polaco
    IdiomaDirecto.TURCO -> R.string.explorar_idioma_turco
    IdiomaDirecto.ARABE -> R.string.explorar_idioma_arabe
}

/** El botón dice lo elegido. */
@Composable
internal fun textoBoton(
    boton: BotonFiltro,
    categorias: EleccionCategorias,
    canales: EleccionCanales,
): String = when (boton) {
    BotonFiltro.ETIQUETAS -> when (val resumen = resumirEtiquetas(categorias.etiquetas)) {
        ResumenEtiquetas.Ninguna -> stringResource(R.string.explorar_filtro_etiquetas)
        is ResumenEtiquetas.Nombres -> stringResource(R.string.explorar_filtro_etiquetas_elegidas, resumen.texto)
        is ResumenEtiquetas.YMas ->
            stringResource(R.string.explorar_filtro_etiquetas_y_mas, resumen.primera, resumen.otras)
    }

    BotonFiltro.ORDEN_CATEGORIAS ->
        stringResource(R.string.explorar_filtro_orden_elegido, stringResource(textoOrden(categorias.orden)))

    BotonFiltro.IDIOMA ->
        stringResource(R.string.explorar_filtro_idioma_elegido, stringResource(textoIdioma(canales.idioma)))

    BotonFiltro.ETIQUETA -> stringResource(
        R.string.explorar_filtro_etiqueta_elegida,
        canales.etiqueta ?: stringResource(R.string.explorar_panel_cualquier_etiqueta),
    )

    BotonFiltro.ORDEN_CANALES ->
        stringResource(R.string.explorar_filtro_orden_elegido, stringResource(textoOrden(canales.orden)))

    BotonFiltro.QUITAR -> stringResource(R.string.explorar_filtro_quitar)
}

/** Vacío si no se sabe cuántos hay (la categoría viene de la API oficial). */
@Composable
internal fun textoEspectadores(espectadores: Int?): String =
    textoEspectadores(espectadores, ::formatearEspectadoresCompleto)

/** «66,6 mil espectadores»: la cifra entera no cabe bajo una carátula. */
@Composable
internal fun textoEspectadoresCorto(espectadores: Int?): String =
    textoEspectadores(espectadores, ::formatearEspectadores)

@Composable
private fun textoEspectadores(espectadores: Int?, formatear: (Int) -> String): String =
    if (espectadores == null) {
        ""
    } else {
        pluralStringResource(
            R.plurals.explorar_espectadores,
            espectadores,
            formatear(espectadores),
        )
    }
