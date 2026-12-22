package dev.purpura.tv.ui.mosaico

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.player.mosaico.CanalMosaico
import dev.purpura.tv.player.mosaico.MAX_DIRECTOS_MOSAICO
import dev.purpura.tv.player.mosaico.MIN_DIRECTOS_MOSAICO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Immutable
data class EstadoSeleccionMosaico(
    val directos: List<Directo> = emptyList(),
    val loginsSeleccionados: List<String> = emptyList(),
    val maxRecomendado: Int = MAX_DIRECTOS_MOSAICO,
) {
    val cantidadSeleccionados: Int
        get() = loginsSeleccionados.size

    val maximoSeleccionable: Int
        get() = MAX_DIRECTOS_MOSAICO

    val mostrarAvisoCapacidad: Boolean
        get() = maxRecomendado < MAX_DIRECTOS_MOSAICO

    val superaRecomendacion: Boolean
        get() = mostrarAvisoCapacidad && cantidadSeleccionados > maxRecomendado

    val loginPrincipal: String?
        get() = loginsSeleccionados.firstOrNull()

    val puedeVerMosaico: Boolean
        get() = loginsSeleccionados.size >= MIN_DIRECTOS_MOSAICO

    val limiteAlcanzado: Boolean
        get() = loginsSeleccionados.size >= MAX_DIRECTOS_MOSAICO

    fun posicionSeleccion(login: String): Int? {
        val indice = loginsSeleccionados.indexOf(login)
        return if (indice >= 0) indice + 1 else null
    }

    fun canalesSeleccionados(): List<CanalMosaico> {
        val porLogin = directos.associateBy { it.login }
        return loginsSeleccionados.mapNotNull { login ->
            val directo = porLogin[login] ?: return@mapNotNull null
            CanalMosaico(
                login = directo.login,
                nombreVisible = directo.nombreVisible.ifBlank { directo.login },
            )
        }
    }
}

class SeleccionMosaicoViewModel(
    directosIniciales: List<Directo> = emptyList(),
) : ViewModel() {

    private val _estado = MutableStateFlow(
        EstadoSeleccionMosaico(directos = directosIniciales),
    )
    val estado: StateFlow<EstadoSeleccionMosaico> = _estado.asStateFlow()

    fun actualizarDirectos(directos: List<Directo>) {
        _estado.update { actual ->
            val loginsValidos = directos.asSequence().map { it.login }.toSet()
            val seleccionadosFiltrados = actual.loginsSeleccionados.filter { it in loginsValidos }
            actual.copy(
                directos = directos,
                loginsSeleccionados = seleccionadosFiltrados,
            )
        }
    }

    fun alternarSeleccion(login: String) {
        _estado.update { actual ->
            if (actual.directos.none { it.login == login }) return@update actual
            val yaSeleccionado = login in actual.loginsSeleccionados
            val nuevos = if (yaSeleccionado) {
                actual.loginsSeleccionados.filterNot { it == login }
            } else if (actual.loginsSeleccionados.size < MAX_DIRECTOS_MOSAICO) {
                actual.loginsSeleccionados + login
            } else {
                return@update actual
            }
            actual.copy(loginsSeleccionados = nuevos)
        }
    }

    fun actualizarMaxRecomendado(maxRecomendado: Int) {
        val ajustado = maxRecomendado.coerceIn(MIN_DIRECTOS_MOSAICO, MAX_DIRECTOS_MOSAICO)
        _estado.update { actual ->
            if (actual.maxRecomendado == ajustado) actual
            else actual.copy(maxRecomendado = ajustado)
        }
    }

    fun reiniciar() {
        _estado.update { actual ->
            if (actual.loginsSeleccionados.isEmpty()) actual
            else actual.copy(loginsSeleccionados = emptyList())
        }
    }
}
