package dev.purpura.tv.ui.canal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.PerfilCanal
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario
import dev.purpura.tv.ui.theme.TextoSobreAcento

private val FondoPestanaReposo = Color(0xFF16161F)

/** «Próximos» solo existe con directos por venir; si deja de haberlos, se vuelve a Videos. */
internal fun pestanaVisible(activa: PestanaCanal, mostrarProximos: Boolean): PestanaCanal =
    if (activa == PestanaCanal.Proximos && !mostrarProximos) PestanaCanal.Videos else activa

@Composable
internal fun BarraPestanasCanal(
    pestanaActiva: PestanaCanal,
    enVivo: Boolean,
    mostrarProximos: Boolean,
    focoVerDirecto: FocusRequester,
    focoVideos: FocusRequester,
    focoClips: FocusRequester,
    focoAcerca: FocusRequester,
    focoProximos: FocusRequester,
    focoContenido: FocusRequester,
    tieneContenidoEnfocable: Boolean,
    onSeleccionarPestana: (PestanaCanal) -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val formaPestana = RoundedCornerShape(20.dp)
    val pestanas = listOfNotNull(
        Triple(PestanaCanal.Videos, R.string.canal_pestana_videos, focoVideos),
        Triple(PestanaCanal.Clips, R.string.canal_pestana_clips, focoClips),
        Triple(PestanaCanal.AcercaDe, R.string.canal_pestana_acerca, focoAcerca),
        Triple(PestanaCanal.Proximos, R.string.proximos_pestana, focoProximos).takeIf { mostrarProximos },
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        pestanas.forEachIndexed { indice, (pestana, tituloRes, focoPestana) ->
            val seleccionada = pestana == pestanaActiva
            Box(
                modifier = Modifier.onFocusChanged { estadoFoco ->
                    if (estadoFoco.hasFocus) {
                        onSeleccionarPestana(pestana)
                    }
                },
            ) {
                Surface(
                    selected = seleccionada,
                    onClick = { onSeleccionarPestana(pestana) },
                    modifier = Modifier
                        .focusRequester(focoPestana)
                        .focusProperties {
                            if (enVivo) {
                                up = focoVerDirecto
                            }
                            down = if (tieneContenidoEnfocable) {
                                focoContenido
                            } else {
                                FocusRequester.Cancel
                            }
                            if (indice > 0) {
                                left = pestanas[indice - 1].third
                            }
                            if (indice < pestanas.lastIndex) {
                                right = pestanas[indice + 1].third
                            }
                        },
                    shape = SelectableSurfaceDefaults.shape(shape = formaPestana),
                    colors = SelectableSurfaceDefaults.colors(
                        containerColor = FondoPestanaReposo,
                        contentColor = TextoSecundario,
                        selectedContainerColor = AcentoTenue,
                        selectedContentColor = TextoClaro,
                        focusedContainerColor = AcentoPurpura,
                        focusedContentColor = TextoSobreAcento,
                        focusedSelectedContainerColor = AcentoPurpura,
                        focusedSelectedContentColor = TextoSobreAcento,
                    ),
                    scale = SelectableSurfaceDefaults.scale(focusedScale = 1.05f),
                    border = SelectableSurfaceDefaults.border(
                        selectedBorder = Border(
                            border = BorderStroke(1.5.dp, AcentoPurpuraClaro),
                            shape = formaPestana,
                        ),
                        focusedBorder = Border(
                            border = BorderStroke(2.dp, Color.White),
                            shape = formaPestana,
                        ),
                        focusedSelectedBorder = Border(
                            border = BorderStroke(2.dp, Color.White),
                            shape = formaPestana,
                        ),
                    ),
                ) {
                    Text(
                        text = stringResource(tituloRes),
                        fontSize = (15f * dimensiones.escalaTitulos).sp,
                        lineHeight = (20f * dimensiones.escalaTitulos).sp,
                        fontWeight = if (seleccionada) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun PanelAcercaDeCanal(
    perfil: PerfilCanal,
    focoPanel: FocusRequester,
    focoPestanaActiva: FocusRequester,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val formaPanel = RoundedCornerShape(14.dp)
    val descripcion = perfil.descripcion.ifBlank { stringResource(R.string.canal_sin_descripcion) }
    val fechaCreacion = remember(perfil.creadoEn) { formatearFechaLargaCanal(perfil.creadoEn) }

    Surface(
        onClick = {},
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focoPanel)
            .focusProperties {
                up = focoPestanaActiva
            },
        shape = ClickableSurfaceDefaults.shape(shape = formaPanel),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = SuperficieOscura,
            contentColor = TextoClaro,
            focusedContainerColor = SuperficieOscura,
            focusedContentColor = TextoClaro,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, AcentoPurpura),
                shape = formaPanel,
            ),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(dimensiones.paddingPanel),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.canal_acerca_titulo, perfil.nombreVisible),
                style = MaterialTheme.typography.titleLarge.escalar(dimensiones.escalaTitulos),
                color = TextoClaro,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = descripcion,
                color = TextoClaro,
                fontSize = (16f * dimensiones.escalaTitulos).sp,
                lineHeight = (24f * dimensiones.escalaTitulos).sp,
            )
            if (fechaCreacion.isNotBlank()) {
                Text(
                    text = stringResource(R.string.canal_creado_el, fechaCreacion),
                    color = TextoSecundario,
                    fontSize = (15f * dimensiones.escalaTitulos).sp,
                    lineHeight = (20f * dimensiones.escalaTitulos).sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}
