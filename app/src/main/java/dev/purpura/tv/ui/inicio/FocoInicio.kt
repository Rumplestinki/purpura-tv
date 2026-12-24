package dev.purpura.tv.ui.inicio

import kotlin.math.abs

const val MAX_TARJETAS_FILA_INICIO: Int = 12

/** Una fila de Inicio que puede recibir el foco: su identificador y el de cada tarjeta. */
data class FilaFoco(val id: String, val ids: List<String>)

/** Las filas enfocables de Inicio, de arriba abajo. Una fila sin tarjetas no cuenta. */
class FilasInicio(filas: List<FilaFoco> = emptyList()) {
    val filas: List<FilaFoco> = filas.filter { it.ids.isNotEmpty() }

    val estaVacio: Boolean get() = filas.isEmpty()

    fun idsDe(fila: String): List<String> = filas.firstOrNull { it.id == fila }?.ids.orEmpty()

    fun contiene(fila: String): Boolean = filas.any { it.id == fila }

    /** Con [ids] vacío, quita la fila. */
    fun con(fila: String, ids: List<String>): FilasInicio =
        FilasInicio(filas.map { if (it.id == fila) it.copy(ids = ids) else it })

    override fun equals(other: Any?): Boolean = other is FilasInicio && other.filas == filas
    override fun hashCode(): Int = filas.hashCode()
    override fun toString(): String = "FilasInicio($filas)"
}

sealed interface DestinoFocoInicio {
    data class Tarjeta(val fila: String, val id: String) : DestinoFocoInicio
    data object EstadoVacio : DestinoFocoInicio
    data object IndicadorCarga : DestinoFocoInicio
}

fun calcularFocoInicial(
    filas: FilasInicio,
    cargando: Boolean = false,
): DestinoFocoInicio {
    val primeraFila = filas.filas.firstOrNull() ?: return destinoSinFilas(cargando)
    return DestinoFocoInicio.Tarjeta(fila = primeraFila.id, id = primeraFila.ids.first())
}

private fun destinoSinFilas(cargando: Boolean): DestinoFocoInicio =
    if (cargando) DestinoFocoInicio.IndicadorCarga else DestinoFocoInicio.EstadoVacio

fun debeRegistrarMenuAbiertoEnCarga(
    soloCargando: Boolean,
    cargaTuvoFoco: Boolean,
    focoEnMenu: Boolean,
): Boolean = soloCargando && cargaTuvoFoco && focoEnMenu

fun debeMantenerAnclaCarga(
    soloCargando: Boolean,
    estabaSoloCargando: Boolean,
    usuarioMovioFocoEnCarga: Boolean,
): Boolean = soloCargando || (estabaSoloCargando && !usuarioMovioFocoEnCarga)

fun calcularFocoAlLlegarContenidoInicial(
    estabaSoloCargando: Boolean,
    usuarioMovioFoco: Boolean,
    focoEnMenu: Boolean,
    filas: FilasInicio,
    cargando: Boolean,
    cargaTuvoFoco: Boolean = true,
): DestinoFocoInicio? {
    if (!estabaSoloCargando) return null
    if (filas.estaVacio && cargando) return null
    if (usuarioMovioFoco || (focoEnMenu && cargaTuvoFoco)) return null
    return calcularFocoInicial(filas = filas, cargando = cargando)
}

fun calcularFocoTrasCambioDatos(
    filasAnteriores: FilasInicio,
    filasActuales: FilasInicio,
    tarjetaEnfocada: DestinoFocoInicio.Tarjeta?,
    ultimoIdPorFila: Map<String, String> = emptyMap(),
    cargando: Boolean = false,
): DestinoFocoInicio? {
    if (tarjetaEnfocada == null) return null
    if (tarjetaEnfocada.id in filasActuales.idsDe(tarjetaEnfocada.fila)) return null
    return resolverFallbackDesdeTarjeta(
        filasAnteriores = filasAnteriores,
        filasActuales = filasActuales,
        tarjetaPerdida = tarjetaEnfocada,
        ultimoIdPorFila = ultimoIdPorFila,
        cargando = cargando,
    )
}

/**
 * «Mostrar todo» tiene el foco pero no es una tarjeta de la lista: mientras su fila siga, un cambio
 * de datos no debe llevarse el foco a la última tarjeta visitada.
 */
fun focoEnMostrarTodo(
    filaConFoco: String?,
    tarjetaConFoco: DestinoFocoInicio.Tarjeta?,
    filasActuales: FilasInicio,
): Boolean = filaConFoco != null && tarjetaConFoco == null && filasActuales.contiene(filaConFoco)

fun calcularFocoTrasQuitarVod(
    filas: FilasInicio,
    idEliminado: String,
    ultimoIdPorFila: Map<String, String> = emptyMap(),
    cargando: Boolean = false,
): DestinoFocoInicio {
    val idsActuales = filas.idsDe(FILA_CONTINUAR_VIENDO)
    val indice = idsActuales.indexOf(idEliminado)
    val restantes = idsActuales.filter { it != idEliminado }
    if (restantes.isNotEmpty()) {
        return DestinoFocoInicio.Tarjeta(
            fila = FILA_CONTINUAR_VIENDO,
            id = restantes[indice.coerceIn(0, restantes.lastIndex)],
        )
    }
    return seleccionarFilaMasCercana(
        filaOrigen = FILA_CONTINUAR_VIENDO,
        filasAnteriores = filas,
        filasActuales = filas.con(FILA_CONTINUAR_VIENDO, emptyList()),
        ultimoIdPorFila = ultimoIdPorFila,
        cargando = cargando,
    )
}

fun calcularFocoAlVolver(
    filasAnteriores: FilasInicio,
    filasActuales: FilasInicio,
    tarjetaAbierta: DestinoFocoInicio.Tarjeta?,
    ultimaTarjetaEnfocada: DestinoFocoInicio.Tarjeta?,
    ultimoIdPorFila: Map<String, String> = emptyMap(),
    cargando: Boolean = false,
): DestinoFocoInicio {
    val referencia = tarjetaAbierta ?: ultimaTarjetaEnfocada
        ?: return calcularFocoInicial(filas = filasActuales, cargando = cargando)
    if (referencia.id in filasActuales.idsDe(referencia.fila)) return referencia
    return resolverFallbackDesdeTarjeta(
        filasAnteriores = filasAnteriores,
        filasActuales = filasActuales,
        tarjetaPerdida = referencia,
        ultimoIdPorFila = ultimoIdPorFila,
        cargando = cargando,
    )
}

/**
 * `true` si por encima de [fila] algo apareció, se fue o cambió de orden: hay que sujetar la columna
 * para que la fila enfocada no se mueva de sitio. Lo que se agrega debajo no cuenta.
 */
fun cambiaLoDeArriba(anteriores: List<String>, actuales: List<String>, fila: String): Boolean =
    fila in anteriores && fila in actuales &&
        anteriores.takeWhile { it != fila } != actuales.takeWhile { it != fila }

private fun resolverFallbackDesdeTarjeta(
    filasAnteriores: FilasInicio,
    filasActuales: FilasInicio,
    tarjetaPerdida: DestinoFocoInicio.Tarjeta,
    ultimoIdPorFila: Map<String, String>,
    cargando: Boolean,
): DestinoFocoInicio {
    val idsActualesFila = filasActuales.idsDe(tarjetaPerdida.fila)
    if (idsActualesFila.isNotEmpty()) {
        val idVecino = buscarVecino(
            idsAnteriores = filasAnteriores.idsDe(tarjetaPerdida.fila),
            idsActuales = idsActualesFila,
            idPerdido = tarjetaPerdida.id,
        )
        return DestinoFocoInicio.Tarjeta(fila = tarjetaPerdida.fila, id = idVecino)
    }
    return seleccionarFilaMasCercana(
        filaOrigen = tarjetaPerdida.fila,
        filasAnteriores = filasAnteriores,
        filasActuales = filasActuales,
        ultimoIdPorFila = ultimoIdPorFila,
        cargando = cargando,
    )
}

/** El siguiente que siga en la lista; si no hay, el anterior. [idsActuales] no puede estar vacía. */
internal fun buscarVecino(
    idsAnteriores: List<String>,
    idsActuales: List<String>,
    idPerdido: String,
): String {
    val indiceAnterior = idsAnteriores.indexOf(idPerdido)
    if (indiceAnterior < 0) return idsActuales.first()
    val quedan = idsActuales.toHashSet()
    return idsAnteriores.drop(indiceAnterior + 1).firstOrNull { it in quedan }
        ?: idsAnteriores.take(indiceAnterior).lastOrNull { it in quedan }
        ?: idsActuales[indiceAnterior.coerceAtMost(idsActuales.lastIndex)]
}

/** De las filas que quedan, la que estaba más cerca de [filaOrigen]; a igual distancia, la de abajo. */
private fun seleccionarFilaMasCercana(
    filaOrigen: String,
    filasAnteriores: FilasInicio,
    filasActuales: FilasInicio,
    ultimoIdPorFila: Map<String, String>,
    cargando: Boolean,
): DestinoFocoInicio {
    if (filasActuales.estaVacio) return destinoSinFilas(cargando)
    val posiciones = filasAnteriores.filas.withIndex().associate { (i, fila) -> fila.id to i }
    val origen = posiciones[filaOrigen]
    val destino = filasActuales.filas
        .filter { origen != null && it.id in posiciones }
        .minWithOrNull(
            compareBy<FilaFoco> { abs(posiciones.getValue(it.id) - (origen ?: 0)) }
                .thenByDescending { posiciones.getValue(it.id) },
        )
        ?: filasActuales.filas.first()
    val idDestino = ultimoIdPorFila[destino.id]?.takeIf { it in destino.ids } ?: destino.ids.first()
    return DestinoFocoInicio.Tarjeta(fila = destino.id, id = idDestino)
}
