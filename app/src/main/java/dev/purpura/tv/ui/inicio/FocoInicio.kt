package dev.purpura.tv.ui.inicio

import kotlin.math.abs

const val MAX_TARJETAS_FILA_INICIO: Int = 12

enum class FilaInicio {
    CONTINUAR_VIENDO,
    EN_DIRECTO,
    RECOMENDADOS,
}

data class FilasInicio(
    val continuarViendo: List<String> = emptyList(),
    val enDirecto: List<String> = emptyList(),
    val recomendados: List<String> = emptyList(),
) {
    fun idsDe(fila: FilaInicio): List<String> = when (fila) {
        FilaInicio.CONTINUAR_VIENDO -> continuarViendo
        FilaInicio.EN_DIRECTO -> enDirecto
        FilaInicio.RECOMENDADOS -> recomendados
    }

    fun filasVisibles(): List<FilaInicio> =
        FilaInicio.entries.filter { idsDe(it).isNotEmpty() }

    fun indiceDeFila(fila: FilaInicio): Int =
        filasVisibles().indexOf(fila)

    val estaVacio: Boolean
        get() = continuarViendo.isEmpty() && enDirecto.isEmpty() && recomendados.isEmpty()
}

sealed interface DestinoFocoInicio {
    data class Tarjeta(val fila: FilaInicio, val id: String) : DestinoFocoInicio
    data object EstadoVacio : DestinoFocoInicio
    data object IndicadorCarga : DestinoFocoInicio
}

fun calcularFocoInicial(
    filas: FilasInicio,
    cargandoDirectos: Boolean = false,
): DestinoFocoInicio {
    val primeraFila = filas.filasVisibles().firstOrNull()
    if (primeraFila != null) {
        return DestinoFocoInicio.Tarjeta(
            fila = primeraFila,
            id = filas.idsDe(primeraFila).first(),
        )
    }
    return if (cargandoDirectos) {
        DestinoFocoInicio.IndicadorCarga
    } else {
        DestinoFocoInicio.EstadoVacio
    }
}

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
    cargandoDirectos: Boolean,
    cargaTuvoFoco: Boolean = true,
): DestinoFocoInicio? {
    if (!estabaSoloCargando) return null
    if (filas.estaVacio && cargandoDirectos) return null
    if (usuarioMovioFoco || (focoEnMenu && cargaTuvoFoco)) return null
    return calcularFocoInicial(filas = filas, cargandoDirectos = cargandoDirectos)
}

fun calcularFocoTrasCambioDatos(
    filasAnteriores: FilasInicio,
    filasActuales: FilasInicio,
    tarjetaEnfocada: DestinoFocoInicio.Tarjeta?,
    ultimoIdPorFila: Map<FilaInicio, String> = emptyMap(),
    cargandoDirectos: Boolean = false,
): DestinoFocoInicio? {
    if (tarjetaEnfocada == null) return null
    val idsActualesFila = filasActuales.idsDe(tarjetaEnfocada.fila)
    if (tarjetaEnfocada.id in idsActualesFila) {
        return null
    }
    return resolverFallbackDesdeTarjeta(
        filasAnteriores = filasAnteriores,
        filasActuales = filasActuales,
        tarjetaPerdida = tarjetaEnfocada,
        ultimoIdPorFila = ultimoIdPorFila,
        cargandoDirectos = cargandoDirectos,
    )
}

fun calcularFocoTrasQuitarVod(
    filas: FilasInicio,
    idEliminado: String,
    ultimoIdPorFila: Map<FilaInicio, String> = emptyMap(),
    cargandoDirectos: Boolean = false,
): DestinoFocoInicio {
    val idsActuales = filas.continuarViendo
    val indice = idsActuales.indexOf(idEliminado)
    val restantesVod = if (indice >= 0) {
        idsActuales.filterIndexed { i, _ -> i != indice }
    } else {
        idsActuales
    }
    if (restantesVod.isNotEmpty()) {
        val indiceDestino = if (indice >= 0) {
            indice.coerceAtMost(restantesVod.lastIndex)
        } else {
            0
        }
        return DestinoFocoInicio.Tarjeta(
            fila = FilaInicio.CONTINUAR_VIENDO,
            id = restantesVod[indiceDestino],
        )
    }
    val filasSinVods = filas.copy(continuarViendo = emptyList())
    return seleccionarFilaMasCercana(
        filaOrigen = FilaInicio.CONTINUAR_VIENDO,
        filasActuales = filasSinVods,
        ultimoIdPorFila = ultimoIdPorFila,
        cargandoDirectos = cargandoDirectos,
    )
}

fun calcularFocoAlVolver(
    filasAnteriores: FilasInicio,
    filasActuales: FilasInicio,
    tarjetaAbierta: DestinoFocoInicio.Tarjeta?,
    ultimaTarjetaEnfocada: DestinoFocoInicio.Tarjeta?,
    ultimoIdPorFila: Map<FilaInicio, String> = emptyMap(),
    cargandoDirectos: Boolean = false,
): DestinoFocoInicio {
    val referencia = tarjetaAbierta ?: ultimaTarjetaEnfocada
    if (referencia != null) {
        val idsActualesFila = filasActuales.idsDe(referencia.fila)
        if (referencia.id in idsActualesFila) {
            return referencia
        }
        return resolverFallbackDesdeTarjeta(
            filasAnteriores = filasAnteriores,
            filasActuales = filasActuales,
            tarjetaPerdida = referencia,
            ultimoIdPorFila = ultimoIdPorFila,
            cargandoDirectos = cargandoDirectos,
        )
    }
    return calcularFocoInicial(filas = filasActuales, cargandoDirectos = cargandoDirectos)
}

private fun resolverFallbackDesdeTarjeta(
    filasAnteriores: FilasInicio,
    filasActuales: FilasInicio,
    tarjetaPerdida: DestinoFocoInicio.Tarjeta,
    ultimoIdPorFila: Map<FilaInicio, String>,
    cargandoDirectos: Boolean,
): DestinoFocoInicio {
    val idsActualesFila = filasActuales.idsDe(tarjetaPerdida.fila)
    if (idsActualesFila.isNotEmpty()) {
        val idVecino = buscarVecinoEnFila(
            idsAnteriores = filasAnteriores.idsDe(tarjetaPerdida.fila),
            idsActuales = idsActualesFila,
            idPerdido = tarjetaPerdida.id,
        )
        return DestinoFocoInicio.Tarjeta(fila = tarjetaPerdida.fila, id = idVecino)
    }
    return seleccionarFilaMasCercana(
        filaOrigen = tarjetaPerdida.fila,
        filasActuales = filasActuales,
        ultimoIdPorFila = ultimoIdPorFila,
        cargandoDirectos = cargandoDirectos,
    )
}

private fun buscarVecinoEnFila(
    idsAnteriores: List<String>,
    idsActuales: List<String>,
    idPerdido: String,
): String {
    val indiceAnterior = idsAnteriores.indexOf(idPerdido)
    if (indiceAnterior < 0) {
        return idsActuales.first()
    }
    val conjuntoActual = idsActuales.toHashSet()
    for (i in (indiceAnterior + 1) until idsAnteriores.size) {
        val candidato = idsAnteriores[i]
        if (candidato in conjuntoActual) {
            return candidato
        }
    }
    for (i in (indiceAnterior - 1) downTo 0) {
        val candidato = idsAnteriores[i]
        if (candidato in conjuntoActual) {
            return candidato
        }
    }
    val indiceClamped = indiceAnterior.coerceIn(0, idsActuales.lastIndex)
    return idsActuales[indiceClamped]
}

private fun seleccionarFilaMasCercana(
    filaOrigen: FilaInicio,
    filasActuales: FilasInicio,
    ultimoIdPorFila: Map<FilaInicio, String>,
    cargandoDirectos: Boolean,
): DestinoFocoInicio {
    val candidatas = filasActuales.filasVisibles()
    if (candidatas.isEmpty()) {
        return if (cargandoDirectos) {
            DestinoFocoInicio.IndicadorCarga
        } else {
            DestinoFocoInicio.EstadoVacio
        }
    }
    val filaDestino = candidatas.minWith(
        compareBy<FilaInicio> { abs(it.ordinal - filaOrigen.ordinal) }
            .thenBy { if (it.ordinal > filaOrigen.ordinal) 0 else 1 },
    )
    val idsDestino = filasActuales.idsDe(filaDestino)
    val idDestino = ultimoIdPorFila[filaDestino]?.takeIf { it in idsDestino }
        ?: idsDestino.first()
    return DestinoFocoInicio.Tarjeta(fila = filaDestino, id = idDestino)
}
