package dev.purpura.tv.ui.ajustes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.actualizacion.EstadoActualizacion
import dev.purpura.tv.datos.actualizacion.MotivoFallo
import dev.purpura.tv.datos.actualizacion.NovedadesTexto
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Acciones de la sección; se agrupan para no engordar `ContenidoAjustes`. */
data class AccionesAcercaDe(
    val onBuscar: () -> Unit = {},
    val onCambiarAvisar: (Boolean) -> Unit = {},
    val onActualizar: () -> Unit = {},
)

/** Foco de la sección, creado una vez en `ContenidoAjustes`. */
class FocosAcercaDe(
    val boton: FocusRequester = FocusRequester(),
    val actualizar: FocusRequester = FocusRequester(),
    val interruptor: FocusRequester = FocusRequester(),
)

/** Lleva el foco al botón al pulsar «abajo» dentro de la sección anterior (que no conoce a esta). */
internal fun Modifier.abajoVaA(destino: FocusRequester): Modifier = onPreviewKeyEvent { evento ->
    val esAbajo = evento.key == Key.DirectionDown && evento.type == KeyEventType.KeyDown
    esAbajo && runCatching { destino.requestFocus() }.getOrDefault(false)
}

@Composable
internal fun SeccionAcercaDe(
    estado: EstadoAcercaDe,
    acciones: AccionesAcercaDe,
    focos: FocosAcercaDe,
    focoArriba: FocusRequester,
    onFocoBoton: () -> Unit,
    onFocoActualizar: () -> Unit,
    onFocoInterruptor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val alcance = rememberCoroutineScope()
    val traerAVista: () -> Unit = { alcance.launch { bringIntoViewRequester.bringIntoView() } }
    val disponible = estado.busqueda as? BusquedaActualizacion.Disponible

    Column(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester),
    ) {
        Text(
            text = stringResource(R.string.acerca_de_seccion),
            style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(dimensiones.espaciadoSecciones))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = SurfaceDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ),
        ) {
            Column(
                modifier = Modifier.padding(dimensiones.paddingPanel),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.acerca_de_version, estado.versionInstalada),
                    style = MaterialTheme.typography.titleMedium.escalar(dimensiones.escalaTitulos),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.acerca_de_aviso_legal),
                    style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BotonBuscar(
                    buscando = estado.busqueda == BusquedaActualizacion.Buscando,
                    onClick = acciones.onBuscar,
                    foco = focos.boton,
                    focoArriba = focoArriba,
                    focoAbajo = if (disponible != null) focos.actualizar else focos.interruptor,
                    onEnfocado = {
                        onFocoBoton()
                        traerAVista()
                    },
                )
                ResultadoBusqueda(estado.busqueda)
                if (disponible != null) {
                    BloqueActualizar(
                        version = disponible.version,
                        instalacion = estado.instalacion,
                        onClick = acciones.onActualizar,
                        foco = focos.actualizar,
                        focoArriba = focos.boton,
                        focoAbajo = focos.interruptor,
                        onEnfocado = {
                            onFocoActualizar()
                            traerAVista()
                        },
                    )
                }
                FilaInterruptor(
                    titulo = stringResource(R.string.acerca_de_avisar_titulo),
                    descripcion = stringResource(R.string.acerca_de_avisar_descripcion),
                    activado = estado.avisar,
                    focoInterruptor = focos.interruptor,
                    focoArriba = if (disponible != null) focos.actualizar else focos.boton,
                    focoAbajo = FocusRequester.Cancel,
                    onAlternar = { acciones.onCambiarAvisar(!estado.avisar) },
                    onEnfocado = {
                        onFocoInterruptor()
                        traerAVista()
                    },
                )
            }
        }
    }
}

/** El botón es siempre el mismo nodo (no se desactiva al buscar) para no perder el foco. */
@Composable
private fun BotonBuscar(
    buscando: Boolean,
    onClick: () -> Unit,
    foco: FocusRequester,
    focoArriba: FocusRequester,
    focoAbajo: FocusRequester,
    onEnfocado: () -> Unit,
) {
    Button(
        onClick = { if (!buscando) onClick() },
        modifier = Modifier
            .focusRequester(foco)
            .onFocusChanged { if (it.hasFocus) onEnfocado() }
            .focusProperties {
                up = focoArriba
                down = focoAbajo
            },
        colors = ButtonDefaults.colors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            focusedContainerColor = MaterialTheme.colorScheme.secondary,
            focusedContentColor = MaterialTheme.colorScheme.onSecondary,
        ),
        scale = ButtonDefaults.scale(focusedScale = 1.06f),
        border = ButtonDefaults.border(
            focusedBorder = Border(border = BorderStroke(2.dp, MaterialTheme.colorScheme.border)),
        ),
    ) {
        Text(
            text = stringResource(if (buscando) R.string.acerca_de_buscando else R.string.acerca_de_buscar),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun ResultadoBusqueda(busqueda: BusquedaActualizacion) {
    val dimensiones = LocalDimensionesPantalla.current
    val mensaje = when (busqueda) {
        BusquedaActualizacion.Inactiva, BusquedaActualizacion.Buscando -> null
        BusquedaActualizacion.AlDia -> stringResource(R.string.acerca_de_al_dia)
        is BusquedaActualizacion.Disponible -> stringResource(R.string.acerca_de_disponible, busqueda.version)
        BusquedaActualizacion.SinPublicar -> stringResource(R.string.acerca_de_sin_publicar)
        BusquedaActualizacion.Error -> stringResource(R.string.acerca_de_error)
    } ?: return

    Column(
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = mensaje,
            style = MaterialTheme.typography.bodyLarge.escalar(dimensiones.escalaTitulos),
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (busqueda is BusquedaActualizacion.Disponible && busqueda.novedades.isNotEmpty()) {
            Text(
                text = busqueda.novedades,
                style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = NovedadesTexto.MAX_LINEAS,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Botón de actualizar y su estado; recoge el flujo aquí para que el progreso no recomponga Ajustes. */
@Composable
private fun BloqueActualizar(
    version: String,
    instalacion: StateFlow<EstadoActualizacion>,
    onClick: () -> Unit,
    foco: FocusRequester,
    focoArriba: FocusRequester,
    focoAbajo: FocusRequester,
    onEnfocado: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val actual by instalacion.collectAsState()
    val ocupado = actual.ocupado
    val etiqueta = when (val e = actual) {
        is EstadoActualizacion.Descargando -> stringResource(R.string.acerca_de_descargando, e.porcentaje)
        EstadoActualizacion.Comprobando -> stringResource(R.string.acerca_de_comprobando)
        EstadoActualizacion.Instalando -> stringResource(R.string.acerca_de_instalando)
        else -> stringResource(R.string.acerca_de_actualizar, version)
    }
    val mensaje = when (val e = actual) {
        is EstadoActualizacion.NecesitaPermiso ->
            stringResource(if (e.mostrarRuta) R.string.acerca_de_permiso_ruta else R.string.acerca_de_permiso)
        is EstadoActualizacion.Fallo -> stringResource(textoFallo(e.motivo))
        else -> null
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Siempre el mismo nodo: no se desactiva al trabajar, para no perder el foco.
        Button(
            onClick = { if (!ocupado) onClick() },
            modifier = Modifier
                .focusRequester(foco)
                .onFocusChanged { if (it.hasFocus) onEnfocado() }
                .focusProperties {
                    up = focoArriba
                    down = focoAbajo
                },
            colors = ButtonDefaults.colors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                focusedContainerColor = MaterialTheme.colorScheme.secondary,
                focusedContentColor = MaterialTheme.colorScheme.onSecondary,
            ),
            scale = ButtonDefaults.scale(focusedScale = 1.06f),
            border = ButtonDefaults.border(
                focusedBorder = Border(border = BorderStroke(2.dp, MaterialTheme.colorScheme.border)),
            ),
        ) {
            Text(text = etiqueta, style = MaterialTheme.typography.labelLarge)
        }
        Text(
            text = stringResource(R.string.acerca_de_aviso_cierre),
            style = MaterialTheme.typography.bodyMedium.escalar(dimensiones.escalaTitulos),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (mensaje != null) {
            Text(
                text = mensaje,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyLarge.escalar(dimensiones.escalaTitulos),
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

internal fun textoFallo(motivo: MotivoFallo): Int = when (motivo) {
    MotivoFallo.SinConexion -> R.string.acerca_de_fallo_conexion
    MotivoFallo.Danado -> R.string.acerca_de_fallo_danado
    MotivoFallo.SinEspacio -> R.string.acerca_de_fallo_espacio
    MotivoFallo.Cancelada -> R.string.acerca_de_fallo_cancelada
    MotivoFallo.FirmaDistinta -> R.string.acerca_de_fallo_firma
    MotivoFallo.Otro -> R.string.acerca_de_fallo_otro
}
