package dev.purpura.tv.ui.comun

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/**
 * Dueño de ViewModels con vida acotada a una pantalla: a diferencia del de la Activity,
 * sus ViewModels se destruyen con [limpiar] en vez de acumularse hasta cerrar la app.
 */
class AlmacenViewModelTemporal : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()

    fun limpiar() = viewModelStore.clear()
}

/**
 * Crea un [AlmacenViewModelTemporal] ligado a [clave]: se conserva mientras la clave no cambie
 * y se limpia al cambiar de clave o al salir de la composición.
 */
@Composable
fun rememberAlmacenViewModelTemporal(clave: Any?): AlmacenViewModelTemporal {
    val almacen = remember(clave) { AlmacenViewModelTemporal() }
    DisposableEffect(almacen) {
        onDispose { almacen.limpiar() }
    }
    return almacen
}
