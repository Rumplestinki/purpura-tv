package dev.purpura.tv.ui.inicio

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import dev.purpura.tv.R
import dev.purpura.tv.datos.portada.FilaPortada
import dev.purpura.tv.datos.portada.MotivoFila
import dev.purpura.tv.ui.comun.CanalTarjeta
import dev.purpura.tv.ui.comun.FilaTarjetas
import dev.purpura.tv.ui.comun.TarjetaCategoria
import dev.purpura.tv.ui.comun.TarjetaClip
import dev.purpura.tv.ui.comun.TarjetaDirecto

/** Una fila de la portada; [conAyuda] explica debajo del título qué hace OK mantenido. */
@Composable
internal fun FilaDePortada(
    fila: FilaPortada,
    conAyuda: Boolean,
    estadoFoco: EstadoFocoInicio,
    focoPrimeraTarjeta: FocusRequester,
    acciones: AccionesInicio,
    onAntesDeAbrir: (id: String) -> Unit,
) {
    when (fila) {
        is FilaPortada.DeDirectos -> FilaConFoco(
            fila = fila,
            elementos = fila.directos,
            clave = { it.login },
            estadoFoco = estadoFoco,
            focoPrimeraTarjeta = focoPrimeraTarjeta,
            textoAyuda = if (conAyuda) stringResource(R.string.canal_ayuda_mantener_ok) else null,
            onMostrarTodo = (fila.motivo as? MotivoFila.DeCategoria)?.let { motivo ->
                { acciones.abrirCategoria(motivo.categoria) }
            },
        ) { directo, modificador ->
            TarjetaDirecto(
                directo = directo,
                onClick = {
                    onAntesDeAbrir(directo.login)
                    acciones.abrirDirecto(directo)
                },
                onMantenerOk = {
                    onAntesDeAbrir(directo.login)
                    acciones.abrirCanal(directo)
                },
                modifier = modificador,
            )
        }

        is FilaPortada.DeCategorias -> FilaConFoco(
            fila = fila,
            elementos = fila.categorias,
            clave = { it.id },
            estadoFoco = estadoFoco,
            focoPrimeraTarjeta = focoPrimeraTarjeta,
            onMostrarTodo = acciones.irAExplorar,
        ) { categoria, modificador ->
            TarjetaCategoria(
                categoria = categoria,
                onClick = {
                    onAntesDeAbrir(categoria.id)
                    acciones.abrirCategoria(categoria)
                },
                modifier = modificador,
            )
        }

        is FilaPortada.DeClips -> FilaConFoco(
            fila = fila,
            elementos = fila.clips,
            clave = { it.clip.id },
            estadoFoco = estadoFoco,
            focoPrimeraTarjeta = focoPrimeraTarjeta,
        ) { clip, modificador ->
            TarjetaClip(
                clip = clip.clip,
                onClick = {
                    onAntesDeAbrir(clip.clip.id)
                    acciones.abrirClip(clip)
                },
                modifier = modificador,
                canal = CanalTarjeta(clip.nombreCanal, clip.avatarUrl, clip.esPartner),
            )
        }
    }
}

@Composable
private fun <T> FilaConFoco(
    fila: FilaPortada,
    elementos: List<T>,
    clave: (T) -> String,
    estadoFoco: EstadoFocoInicio,
    focoPrimeraTarjeta: FocusRequester,
    textoAyuda: String? = null,
    onMostrarTodo: (() -> Unit)? = null,
    tarjeta: @Composable (elemento: T, modifier: Modifier) -> Unit,
) {
    val estadoFila = estadoFoco.estadoDe(fila.id)
    FilaTarjetas(
        titulo = tituloDe(fila.motivo),
        elementos = elementos,
        clave = clave,
        idFilaFoco = fila.id,
        ordenFilaFoco = estadoFoco.ordenDe(fila.id),
        focoPrimeraTarjeta = focoPrimeraTarjeta,
        textoAyuda = textoAyuda,
        listState = estadoFila.listState,
        focosTarjetas = estadoFila.focosTarjetas,
        ultimaClaveInicial = estadoFoco.ultimoIdPorFila[fila.id],
        onMostrarTodo = onMostrarTodo,
    ) { elemento, modificador ->
        tarjeta(elemento, modificador.vigilarFoco(estadoFoco, fila.id, clave(elemento)))
    }
}
