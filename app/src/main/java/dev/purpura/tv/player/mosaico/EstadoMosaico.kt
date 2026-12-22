package dev.purpura.tv.player.mosaico

import androidx.compose.runtime.Immutable
import dev.purpura.tv.player.PistaVideo

const val MAX_DIRECTOS_MOSAICO = 4
const val MIN_DIRECTOS_MOSAICO = 2
const val UMBRAL_BUFFERING_SECUNDARIO_MS = 10_000L
const val DURACION_ESTABILIDAD_MOSAICO_MS = 5 * 60 * 1_000L
const val MENSAJE_AVISO_DEGRADACION =
    "Este dispositivo no puede reproducir tantos directos; quitamos uno"
const val FORMATO_AVISO_BAJADA_CALIDAD =
    "Bajamos la calidad de %s para que no se trabe"

@Immutable
data class CanalMosaico(
    val login: String,
    val nombreVisible: String,
)

enum class CalidadSecundario(val altoMaximo: Int?, val etiqueta: String) {
    AUTO(null, "Auto"),
    P360(360, "360p"),
    P480(480, "480p"),
    P720(720, "720p");

    companion object {
        val POR_DEFECTO: CalidadSecundario = P480

        val TODAS_POR_DEFECTO: List<CalidadSecundario> = listOf(AUTO, P360, P480, P720)

        fun disponiblesDesdePistas(pistas: List<PistaVideo>): List<CalidadSecundario> {
            val alturas = pistas.asSequence().map { it.alto }.filter { it > 0 }.toSet()
            return buildList {
                add(AUTO)
                if (360 in alturas) add(P360)
                if (480 in alturas) add(P480)
                if (720 in alturas) add(P720)
            }
        }

        fun siguienteEscalonInferior(
            actual: CalidadSecundario,
            disponibles: List<CalidadSecundario>,
            alturaActualVideo: Int? = null,
        ): CalidadSecundario? {
            val ordenDescenso = when (actual) {
                AUTO -> {
                    val altura = alturaActualVideo?.takeIf { it > 0 }
                    when {
                        altura == null -> listOf(P480, P360)
                        altura > 720 -> listOf(P720, P480, P360)
                        altura > 480 -> listOf(P480, P360)
                        altura > 360 -> listOf(P360)
                        else -> emptyList()
                    }
                }
                P720 -> listOf(P480, P360)
                P480 -> listOf(P360)
                P360 -> emptyList()
            }
            return ordenDescenso.firstOrNull { it in disponibles }
        }
    }
}

@Immutable
sealed interface EstadoRecuadro {
    data object Cargando : EstadoRecuadro
    data object Reproduciendo : EstadoRecuadro
    data object Buffering : EstadoRecuadro
    data object Desconectado : EstadoRecuadro
    data object Error : EstadoRecuadro
}

@Immutable
data class RecuadroMosaico(
    val canal: CanalMosaico,
    val esPrincipal: Boolean,
    val calidadSecundario: CalidadSecundario = CalidadSecundario.POR_DEFECTO,
    val calidadesDisponibles: List<CalidadSecundario> = CalidadSecundario.TODAS_POR_DEFECTO,
    val estado: EstadoRecuadro = EstadoRecuadro.Cargando,
) {
    val login: String
        get() = canal.login

    val nombreVisible: String
        get() = canal.nombreVisible

    val volumen: Float
        get() = if (esPrincipal) 1f else 0f

    val calidadEfectiva: CalidadSecundario
        get() = if (esPrincipal) {
            CalidadSecundario.AUTO
        } else if (calidadSecundario in calidadesDisponibles) {
            calidadSecundario
        } else {
            calidadesDisponibles
                .filter { it.altoMaximo != null && it.altoMaximo <= (calidadSecundario.altoMaximo ?: Int.MAX_VALUE) }
                .maxByOrNull { it.altoMaximo ?: 0 }
                ?: CalidadSecundario.AUTO
        }
}

enum class PosicionSecundarios {
    Derecha,
    Abajo,
    Izquierda,
    Arriba;

    fun siguiente(): PosicionSecundarios = when (this) {
        Derecha -> Abajo
        Abajo -> Izquierda
        Izquierda -> Arriba
        Arriba -> Derecha
    }
}

@Immutable
data class EstadoMosaico(
    val principal: RecuadroMosaico?,
    val secundarios: List<RecuadroMosaico>,
    val posicionSecundarios: PosicionSecundarios = PosicionSecundarios.Derecha,
    val menuPrincipalAbierto: Boolean = false,
    val selectorCalidadLogin: String? = null,
    val avisoDegradacion: String? = null,
) {
    val todosLosRecuadros: List<RecuadroMosaico>
        get() = buildList {
            if (principal != null) add(principal)
            addAll(secundarios)
        }

    fun buscarPorLogin(login: String): RecuadroMosaico? {
        if (principal?.login == login) return principal
        return secundarios.firstOrNull { it.login == login }
    }
}

sealed interface ResultadoDegradacion {
    data object Ignorado : ResultadoDegradacion
    data class CalidadReducida(
        val login: String,
        val nuevaCalidad: CalidadSecundario,
        val aviso: String? = null,
    ) : ResultadoDegradacion

    data class Quitado(
        val login: String,
        val aviso: String,
    ) : ResultadoDegradacion
}
