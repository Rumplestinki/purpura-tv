package dev.purpura.tv.ui.navegacion

import androidx.compose.runtime.Stable
import androidx.compose.ui.focus.FocusRequester
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.player.stream.OrigenStream

/**
 * Lo que toda sección recibe de la app: el foco y las salidas hacia otras secciones y pantallas.
 * Se crea una vez (con `remember`) para que las secciones no se recompongan por esto.
 */
@Stable
class AccesosSeccion(
    val focoInicial: FocusRequester,
    val focoEnMenu: () -> Boolean,
    /** Cambia de sección y pide el foco para su contenido. */
    val irA: (Destino) -> Unit,
    val abrirDirecto: (login: String) -> Unit,
    /** Grabaciones y clips; los directos usan [abrirDirecto]. */
    val abrirVideo: (origen: OrigenStream, titulo: String, canal: String, miniaturaUrl: String?) -> Unit,
    val abrirCanal: (idCanal: String?) -> Unit,
    /** Abre la página de la categoría encima; al volver, el foco sigue en la tarjeta de origen. */
    val abrirCategoria: (Categoria) -> Unit,
)
