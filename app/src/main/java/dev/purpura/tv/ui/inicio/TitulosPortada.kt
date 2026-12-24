package dev.purpura.tv.ui.inicio

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import dev.purpura.tv.R
import dev.purpura.tv.datos.portada.MotivoFila
import dev.purpura.tv.datos.portada.TemaPortada
import dev.purpura.tv.ui.comun.TituloFila

/** Los textos de título marcan entre corchetes lo que va en morado; `%1$s` es [nombre]. */
internal data class TextoTituloFila(@param:StringRes val plantilla: Int, val nombre: String = "")

private const val HUECO_NOMBRE = "%1\$s"

/** Los mismos países que tienen etiquetas en la portada. */
private val TITULO_POR_PAIS: Map<String, Int> = mapOf(
    "AR" to R.string.inicio_fila_pais_ar,
    "BO" to R.string.inicio_fila_pais_bo,
    "CL" to R.string.inicio_fila_pais_cl,
    "CO" to R.string.inicio_fila_pais_co,
    "CR" to R.string.inicio_fila_pais_cr,
    "CU" to R.string.inicio_fila_pais_cu,
    "DO" to R.string.inicio_fila_pais_do,
    "EC" to R.string.inicio_fila_pais_ec,
    "ES" to R.string.inicio_fila_pais_es,
    "GQ" to R.string.inicio_fila_pais_gq,
    "GT" to R.string.inicio_fila_pais_gt,
    "HN" to R.string.inicio_fila_pais_hn,
    "MX" to R.string.inicio_fila_pais_mx,
    "NI" to R.string.inicio_fila_pais_ni,
    "PA" to R.string.inicio_fila_pais_pa,
    "PE" to R.string.inicio_fila_pais_pe,
    "PR" to R.string.inicio_fila_pais_pr,
    "PY" to R.string.inicio_fila_pais_py,
    "SV" to R.string.inicio_fila_pais_sv,
    "UY" to R.string.inicio_fila_pais_uy,
    "VE" to R.string.inicio_fila_pais_ve,
)

internal fun textoTituloDe(motivo: MotivoFila): TextoTituloFila = when (motivo) {
    MotivoFila.PodrianGustarte -> TextoTituloFila(R.string.inicio_fila_podrian_gustarte)
    is MotivoFila.DeTuPais ->
        TextoTituloFila(TITULO_POR_PAIS[motivo.codigoPais] ?: R.string.inicio_fila_en_tu_idioma)
    is MotivoFila.EnTuIdioma -> TextoTituloFila(R.string.inicio_fila_en_tu_idioma)
    MotivoFila.CategoriasParaTi -> TextoTituloFila(R.string.inicio_fila_categorias)
    MotivoFila.Drops -> TextoTituloFila(R.string.inicio_fila_drops)
    is MotivoFila.DeCategoria ->
        TextoTituloFila(R.string.inicio_fila_de_categoria, motivo.categoria.nombre)
    is MotivoFila.DeTema -> TextoTituloFila(
        when (motivo.tema) {
            TemaPortada.CHARLA_E_IRL -> R.string.inicio_fila_tema_charla
            TemaPortada.SHOOTERS_EN_EQUIPO -> R.string.inicio_fila_tema_shooters
            TemaPortada.INDIE -> R.string.inicio_fila_tema_indie
            TemaPortada.MOVIL -> R.string.inicio_fila_tema_movil
            TemaPortada.MESA_Y_CARTAS -> R.string.inicio_fila_tema_mesa
        },
    )
    MotivoFila.EnTendencia -> TextoTituloFila(R.string.inicio_fila_tendencia)
    MotivoFila.ClipsPopulares -> TextoTituloFila(R.string.inicio_fila_clips)
}

/** «Canales de [%1$s]» → «Canales de» + el nombre en morado. El nombre puede llevar corchetes. */
internal fun partirTitulo(plantilla: String, nombre: String): TituloFila {
    val abre = plantilla.indexOf('[')
    val cierra = plantilla.indexOf(']', startIndex = abre + 1)
    fun String.conNombre() = replace(HUECO_NOMBRE, nombre)
    if (abre < 0 || cierra < 0) return TituloFila(plantilla.conNombre())
    return TituloFila(
        antes = plantilla.substring(0, abre).trim().conNombre(),
        resaltado = plantilla.substring(abre + 1, cierra).trim().conNombre(),
        despues = plantilla.substring(cierra + 1).trim().conNombre(),
    )
}

@Composable
internal fun tituloDe(motivo: MotivoFila): TituloFila {
    val texto = textoTituloDe(motivo)
    val plantilla = stringResource(texto.plantilla)
    return remember(plantilla, texto) { partirTitulo(plantilla, texto.nombre) }
}
