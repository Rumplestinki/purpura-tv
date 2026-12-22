package dev.purpura.tv.ui.comun

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import dev.purpura.tv.ui.theme.AlmacenApariencia

/** Tamaño de los menús: reduce la densidad para que quepa más contenido (letra, márgenes y tarjetas). */
enum class TamanoInterfaz(
    val valorPreferencia: String,
    val factor: Float,
) {
    COMPACTO("compacto", 0.80f),
    NORMAL("normal", 0.90f),
    GRANDE("grande", 1.0f),
    ;

    companion object {
        val PREDETERMINADO = COMPACTO

        fun desdeValor(valor: String?): TamanoInterfaz =
            entries.firstOrNull { it.valorPreferencia == valor } ?: PREDETERMINADO
    }
}

/**
 * Ha de ir POR FUERA de [ProveedorDimensionesPantalla]: así `BoxWithConstraints` ve más dp
 * y todo lo responsivo se recoloca solo.
 */
@Composable
fun ProveedorTamanoInterfaz(
    tamano: TamanoInterfaz,
    content: @Composable () -> Unit,
) {
    val densidadBase = LocalDensity.current
    val densidad = remember(densidadBase, tamano) {
        Density(density = densidadBase.density * tamano.factor, fontScale = densidadBase.fontScale)
    }
    CompositionLocalProvider(LocalDensity provides densidad, content = content)
}

/** Igual que [ProveedorTamanoInterfaz], leyendo la preferencia guardada (se aplica al momento). */
@Composable
fun ProveedorTamanoInterfazGuardado(content: @Composable () -> Unit) {
    val contexto = LocalContext.current
    val almacen = remember(contexto) { AlmacenApariencia.obtener(contexto) }
    val apariencia by almacen.apariencia.collectAsState()
    ProveedorTamanoInterfaz(tamano = apariencia.tamanoInterfaz, content = content)
}
