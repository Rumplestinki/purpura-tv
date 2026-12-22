package dev.purpura.tv.ui.comun

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester

/** Dónde estaba el foco: sección, fila, elemento y posición del elemento dentro de la fila. */
data class UbicacionFoco(
    val seccion: String,
    val fila: String,
    val clave: String,
    val indice: Int,
)

/** Una fila (o cuadrícula) del contenido actual; `orden` decide cuál es la primera. */
data class FilaRestaurable(
    val id: String,
    val orden: Int,
    val claves: List<String>,
)

data class ObjetivoFoco(
    val fila: String,
    val clave: String,
)

/**
 * Decide a qué elemento devolver el foco. Devuelve `null` cuando no hay nada fiable que
 * restaurar (nada guardado, otra sección o sin filas): quien llama usa entonces su foco inicial.
 *
 * - Misma tarjeta si sigue en su fila.
 * - Si ya no está, la más cercana de su misma fila (por la posición que tenía).
 * - Si la fila desapareció o quedó vacía, la primera tarjeta de la primera fila.
 */
fun decidirFoco(
    guardada: UbicacionFoco?,
    seccionActual: String,
    filas: List<FilaRestaurable>,
): ObjetivoFoco? {
    if (guardada == null || guardada.seccion != seccionActual) return null
    val filaGuardada = filas.firstOrNull { it.id == guardada.fila && it.claves.isNotEmpty() }
    if (filaGuardada != null) {
        val clave = if (guardada.clave in filaGuardada.claves) {
            guardada.clave
        } else {
            filaGuardada.claves[guardada.indice.coerceIn(0, filaGuardada.claves.lastIndex)]
        }
        return ObjetivoFoco(fila = filaGuardada.id, clave = clave)
    }
    val primera = filas.filter { it.claves.isNotEmpty() }.minByOrNull { it.orden } ?: return null
    return ObjetivoFoco(fila = primera.id, clave = primera.claves.first())
}

/**
 * La pantalla activa registra aquí sus filas y recuerda el último elemento enfocado; así
 * `AppPurpura` puede devolver el foco al mismo sitio sin depender de `restoreFocusedChild`.
 * Solo guarda datos al enfocar: no provoca recomposiciones ni trabajo por fotograma.
 */
class RestauradorFoco {
    /** La fija `AppPurpura` en cada composición; las ubicaciones guardadas la llevan consigo. */
    var seccion: String = ""

    private class FilaRegistrada(
        val orden: Int,
        val claves: () -> List<String>,
        val foco: (String) -> FocusRequester?,
    )

    private val filas = LinkedHashMap<String, FilaRegistrada>()
    private var ultima: UbicacionFoco? = null

    internal fun registrarFila(
        id: String,
        orden: Int,
        claves: () -> List<String>,
        foco: (String) -> FocusRequester?,
    ): () -> Unit {
        val registro = FilaRegistrada(orden, claves, foco)
        filas[id] = registro
        return { if (filas[id] === registro) filas.remove(id) }
    }

    fun recordar(fila: String, clave: String, indice: Int) {
        ultima = UbicacionFoco(seccion = seccion, fila = fila, clave = clave, indice = indice)
    }

    /** `true` si ha pedido el foco para un elemento; `false` si hay que usar el foco inicial. */
    fun restaurar(): Boolean {
        val vistas = filas.map { (id, fila) -> FilaRestaurable(id, fila.orden, fila.claves()) }
        val objetivo = decidirFoco(ultima, seccion, vistas) ?: return false
        val foco = filas[objetivo.fila]?.foco?.invoke(objetivo.clave) ?: return false
        return runCatching { foco.requestFocus() }.getOrDefault(false)
    }
}

val LocalRestauradorFoco = staticCompositionLocalOf<RestauradorFoco?> { null }

@Composable
fun RegistrarFilaFoco(
    fila: String,
    orden: Int,
    claves: List<String>,
    foco: (String) -> FocusRequester?,
) {
    val restaurador = LocalRestauradorFoco.current ?: return
    val clavesActuales by rememberUpdatedState(claves)
    val focoActual by rememberUpdatedState(foco)
    DisposableEffect(restaurador, fila, orden) {
        val quitar = restaurador.registrarFila(
            id = fila,
            orden = orden,
            claves = { clavesActuales },
            foco = { clave -> focoActual(clave) },
        )
        onDispose(quitar)
    }
}
