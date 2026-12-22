package dev.purpura.tv.player.mosaico

import dev.purpura.tv.player.PistaVideo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class GestorMosaico(
    canalesIniciales: List<CanalMosaico>,
    posicionInicial: PosicionSecundarios = PosicionSecundarios.Derecha,
    calidadInicialSecundarios: CalidadSecundario = CalidadSecundario.POR_DEFECTO,
    private val mensajeAvisoDegradacion: String = MENSAJE_AVISO_DEGRADACION,
    private val crearAvisoBajadaCalidad: (String) -> String = { nombre ->
        String.format(FORMATO_AVISO_BAJADA_CALIDAD, nombre)
    },
) {
    private var calidadInicialAplicada: Boolean =
        calidadInicialSecundarios != CalidadSecundario.POR_DEFECTO

    private val _estado = MutableStateFlow(
        construirEstadoInicial(canalesIniciales, posicionInicial, calidadInicialSecundarios),
    )
    val estado: StateFlow<EstadoMosaico> = _estado.asStateFlow()

    fun aplicarCalidadInicialRecomendada(calidadInicial: CalidadSecundario) {
        if (calidadInicialAplicada) return
        calidadInicialAplicada = true
        _estado.update { actual ->
            val principalActualizado = actual.principal?.copy(calidadSecundario = calidadInicial)
            val secundariosActualizados = actual.secundarios.map { secundario ->
                val calidadAjustada = if (calidadInicial in secundario.calidadesDisponibles) {
                    calidadInicial
                } else {
                    secundario.calidadSecundario
                }
                secundario.copy(calidadSecundario = calidadAjustada)
            }
            actual.copy(
                principal = principalActualizado,
                secundarios = secundariosActualizados,
            )
        }
    }

    fun siguientePosicion(): PosicionSecundarios {
        var nueva = _estado.value.posicionSecundarios
        _estado.update { actual ->
            nueva = actual.posicionSecundarios.siguiente()
            actual.copy(posicionSecundarios = nueva)
        }
        return nueva
    }

    fun abrirMenuPrincipal(): Boolean {
        var abierto = false
        _estado.update { actual ->
            if (actual.principal == null) return@update actual
            abierto = true
            actual.copy(
                menuPrincipalAbierto = true,
                selectorCalidadLogin = null,
            )
        }
        return abierto
    }

    fun cerrarMenuPrincipal() {
        _estado.update { actual ->
            if (!actual.menuPrincipalAbierto) actual
            else actual.copy(menuPrincipalAbierto = false)
        }
    }

    fun intercambiarConPrincipal(loginSecundario: String): Boolean {
        var intercambiado = false
        _estado.update { actual ->
            val principalActual = actual.principal ?: return@update actual
            val indiceSecundario = actual.secundarios.indexOfFirst { it.login == loginSecundario }
            if (indiceSecundario < 0) return@update actual

            val secundarioElegido = actual.secundarios[indiceSecundario]
            val nuevoPrincipal = secundarioElegido.copy(esPrincipal = true)
            val nuevoSecundario = principalActual.copy(esPrincipal = false)
            val nuevosSecundarios = actual.secundarios.toMutableList().apply {
                this[indiceSecundario] = nuevoSecundario
            }
            val nuevoSelector = if (actual.selectorCalidadLogin == loginSecundario) {
                null
            } else {
                actual.selectorCalidadLogin
            }
            intercambiado = true
            actual.copy(
                principal = nuevoPrincipal,
                secundarios = nuevosSecundarios,
                menuPrincipalAbierto = false,
                selectorCalidadLogin = nuevoSelector,
            )
        }
        return intercambiado
    }

    fun abrirSelectorCalidad(loginSecundario: String): Boolean {
        var abierto = false
        _estado.update { actual ->
            val existeSecundario = actual.secundarios.any { it.login == loginSecundario }
            if (!existeSecundario) return@update actual
            abierto = true
            actual.copy(
                menuPrincipalAbierto = false,
                selectorCalidadLogin = loginSecundario,
            )
        }
        return abierto
    }

    fun cerrarSelectorCalidad() {
        _estado.update { actual ->
            if (actual.selectorCalidadLogin == null) actual
            else actual.copy(selectorCalidadLogin = null)
        }
    }

    fun seleccionarCalidadSecundario(
        loginSecundario: String,
        calidad: CalidadSecundario,
    ): Boolean {
        var aplicada = false
        _estado.update { actual ->
            val indice = actual.secundarios.indexOfFirst { it.login == loginSecundario }
            if (indice < 0) return@update actual
            val secundario = actual.secundarios[indice]
            if (calidad !in secundario.calidadesDisponibles) return@update actual

            val actualizados = actual.secundarios.toMutableList().apply {
                this[indice] = secundario.copy(calidadSecundario = calidad)
            }
            aplicada = true
            calidadInicialAplicada = true
            actual.copy(
                secundarios = actualizados,
                selectorCalidadLogin = null,
            )
        }
        return aplicada
    }

    fun actualizarPistasDisponibles(
        login: String,
        pistas: List<PistaVideo>,
    ) {
        val disponibles = CalidadSecundario.disponiblesDesdePistas(pistas)
        _estado.update { actual ->
            actualizarRecuadro(actual, login) { recuadro ->
                val calidadAjustada = if (recuadro.calidadSecundario in disponibles) {
                    recuadro.calidadSecundario
                } else {
                    disponibles
                        .filter { it.altoMaximo != null && it.altoMaximo <= (recuadro.calidadSecundario.altoMaximo ?: Int.MAX_VALUE) }
                        .maxByOrNull { it.altoMaximo ?: 0 }
                        ?: CalidadSecundario.AUTO
                }
                recuadro.copy(
                    calidadesDisponibles = disponibles,
                    calidadSecundario = calidadAjustada,
                )
            }
        }
    }

    fun actualizarEstadoRecuadro(
        login: String,
        nuevoEstado: EstadoRecuadro,
    ) {
        _estado.update { actual ->
            actualizarRecuadro(actual, login) { recuadro ->
                if (recuadro.estado == nuevoEstado) recuadro
                else recuadro.copy(estado = nuevoEstado)
            }
        }
    }

    fun marcarDesconectado(login: String) {
        actualizarEstadoRecuadro(login, EstadoRecuadro.Desconectado)
    }

    fun degradarPorTirones(
        alturasActualesPorLogin: Map<String, Int> = emptyMap(),
    ): ResultadoDegradacion {
        val estadoActual = _estado.value
        val candidatosActivos = estadoActual.secundarios.filter { recuadro ->
            recuadro.estado != EstadoRecuadro.Desconectado &&
                recuadro.estado != EstadoRecuadro.Error
        }
        if (candidatosActivos.isEmpty()) return ResultadoDegradacion.Ignorado

        val reducibles = candidatosActivos.filter { recuadro ->
            CalidadSecundario.siguienteEscalonInferior(
                actual = recuadro.calidadEfectiva,
                disponibles = recuadro.calidadesDisponibles,
                alturaActualVideo = alturasActualesPorLogin[recuadro.login],
            ) != null
        }

        val grupoObjetivo = reducibles.ifEmpty { candidatosActivos }
        val objetivo = grupoObjetivo.maxByOrNull { recuadro ->
            resolucionEfectivaSecundario(recuadro, alturasActualesPorLogin)
        } ?: return ResultadoDegradacion.Ignorado

        return manejarFalloSecundario(
            login = objetivo.login,
            alturaActualVideo = alturasActualesPorLogin[objetivo.login],
            marcarBuffering = false,
        )
    }

    fun manejarFalloSecundario(
        login: String,
        alturaActualVideo: Int? = null,
        marcarBuffering: Boolean = true,
    ): ResultadoDegradacion {
        var resultado: ResultadoDegradacion = ResultadoDegradacion.Ignorado
        _estado.update { actual ->
            if (actual.principal?.login == login) {
                resultado = ResultadoDegradacion.Ignorado
                return@update actual
            }
            val indice = actual.secundarios.indexOfFirst { it.login == login }
            if (indice < 0) {
                resultado = ResultadoDegradacion.Ignorado
                return@update actual
            }

            val secundario = actual.secundarios[indice]
            val calidadActual = secundario.calidadEfectiva
            val siguienteCalidad = CalidadSecundario.siguienteEscalonInferior(
                actual = calidadActual,
                disponibles = secundario.calidadesDisponibles,
                alturaActualVideo = alturaActualVideo,
            )

            if (siguienteCalidad != null) {
                val nuevoEstado = if (marcarBuffering && secundario.estado != EstadoRecuadro.Reproduciendo) {
                    EstadoRecuadro.Buffering
                } else {
                    secundario.estado
                }
                val aviso = crearAvisoBajadaCalidad(secundario.nombreVisible)
                val actualizados = actual.secundarios.toMutableList().apply {
                    this[indice] = secundario.copy(
                        calidadSecundario = siguienteCalidad,
                        estado = nuevoEstado,
                    )
                }
                resultado = ResultadoDegradacion.CalidadReducida(
                    login = login,
                    nuevaCalidad = siguienteCalidad,
                    aviso = aviso,
                )
                actual.copy(
                    secundarios = actualizados,
                    avisoDegradacion = aviso,
                )
            } else {
                val restantes = actual.secundarios.filterNot { it.login == login }
                val nuevoSelector = if (actual.selectorCalidadLogin == login) {
                    null
                } else {
                    actual.selectorCalidadLogin
                }
                resultado = ResultadoDegradacion.Quitado(
                    login = login,
                    aviso = mensajeAvisoDegradacion,
                )
                actual.copy(
                    secundarios = restantes,
                    selectorCalidadLogin = nuevoSelector,
                    avisoDegradacion = mensajeAvisoDegradacion,
                )
            }
        }
        return resultado
    }

    fun limpiarAvisoDegradacion() {
        _estado.update { actual ->
            if (actual.avisoDegradacion == null) actual
            else actual.copy(avisoDegradacion = null)
        }
    }

    private fun actualizarRecuadro(
        actual: EstadoMosaico,
        login: String,
        transformar: (RecuadroMosaico) -> RecuadroMosaico,
    ): EstadoMosaico {
        if (actual.principal?.login == login) {
            val modificado = transformar(actual.principal)
            return if (modificado == actual.principal) actual else actual.copy(principal = modificado)
        }
        val indice = actual.secundarios.indexOfFirst { it.login == login }
        if (indice < 0) return actual
        val original = actual.secundarios[indice]
        val modificado = transformar(original)
        if (modificado == original) return actual
        val actualizados = actual.secundarios.toMutableList().apply {
            this[indice] = modificado
        }
        return actual.copy(secundarios = actualizados)
    }

    private fun resolucionEfectivaSecundario(
        recuadro: RecuadroMosaico,
        alturasActualesPorLogin: Map<String, Int>,
    ): Int {
        val alturaReal = alturasActualesPorLogin[recuadro.login]?.takeIf { it > 0 }
        return when (val calidad = recuadro.calidadEfectiva) {
            CalidadSecundario.AUTO -> alturaReal ?: 1080
            else -> calidad.altoMaximo ?: alturaReal ?: 480
        }
    }

    private fun construirEstadoInicial(
        canales: List<CanalMosaico>,
        posicionInicial: PosicionSecundarios,
        calidadInicialSecundarios: CalidadSecundario,
    ): EstadoMosaico {
        val limpios = canales
            .filter { it.login.isNotBlank() }
            .distinctBy { it.login }
            .take(MAX_DIRECTOS_MOSAICO)
        if (limpios.isEmpty()) {
            return EstadoMosaico(
                principal = null,
                secundarios = emptyList(),
                posicionSecundarios = posicionInicial,
            )
        }
        val principal = RecuadroMosaico(
            canal = limpios.first(),
            esPrincipal = true,
            calidadSecundario = calidadInicialSecundarios,
        )
        val secundarios = limpios.drop(1).map { canal ->
            RecuadroMosaico(
                canal = canal,
                esPrincipal = false,
                calidadSecundario = calidadInicialSecundarios,
            )
        }
        return EstadoMosaico(
            principal = principal,
            secundarios = secundarios,
            posicionSecundarios = posicionInicial,
        )
    }
}
