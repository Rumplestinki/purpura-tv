package dev.purpura.tv.ui.siguiendo

import androidx.compose.runtime.Stable
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.progreso.ProgresoVod
import dev.purpura.tv.datos.seguidos.CanalSeguidoEnLista
import dev.purpura.tv.datos.seguidos.CategoriaSeguida
import dev.purpura.tv.datos.seguidos.ProximoSeguido
import dev.purpura.tv.datos.seguidos.VideoSeguido

/**
 * Lo que Siguiendo hace al pulsar OK en cada cosa. Las pestañas no saben a dónde va cada una.
 * La sección da las salidas hacia otras pantallas; `PantallaSiguiendo` completa las de dentro
 * (cambiar de pestaña, reintentar, cargar más).
 */
@Stable
data class AccionesSiguiendo(
    val onClickDirecto: (Directo) -> Unit = {},
    /** OK mantenido en un directo: su página. `null`: no se ofrece. */
    val onMantenerDirecto: ((Directo) -> Unit)? = null,
    val onAbrirProgreso: (ProgresoVod) -> Unit = {},
    val onAbrirVideo: (VideoSeguido) -> Unit = {},
    /** OK mantenido en un video: la página de su canal. `null`: no se ofrece. */
    val onMantenerVideo: ((VideoSeguido) -> Unit)? = null,
    val onAbrirProximo: (ProximoSeguido) -> Unit = {},
    val onAbrirCategoria: (CategoriaSeguida) -> Unit = {},
    val onClickCanal: (CanalSeguidoEnLista) -> Unit = {},
    val onMantenerCanal: (CanalSeguidoEnLista) -> Unit = {},
    val onMostrarTodo: (PestanaSiguiendo) -> Unit = {},
    val onCargarMasVideos: () -> Unit = {},
    val onReintentar: (PestanaSiguiendo) -> Unit = {},
    val onIrAExplorar: () -> Unit = {},
    val onIrAAjustes: () -> Unit = {},
)
