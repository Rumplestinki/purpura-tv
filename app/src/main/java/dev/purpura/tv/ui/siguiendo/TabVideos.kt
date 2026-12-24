package dev.purpura.tv.ui.siguiendo

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import dev.purpura.tv.R
import dev.purpura.tv.datos.seguidos.EstadoSeguidos
import dev.purpura.tv.datos.seguidos.VideoSeguido
import dev.purpura.tv.ui.comun.CanalTarjeta
import dev.purpura.tv.ui.comun.EsqueletoTarjetaVideo
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.TarjetaVod
import dev.purpura.tv.ui.comun.pulsacionOk

internal const val ID_REJILLA_VIDEOS = "siguiendo_rejilla_videos"

/** Videos: los más recientes de tus canales; al llegar abajo, carga más. */
@Composable
internal fun TabVideos(
    estado: EstadoSeguidos<VideoSeguido>,
    memoria: MemoriaFoco,
    estadoRejilla: LazyGridState,
    focoInicial: FocusRequester,
    acciones: AccionesSiguiendo,
) {
    ContenidoDeLista(
        estado = estado,
        textoVacio = stringResource(R.string.siguiendo_vacio_videos),
        focoInicial = focoInicial,
        onReintentar = { acciones.onReintentar(PestanaSiguiendo.VIDEOS) },
        onIrAAjustes = acciones.onIrAAjustes,
        esqueleto = { EsqueletoFilas { EsqueletoTarjetaVideo(conCanal = true) } },
    ) { lista ->
        RejillaSiguiendo(
            elementos = lista.elementos,
            clave = { it.video.vod.id },
            idFila = ID_REJILLA_VIDEOS,
            memoria = memoria,
            focoInicial = focoInicial,
            estado = estadoRejilla,
            anchoTarjeta = LocalDimensionesPantalla.current.anchoTarjeta,
            hayMas = lista.hayMas,
            cargandoMas = lista.cargandoMas,
            onCargarMas = acciones.onCargarMasVideos,
        ) { video, modificador ->
            TarjetaDeVideoSeguido(video, acciones, modificador)
        }
    }
}

/** OK abre el video; OK mantenido, la página de su canal. */
@Composable
internal fun TarjetaDeVideoSeguido(video: VideoSeguido, acciones: AccionesSiguiendo, modifier: Modifier) {
    val etiquetaPaginaCanal = stringResource(R.string.canal_accion_ver_pagina)
    val mantener = acciones.onMantenerVideo
    val abrir = { acciones.onAbrirVideo(video) }
    TarjetaVod(
        vod = video.video.vod,
        onClick = abrir,
        modifier = if (mantener != null) {
            modifier.pulsacionOk(
                onCorta = abrir,
                onLarga = { mantener(video) },
                etiquetaLarga = etiquetaPaginaCanal,
            )
        } else {
            modifier
        },
        canal = CanalTarjeta(
            nombre = video.video.nombreCanal,
            avatarUrl = video.avatarUrl,
            esPartner = video.esPartner,
        ),
    )
}
