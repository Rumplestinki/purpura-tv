package dev.purpura.tv.player.mosaico

import androidx.compose.runtime.Immutable
import dev.purpura.tv.player.PistaVideo

const val MAX_DIRECTOS_MOSAICO = 4
const val MIN_DIRECTOS_MOSAICO = 2
const val UMBRAL_BUFFERING_SECUNDARIO_MS = 10_000L
const val DURACION_ESTABILIDAD_MOSAICO_MS = 5 * 60 * 1_000L
const val DURACION_ETIQUETAS_MOSAICO_MS = 5_000L
const val MENSAJE_AVISO_DEGRADACION =
    "Este dispositivo no puede reproducir tantos directos; quitamos uno"
const val FORMATO_AVISO_BAJADA_CALIDAD =
    "Bajamos la calidad de %s para que no se trabe"
const val MENSAJE_AVISO_BAJADA_DEMAS =
    "Bajamos la calidad de los demás para que no se trabe"

/** Con el chat abierto, los demás van abajo para no dejar al principal muy chico. */
val POSICION_CON_CHAT_POR_DEFECTO = PosicionSecundarios.Abajo

@Immutable
data class CanalMosaico(
    val login: String,
    val nombreVisible: String,
)

enum class CalidadPrincipal(val altoMaximo: Int?, val etiqueta: String) {
    AUTO(null, "Auto"),
    P1080(1080, "1080p"),
    P720(720, "720p"),
    P480(480, "480p"),
    P360(360, "360p");

    companion object {
        val POR_DEFECTO: CalidadPrincipal = AUTO

        val TODAS_POR_DEFECTO: List<CalidadPrincipal> =
            listOf(AUTO, P1080, P720, P480, P360)

        fun disponiblesDesdePistas(pistas: List<PistaVideo>): List<CalidadPrincipal> {
            val alturas = pistas.asSequence().map { it.alto }.filter { it > 0 }.toSet()
            return buildList {
                add(AUTO)
                if (1080 in alturas) add(P1080)
                if (720 in alturas) add(P720)
                if (480 in alturas) add(P480)
                if (360 in alturas) add(P360)
            }
        }
    }
}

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

        /** [pedida] o, si no está, la más alta por debajo; sin ninguna por debajo, la más baja. */
        fun masCercana(
            pedida: CalidadSecundario,
            disponibles: List<CalidadSecundario>,
        ): CalidadSecundario {
            val altoPedido = pedida.altoMaximo ?: return AUTO
            if (pedida in disponibles) return pedida
            val conAltura = disponibles.filter { it.altoMaximo != null }
            return conAltura
                .filter { requireNotNull(it.altoMaximo) < altoPedido }
                .maxByOrNull { requireNotNull(it.altoMaximo) }
                ?: conAltura.minByOrNull { requireNotNull(it.altoMaximo) }
                ?: AUTO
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

        /**
         * Escalón al que bajar cuando falta red. Desde Auto va directo al más bajo: la altura
         * pintada es de antes del corte y fijar un escalón intermedio pediría más datos.
         */
        fun siguienteEscalonPorBuffer(
            actual: CalidadSecundario,
            disponibles: List<CalidadSecundario>,
            alturaActualVideo: Int? = null,
        ): CalidadSecundario? {
            if (actual != AUTO) return siguienteEscalonInferior(actual, disponibles)
            val masBajo = listOf(P360, P480).firstOrNull { it in disponibles } ?: return null
            val altura = alturaActualVideo?.takeIf { it > 0 } ?: return masBajo
            return masBajo.takeIf { it.altoMaximo != null && it.altoMaximo < altura }
        }
    }
}

fun formatearEtiquetaResolucion(
    esAuto: Boolean,
    alturaRealVideo: Int?,
    etiquetaObjetivo: String,
    etiquetaAuto: String = CalidadPrincipal.AUTO.etiqueta,
    formatoAutoConReal: (String) -> String = { real -> "$etiquetaAuto · $real" },
): String {
    val etiquetaReal = alturaRealVideo?.takeIf { it > 0 }?.let { "${it}p" }
    return if (esAuto) {
        if (etiquetaReal != null) formatoAutoConReal(etiquetaReal) else etiquetaAuto
    } else {
        etiquetaReal ?: etiquetaObjetivo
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
    val tieneSonido: Boolean = esPrincipal,
    val calidadSecundario: CalidadSecundario = CalidadSecundario.POR_DEFECTO,
    val calidadesDisponibles: List<CalidadSecundario> = CalidadSecundario.TODAS_POR_DEFECTO,
    val calidadesPrincipalDisponibles: List<CalidadPrincipal> = CalidadPrincipal.TODAS_POR_DEFECTO,
    val alturaRealVideo: Int? = null,
    val estado: EstadoRecuadro = EstadoRecuadro.Cargando,
    /** Usa la calidad elegida para todos los demás; deja de hacerlo al cambiarla a mano o al bajarla sola. */
    val sigueCalidadDemas: Boolean = false,
) {
    val login: String
        get() = canal.login

    val nombreVisible: String
        get() = canal.nombreVisible

    /** Sin video ni reintentos en marcha: solo vuelve si alguien lo reintenta. */
    val estaCaido: Boolean
        get() = estado == EstadoRecuadro.Desconectado || estado == EstadoRecuadro.Error

    val volumen: Float
        get() = if (tieneSonido) 1f else 0f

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
    val calidadPrincipal: CalidadPrincipal = CalidadPrincipal.POR_DEFECTO,
    val loginConSonido: String? = principal?.login,
    val menuOpcionesLogin: String? = null,
    val selectorCalidadLogin: String? = null,
    /** Con el selector abierto: si elige para todos los demás o solo para ese directo. */
    val selectorParaLosDemas: Boolean = false,
    val panelAgregarAbierto: Boolean = false,
    val avisoDegradacion: String? = null,
    val chatVisible: Boolean = false,
    val posicionSecundariosConChat: PosicionSecundarios = POSICION_CON_CHAT_POR_DEFECTO,
    /** Última calidad elegida para todos los demás a la vez; la toman también los que lleguen después. */
    val calidadDemasElegida: CalidadSecundario? = null,
) {
    /** Auto y toda resolución que tenga al menos un secundario; vacía si no hay secundarios. */
    val opcionesCalidadDemas: List<CalidadSecundario>
        get() = CalidadSecundario.TODAS_POR_DEFECTO.filter { calidad ->
            secundarios.any { calidad in it.calidadesDisponibles }
        }

    /**
     * Calidad que tienen ahora todos los secundarios, o `null` si van mezclados. El que no ofrece
     * esa resolución y usa la más cercana cuenta como igual que los demás.
     */
    val calidadDemasComun: CalidadSecundario?
        get() {
            val enUso = secundarios.map { it.calidadEfectiva }.sortedByDescending { it.altoMaximo ?: 0 }
            val candidatas = listOfNotNull(calidadDemasElegida?.takeIf { it in opcionesCalidadDemas }) + enUso
            return candidatas.firstOrNull { calidad ->
                secundarios.isNotEmpty() && secundarios.all {
                    it.calidadEfectiva == CalidadSecundario.masCercana(calidad, it.calidadesDisponibles)
                }
            }
        }

    /** Posición de los demás que se usa ahora: la propia del chat mientras este se ve. */
    val posicionEnUso: PosicionSecundarios
        get() = if (chatVisible) posicionSecundariosConChat else posicionSecundarios

    /** Directo del que se muestra el chat: el del sonido o, en silencio, el principal. */
    val canalChat: CanalMosaico?
        get() = (loginConSonido?.let { buscarPorLogin(it) } ?: principal)?.canal

    val todosLosRecuadros: List<RecuadroMosaico>
        get() = buildList {
            if (principal != null) add(principal)
            addAll(secundarios)
        }

    val silenciado: Boolean
        get() = loginConSonido == null

    val hayMenuAbierto: Boolean
        get() = menuOpcionesLogin != null || selectorCalidadLogin != null || panelAgregarAbierto

    val calidadPrincipalEfectiva: CalidadPrincipal
        get() {
            val disponibles = principal?.calidadesPrincipalDisponibles ?: return calidadPrincipal
            return if (calidadPrincipal in disponibles) {
                calidadPrincipal
            } else {
                disponibles
                    .filter {
                        it.altoMaximo != null &&
                            it.altoMaximo <= (calidadPrincipal.altoMaximo ?: Int.MAX_VALUE)
                    }
                    .maxByOrNull { it.altoMaximo ?: 0 }
                    ?: CalidadPrincipal.AUTO
            }
        }

    fun tieneSonido(login: String): Boolean = loginConSonido == login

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

    /** Falta red y ya no hay calidad menor: el recuadro se queda y toca reintentar. */
    data class SinMasEscalones(val login: String) : ResultadoDegradacion

    data class Quitado(
        val login: String,
        val aviso: String,
    ) : ResultadoDegradacion
}

enum class CategoriaTeclaMosaico {
    DIRECCION,
    CONFIRMACION,
    ATRAS,
    OTRA,
}

enum class TipoAccionTeclaMosaico {
    DOWN,
    UP,
    OTRA,
}

data class ResultadoTeclaEtiquetas(
    val consumido: Boolean,
    val mostrarYReiniciarTemporizador: Boolean,
)

class ControladorEtiquetasMosaico(
    visiblesIniciales: Boolean = true,
) {
    var visibles: Boolean = visiblesIniciales
        private set

    var menuAbierto: Boolean = false
        private set

    private val teclasConsumidasParaDespertar = mutableSetOf<Long>()

    fun actualizarMenuAbierto(abierto: Boolean): Boolean {
        if (menuAbierto == abierto) return false
        menuAbierto = abierto
        teclasConsumidasParaDespertar.clear()
        visibles = true
        return !abierto
    }

    /** Al entrar o volver: etiquetas a la vista y sin teclas a medias, según haya menú abierto o no. */
    fun reanudar(menuAbiertoAhora: Boolean) {
        menuAbierto = menuAbiertoAhora
        teclasConsumidasParaDespertar.clear()
        visibles = true
    }

    fun ocultarPorInactividad(): Boolean {
        if (menuAbierto || !visibles) return false
        visibles = false
        teclasConsumidasParaDespertar.clear()
        return true
    }

    fun procesarTecla(
        codigoTecla: Long,
        categoria: CategoriaTeclaMosaico,
        accion: TipoAccionTeclaMosaico,
        repeatCount: Int = 0,
    ): ResultadoTeclaEtiquetas {
        if (menuAbierto) {
            visibles = true
            teclasConsumidasParaDespertar.clear()
            return ResultadoTeclaEtiquetas(
                consumido = false,
                mostrarYReiniciarTemporizador = false,
            )
        }

        if (categoria == CategoriaTeclaMosaico.ATRAS) {
            return ResultadoTeclaEtiquetas(
                consumido = false,
                mostrarYReiniciarTemporizador = false,
            )
        }

        if (codigoTecla in teclasConsumidasParaDespertar) {
            when (accion) {
                TipoAccionTeclaMosaico.DOWN -> {
                    if (repeatCount > 0) {
                        visibles = true
                        return ResultadoTeclaEtiquetas(
                            consumido = true,
                            mostrarYReiniciarTemporizador = true,
                        )
                    } else {
                        teclasConsumidasParaDespertar.remove(codigoTecla)
                    }
                }

                TipoAccionTeclaMosaico.UP -> {
                    teclasConsumidasParaDespertar.remove(codigoTecla)
                    visibles = true
                    return ResultadoTeclaEtiquetas(
                        consumido = true,
                        mostrarYReiniciarTemporizador = true,
                    )
                }

                TipoAccionTeclaMosaico.OTRA -> {
                    return ResultadoTeclaEtiquetas(
                        consumido = true,
                        mostrarYReiniciarTemporizador = false,
                    )
                }
            }
        }

        if (!visibles) {
            // OK despierta las etiquetas y además actúa (corto, doble y largo); solo las flechas se consumen.
            val debeConsumir = categoria == CategoriaTeclaMosaico.DIRECCION
            visibles = true
            if (debeConsumir) {
                if (accion == TipoAccionTeclaMosaico.DOWN) {
                    teclasConsumidasParaDespertar.add(codigoTecla)
                }
                return ResultadoTeclaEtiquetas(
                    consumido = true,
                    mostrarYReiniciarTemporizador = true,
                )
            }
            return ResultadoTeclaEtiquetas(
                consumido = false,
                mostrarYReiniciarTemporizador = true,
            )
        }

        return ResultadoTeclaEtiquetas(
            consumido = false,
            mostrarYReiniciarTemporizador = true,
        )
    }
}
