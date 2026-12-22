package dev.purpura.tv.ui.canal

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.Clip
import dev.purpura.tv.datos.helix.Vod
import kotlin.math.floor

internal fun LazyGridScope.elementosVideosCanal(
    estadoVods: EstadoListaCanal<Vod>,
    focoEnMenu: Boolean,
    columnas: Int,
    focoContenidoPestana: FocusRequester,
    focoPestanaActiva: FocusRequester,
    estadoClaveTarjetaRetorno: MutableState<String?>,
    estadoSolicitudRetornoFoco: IntState,
    onEnfocarVod: (Int) -> Unit,
    onReintentarVods: () -> Unit,
    onVerVod: (Vod) -> Unit,
) {
    var claveTarjetaRetorno by estadoClaveTarjetaRetorno
    val solicitudRetornoFoco by estadoSolicitudRetornoFoco

    when (estadoVods) {
        EstadoListaCanal.Cargando -> {
            item(
                key = "vods_cargando",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "estado_lista",
            ) {
                EstadoCargandoPestana(descripcion = stringResource(R.string.canal_cargando))
            }
        }

        EstadoListaCanal.Vacio -> {
            item(
                key = "vods_vacio",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "estado_lista",
            ) {
                EstadoVacioPestana(mensaje = stringResource(R.string.canal_videos_vacio))
            }
        }

        is EstadoListaCanal.Error -> {
            item(
                key = "vods_error",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "estado_lista",
            ) {
                EstadoErrorPestana(
                    mensaje = estadoVods.mensaje,
                    focoReintentar = focoContenidoPestana,
                    focoPestanaActiva = focoPestanaActiva,
                    onReintentar = {
                        runCatching { focoPestanaActiva.requestFocus() }
                        onReintentarVods()
                    },
                )
            }
        }

        is EstadoListaCanal.Lista -> {
            itemsIndexed(
                items = estadoVods.elementos,
                key = { _, vod -> "vod_${vod.id}" },
                contentType = { _, _ -> "vod" },
            ) { indice, vod ->
                val claveItem = "vod_${vod.id}"
                val focoTarjeta = remember(vod.id, indice == 0, focoContenidoPestana) {
                    if (indice == 0) focoContenidoPestana else FocusRequester()
                }
                val debeRestaurarFoco =
                    solicitudRetornoFoco > 0 && claveTarjetaRetorno == claveItem && !focoEnMenu
                LaunchedEffect(solicitudRetornoFoco, debeRestaurarFoco) {
                    if (debeRestaurarFoco) {
                        withFrameNanos { }
                        if (runCatching { focoTarjeta.requestFocus() }.isFailure) {
                            withFrameNanos { }
                            runCatching { focoTarjeta.requestFocus() }
                        }
                        claveTarjetaRetorno = null
                    }
                }
                Box(
                    modifier = Modifier.onFocusChanged { estadoFoco ->
                        if (estadoFoco.hasFocus) {
                            onEnfocarVod(indice)
                        }
                    },
                ) {
                    TarjetaVod(
                        vod = vod,
                        onClick = {
                            claveTarjetaRetorno = claveItem
                            onVerVod(vod)
                        },
                        modifier = Modifier
                            .focusRequester(focoTarjeta)
                            .then(
                                if (indice < columnas) {
                                    Modifier.focusProperties {
                                        up = focoPestanaActiva
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    )
                }
            }

            if (estadoVods.cargandoMas) {
                item(
                    key = "vods_cargando_mas",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "cargando_mas",
                ) {
                    IndicadorCargandoMasCanal()
                }
            }

            val errorPaginacion = estadoVods.errorPaginacion
            if (errorPaginacion != null && !estadoVods.cargandoMas) {
                item(
                    key = "vods_error_paginacion",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "error_paginacion",
                ) {
                    ErrorPaginacionCanal(mensaje = errorPaginacion)
                }
            }
        }
    }
}

internal fun LazyGridScope.elementosClipsCanal(
    estadoClips: EstadoListaCanal<Clip>,
    focoEnMenu: Boolean,
    columnas: Int,
    focoContenidoPestana: FocusRequester,
    focoPestanaActiva: FocusRequester,
    estadoClaveTarjetaRetorno: MutableState<String?>,
    estadoSolicitudRetornoFoco: IntState,
    onEnfocarClip: (Int) -> Unit,
    onReintentarClips: () -> Unit,
    onVerClip: (Clip) -> Unit,
) {
    var claveTarjetaRetorno by estadoClaveTarjetaRetorno
    val solicitudRetornoFoco by estadoSolicitudRetornoFoco

    when (estadoClips) {
        EstadoListaCanal.Cargando -> {
            item(
                key = "clips_cargando",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "estado_lista",
            ) {
                EstadoCargandoPestana(descripcion = stringResource(R.string.canal_cargando))
            }
        }

        EstadoListaCanal.Vacio -> {
            item(
                key = "clips_vacio",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "estado_lista",
            ) {
                EstadoVacioPestana(mensaje = stringResource(R.string.canal_clips_vacio))
            }
        }

        is EstadoListaCanal.Error -> {
            item(
                key = "clips_error",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "estado_lista",
            ) {
                EstadoErrorPestana(
                    mensaje = estadoClips.mensaje,
                    focoReintentar = focoContenidoPestana,
                    focoPestanaActiva = focoPestanaActiva,
                    onReintentar = {
                        runCatching { focoPestanaActiva.requestFocus() }
                        onReintentarClips()
                    },
                )
            }
        }

        is EstadoListaCanal.Lista -> {
            itemsIndexed(
                items = estadoClips.elementos,
                key = { _, clip -> "clip_${clip.id}" },
                contentType = { _, _ -> "clip" },
            ) { indice, clip ->
                val claveItem = "clip_${clip.id}"
                val focoTarjeta = remember(clip.id, indice == 0, focoContenidoPestana) {
                    if (indice == 0) focoContenidoPestana else FocusRequester()
                }
                val debeRestaurarFoco =
                    solicitudRetornoFoco > 0 && claveTarjetaRetorno == claveItem && !focoEnMenu
                LaunchedEffect(solicitudRetornoFoco, debeRestaurarFoco) {
                    if (debeRestaurarFoco) {
                        withFrameNanos { }
                        if (runCatching { focoTarjeta.requestFocus() }.isFailure) {
                            withFrameNanos { }
                            runCatching { focoTarjeta.requestFocus() }
                        }
                        claveTarjetaRetorno = null
                    }
                }
                Box(
                    modifier = Modifier.onFocusChanged { estadoFoco ->
                        if (estadoFoco.hasFocus) {
                            onEnfocarClip(indice)
                        }
                    },
                ) {
                    TarjetaClip(
                        clip = clip,
                        onClick = {
                            claveTarjetaRetorno = claveItem
                            onVerClip(clip)
                        },
                        modifier = Modifier
                            .focusRequester(focoTarjeta)
                            .then(
                                if (indice < columnas) {
                                    Modifier.focusProperties {
                                        up = focoPestanaActiva
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    )
                }
            }

            if (estadoClips.cargandoMas) {
                item(
                    key = "clips_cargando_mas",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "cargando_mas",
                ) {
                    IndicadorCargandoMasCanal()
                }
            }

            val errorPaginacion = estadoClips.errorPaginacion
            if (errorPaginacion != null && !estadoClips.cargandoMas) {
                item(
                    key = "clips_error_paginacion",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "error_paginacion",
                ) {
                    ErrorPaginacionCanal(mensaje = errorPaginacion)
                }
            }
        }
    }
}

internal fun calcularColumnasVideos(
    anchoDisponibleDp: Float,
    anchoTarjetaDp: Float,
    separacionDp: Float,
): Int {
    if (anchoDisponibleDp <= 0f || anchoTarjetaDp <= 0f) return 1
    val paso = anchoTarjetaDp + separacionDp
    val calculadas = floor((anchoDisponibleDp + separacionDp) / paso).toInt()
    return calculadas.coerceIn(1, 5)
}
