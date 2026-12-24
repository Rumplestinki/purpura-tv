package dev.purpura.tv.ui.navegacion

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.ui.ajustes.PantallaAjustes

@Composable
internal fun SeccionAjustes(accesos: AccesosSeccion) {
    val app = LocalContext.current.applicationContext as PurpuraApp
    PantallaAjustes(
        gestorSesion = app.gestorSesion,
        focoInicial = accesos.focoInicial,
        focoEnMenu = accesos.focoEnMenu,
    )
}
