package dev.purpura.tv.ui.canal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.PerfilCanal
import dev.purpura.tv.ui.comun.BarraPestanas
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.Pestana
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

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
    val pestanas = listOfNotNull(
        Pestana(PestanaCanal.Videos, stringResource(R.string.canal_pestana_videos), focoVideos),
        Pestana(PestanaCanal.Clips, stringResource(R.string.canal_pestana_clips), focoClips),
        Pestana(PestanaCanal.AcercaDe, stringResource(R.string.canal_pestana_acerca), focoAcerca),
        Pestana(PestanaCanal.Proximos, stringResource(R.string.proximos_pestana), focoProximos)
            .takeIf { mostrarProximos },
    )
    BarraPestanas(
        pestanas = pestanas,
        activa = pestanaActiva,
        onSeleccionar = onSeleccionarPestana,
        arriba = if (enVivo) focoVerDirecto else FocusRequester.Default,
        abajo = if (tieneContenidoEnfocable) focoContenido else FocusRequester.Cancel,
    )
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
