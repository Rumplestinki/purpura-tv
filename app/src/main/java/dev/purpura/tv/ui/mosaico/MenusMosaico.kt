package dev.purpura.tv.ui.mosaico

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.purpura.tv.R
import dev.purpura.tv.player.mosaico.CalidadPrincipal
import dev.purpura.tv.player.mosaico.CalidadSecundario
import dev.purpura.tv.player.mosaico.PosicionSecundarios

@Composable
internal fun etiquetaPosicionSecundarios(posicion: PosicionSecundarios): String = when (posicion) {
    PosicionSecundarios.Derecha -> stringResource(R.string.mosaico_posicion_derecha)
    PosicionSecundarios.Abajo -> stringResource(R.string.mosaico_posicion_abajo)
    PosicionSecundarios.Izquierda -> stringResource(R.string.mosaico_posicion_izquierda)
    PosicionSecundarios.Arriba -> stringResource(R.string.mosaico_posicion_arriba)
}

@Composable
internal fun etiquetaCalidadSecundario(calidad: CalidadSecundario): String = when (calidad) {
    CalidadSecundario.AUTO -> stringResource(R.string.mosaico_calidad_auto)
    CalidadSecundario.P360 -> stringResource(R.string.mosaico_calidad_360p)
    CalidadSecundario.P480 -> stringResource(R.string.mosaico_calidad_480p)
    CalidadSecundario.P720 -> stringResource(R.string.mosaico_calidad_720p)
}

@Composable
internal fun etiquetaCalidadPrincipal(calidad: CalidadPrincipal): String = when (calidad) {
    CalidadPrincipal.AUTO -> stringResource(R.string.mosaico_calidad_auto)
    CalidadPrincipal.P1080 -> stringResource(R.string.mosaico_calidad_1080p)
    CalidadPrincipal.P720 -> stringResource(R.string.mosaico_calidad_720p)
    CalidadPrincipal.P480 -> stringResource(R.string.mosaico_calidad_480p)
    CalidadPrincipal.P360 -> stringResource(R.string.mosaico_calidad_360p)
}
