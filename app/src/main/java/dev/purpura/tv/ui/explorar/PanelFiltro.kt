package dev.purpura.tv.ui.explorar

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.catalogo.EtiquetaCatalogo
import dev.purpura.tv.datos.catalogo.IdiomaDirecto
import dev.purpura.tv.datos.catalogo.OrdenDirectos
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSobreAcento

private const val CLAVE_SIN_ELEGIR = ""

/** Las que se pueden marcar: todas las de Twitch y, por si no han llegado, las ya elegidas. */
internal fun opcionesEtiquetas(
    elegidas: List<EtiquetaCatalogo>,
    disponibles: List<EtiquetaCatalogo>,
): List<EtiquetaCatalogo> {
    val ids = disponibles.mapTo(HashSet()) { it.id }
    return elegidas.filterNot { it.id in ids } + disponibles
}

/**
 * El panel del [boton] pulsado. [onCerrar] va siempre antes que el cambio, para que el foco vuelva a
 * su botón; si se elige lo mismo que había, quien recibe el cambio no recarga nada.
 */
@Composable
internal fun PanelFiltro(
    boton: BotonFiltro,
    categorias: EleccionCategorias,
    canales: EleccionCanales,
    etiquetas: List<EtiquetaCatalogo>?,
    directos: List<Directo>,
    onCategorias: (EleccionCategorias) -> Unit,
    onCanales: (EleccionCanales) -> Unit,
    onCerrar: () -> Unit,
) {
    fun elegirCanales(eleccion: EleccionCanales) {
        onCerrar()
        onCanales(eleccion)
    }

    when (boton) {
        BotonFiltro.ETIQUETAS -> PanelEtiquetas(
            elegidas = categorias.etiquetas,
            etiquetas = etiquetas,
            onAplicar = {
                onCerrar()
                onCategorias(categorias.copy(etiquetas = it))
            },
        )

        BotonFiltro.ORDEN_CATEGORIAS -> PanelOpciones(
            titulo = stringResource(R.string.explorar_filtro_orden),
            opciones = OrdenCategorias.entries.map {
                OpcionPanel(it.name, stringResource(textoOrden(it)), elegida = it == categorias.orden)
            },
            onElegir = {
                onCerrar()
                onCategorias(categorias.copy(orden = OrdenCategorias.valueOf(it.clave)))
            },
            onAtras = onCerrar,
        )

        BotonFiltro.IDIOMA -> PanelOpciones(
            titulo = stringResource(R.string.explorar_filtro_idioma),
            opciones = (listOf<IdiomaDirecto?>(null) + IdiomaDirecto.entries).map {
                OpcionPanel(it?.name ?: CLAVE_SIN_ELEGIR, stringResource(textoIdioma(it)), it == canales.idioma)
            },
            onElegir = { opcion ->
                val idioma = IdiomaDirecto.entries.firstOrNull { it.name == opcion.clave }
                elegirCanales(canales.copy(idioma = idioma))
            },
            onAtras = onCerrar,
        )

        BotonFiltro.ETIQUETA -> {
            val sugeridas = remember(directos, canales.etiqueta) {
                opcionesEtiquetaCanal(canales.etiqueta, etiquetasMasRepetidas(directos))
            }
            val cualquiera = OpcionPanel(
                clave = CLAVE_SIN_ELEGIR,
                texto = stringResource(R.string.explorar_panel_cualquier_etiqueta),
                elegida = canales.etiqueta == null,
            )
            PanelOpciones(
                titulo = stringResource(R.string.explorar_filtro_etiqueta),
                opciones = listOf(cualquiera) + sugeridas.map {
                    OpcionPanel(it, it, elegida = it.equals(canales.etiqueta, ignoreCase = true))
                },
                onElegir = {
                    // La ya elegida no cambia aunque la lista la escriba con otras mayúsculas.
                    val etiqueta = if (it.elegida) canales.etiqueta else it.clave.ifEmpty { null }
                    elegirCanales(canales.copy(etiqueta = etiqueta))
                },
                onAtras = onCerrar,
                encabezado = { foco ->
                    CampoEtiqueta(foco, onConfirmar = { elegirCanales(canales.copy(etiqueta = it)) })
                },
            )
        }

        BotonFiltro.ORDEN_CANALES -> PanelOpciones(
            titulo = stringResource(R.string.explorar_filtro_orden),
            opciones = OrdenDirectos.entries.map {
                OpcionPanel(it.name, stringResource(textoOrden(it)), elegida = it == canales.orden)
            },
            onElegir = { elegirCanales(canales.copy(orden = OrdenDirectos.valueOf(it.clave))) },
            onAtras = onCerrar,
        )

        BotonFiltro.QUITAR -> Unit
    }
}

/** OK marca y desmarca; se aplica al cerrar, con «Listo» o con Atrás. */
@Composable
private fun PanelEtiquetas(
    elegidas: List<EtiquetaCatalogo>,
    etiquetas: List<EtiquetaCatalogo>?,
    onAplicar: (List<EtiquetaCatalogo>) -> Unit,
) {
    var marcadas by remember { mutableStateOf(elegidas.mapTo(LinkedHashSet()) { it.id }.toSet()) }
    val opciones = remember(elegidas, etiquetas) { opcionesEtiquetas(elegidas, etiquetas.orEmpty()) }
    val aplicar = { onAplicar(opciones.filter { it.id in marcadas }) }

    PanelOpciones(
        titulo = stringResource(R.string.explorar_filtro_etiquetas),
        opciones = opciones.map { OpcionPanel(it.id, it.nombre, elegida = it.id in marcadas) },
        onElegir = { marcadas = if (it.clave in marcadas) marcadas - it.clave else marcadas + it.clave },
        onAtras = aplicar,
        multiple = true,
        aviso = when {
            etiquetas == null -> stringResource(R.string.explorar_panel_cargando)
            etiquetas.isEmpty() -> stringResource(R.string.explorar_panel_sin_etiquetas)
            else -> null
        },
        encabezado = { foco ->
            Button(
                onClick = aplicar,
                modifier = Modifier.fillMaxWidth().focusRequester(foco),
                colors = ButtonDefaults.colors(
                    containerColor = SuperficieOscura,
                    contentColor = TextoClaro,
                    focusedContainerColor = AcentoPurpura,
                    focusedContentColor = TextoSobreAcento,
                ),
                scale = ButtonDefaults.scale(focusedScale = 1f),
            ) {
                Text(text = stringResource(R.string.explorar_panel_listo))
            }
        },
    )
}
