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
    chatVisibleInicial: Boolean = false,
    posicionInicialConChat: PosicionSecundarios = POSICION_CON_CHAT_POR_DEFECTO,
    private val mensajeAvisoDegradacion: String = MENSAJE_AVISO_DEGRADACION,
    private val crearAvisoBajadaCalidad: (String) -> String = { nombre ->
        String.format(FORMATO_AVISO_BAJADA_CALIDAD, nombre)
    },
    private val mensajeAvisoBajadaDemas: String = MENSAJE_AVISO_BAJADA_DEMAS,
) {
    private var calidadInicialAplicada: Boolean =
        calidadInicialSecundarios != CalidadSecundario.POR_DEFECTO
    private var calidadInicialRecomendada: CalidadSecundario = calidadInicialSecundarios

    private val _estado = MutableStateFlow(
        construirEstadoInicial(canalesIniciales, posicionInicial, calidadInicialSecundarios)
            .copy(
                chatVisible = chatVisibleInicial,
                posicionSecundariosConChat = posicionInicialConChat,
            ),
    )
    val estado: StateFlow<EstadoMosaico> = _estado.asStateFlow()

    fun aplicarCalidadInicialRecomendada(calidadInicial: CalidadSecundario) {
        calidadInicialRecomendada = calidadInicial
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

    /** Rota la posición de los demás que esté en uso (la del chat mientras se ve) y la devuelve. */
    fun siguientePosicion(): PosicionSecundarios {
        var nueva = _estado.value.posicionEnUso
        _estado.update { actual ->
            nueva = actual.posicionEnUso.siguiente()
            if (actual.chatVisible) {
                actual.copy(posicionSecundariosConChat = nueva)
            } else {
                actual.copy(posicionSecundarios = nueva)
            }
        }
        return nueva
    }

    /** Muestra u oculta el chat sin tocar los menús abiertos. Devuelve si queda visible. */
    fun alternarChat(): Boolean {
        var visible = false
        _estado.update { actual ->
            visible = !actual.chatVisible
            actual.copy(chatVisible = visible)
        }
        return visible
    }

    fun abrirMenuOpciones(login: String): Boolean {
        var abierto = false
        _estado.update { actual ->
            if (actual.buscarPorLogin(login) == null) return@update actual
            abierto = true
            actual.copy(
                menuOpcionesLogin = login,
                selectorCalidadLogin = null,
                panelAgregarAbierto = false,
            )
        }
        return abierto
    }

    fun cerrarMenuOpciones() {
        _estado.update { actual ->
            if (actual.menuOpcionesLogin == null && actual.selectorCalidadLogin == null) {
                actual
            } else {
                actual.copy(
                    menuOpcionesLogin = null,
                    selectorCalidadLogin = null,
                )
            }
        }
    }

    fun abrirPanelAgregar(): Boolean {
        var abierto = false
        _estado.update { actual ->
            if (actual.todosLosRecuadros.size >= MAX_DIRECTOS_MOSAICO) return@update actual
            abierto = true
            actual.copy(
                menuOpcionesLogin = null,
                selectorCalidadLogin = null,
                panelAgregarAbierto = true,
            )
        }
        return abierto
    }

    fun cerrarPanelAgregar() {
        _estado.update { actual ->
            if (!actual.panelAgregarAbierto) actual
            else actual.copy(panelAgregarAbierto = false)
        }
    }

    /**
     * Añade [canal] al final de los secundarios con la calidad inicial recomendada.
     * Rechaza logins vacíos, repetidos (sin distinguir mayúsculas) y el quinto directo.
     * Conserva el principal y el sonido actuales (en silencio sigue en silencio) y cierra el
     * panel y los menús.
     */
    fun agregar(canal: CanalMosaico): Boolean {
        val loginLimpio = canal.login.trim()
        if (loginLimpio.isEmpty()) return false
        val nombreLimpio = canal.nombreVisible.trim().ifBlank { loginLimpio }
        val canalLimpio = CanalMosaico(login = loginLimpio, nombreVisible = nombreLimpio)

        var agregado = false
        _estado.update { actual ->
            if (actual.principal == null) return@update actual
            if (actual.todosLosRecuadros.size >= MAX_DIRECTOS_MOSAICO) return@update actual
            if (actual.todosLosRecuadros.any { it.login.equals(loginLimpio, ignoreCase = true) }) {
                return@update actual
            }

            agregado = true
            val nuevoSecundario = RecuadroMosaico(
                canal = canalLimpio,
                esPrincipal = false,
                tieneSonido = false,
                calidadSecundario = actual.calidadDemasElegida ?: calidadInicialRecomendada,
                sigueCalidadDemas = actual.calidadDemasElegida != null,
            )
            actual.copy(
                secundarios = actual.secundarios + nuevoSecundario,
                menuOpcionesLogin = null,
                selectorCalidadLogin = null,
                panelAgregarAbierto = false,
            )
        }
        return agregado
    }

    fun alternarSonido(login: String): Boolean {
        var cambiado = false
        _estado.update { actual ->
            if (actual.buscarPorLogin(login) == null) return@update actual
            val nuevoLoginConSonido = if (actual.loginConSonido == login) null else login
            cambiado = true
            sincronizarSonido(actual, nuevoLoginConSonido)
        }
        return cambiado
    }

    /**
     * Pasa el sonido a [login] y silencia a los demás. Idempotente: si ya lo tenía no cambia
     * nada (OK nunca silencia). Devuelve `false` solo si el login no está en el mosaico.
     */
    fun darSonido(login: String): Boolean {
        var existe = false
        _estado.update { actual ->
            if (actual.buscarPorLogin(login) == null) return@update actual
            existe = true
            if (actual.loginConSonido == login) actual else sincronizarSonido(actual, login)
        }
        return existe
    }

    /**
     * Quita un directo a mano (no es un fallo del aparato: sin aviso de degradación).
     * Si era el principal lo reemplaza el secundario con sonido o, si no hay o está caído, el
     * primero en marcha; con todos caídos, el del sonido o el primero. El nuevo principal se
     * queda el sonido, y si se quita un secundario que lo tenía pasa al principal; en silencio
     * sigue en silencio.
     * Cierra los menús. Si era el último, el mosaico queda vacío.
     */
    fun quitar(login: String): Boolean {
        var quitado = false
        _estado.update { actual ->
            if (actual.buscarPorLogin(login) == null) return@update actual
            quitado = true
            val principalActual = actual.principal
            val eraPrincipal = principalActual?.login == login
            val teniaSonido = actual.loginConSonido == login
            val restantes = actual.secundarios.filterNot { it.login == login }

            val nuevoPrincipal: RecuadroMosaico?
            val nuevosSecundarios: List<RecuadroMosaico>
            if (eraPrincipal) {
                val candidatos = restantes.filterNot { it.estaCaido }.ifEmpty { restantes }
                val reemplazo = candidatos.firstOrNull { it.login == actual.loginConSonido }
                    ?: candidatos.firstOrNull()
                nuevoPrincipal = reemplazo?.copy(esPrincipal = true)
                nuevosSecundarios = restantes.filterNot { it.login == reemplazo?.login }
            } else {
                nuevoPrincipal = principalActual
                nuevosSecundarios = restantes
            }

            val pasaElSonido = teniaSonido || (eraPrincipal && !actual.silenciado)
            val nuevoLoginConSonido = if (pasaElSonido) nuevoPrincipal?.login else actual.loginConSonido
            sincronizarSonido(
                actual = actual.copy(
                    principal = nuevoPrincipal,
                    secundarios = nuevosSecundarios,
                    menuOpcionesLogin = null,
                    selectorCalidadLogin = null,
                    panelAgregarAbierto = false,
                ),
                loginConSonido = nuevoLoginConSonido,
            )
        }
        return quitado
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
            // Si el mosaico no está silenciado, el sonido pasa al nuevo principal.
            val nuevoLoginConSonido = if (actual.loginConSonido != null) {
                nuevoPrincipal.login
            } else {
                null
            }
            intercambiado = true
            sincronizarSonido(
                actual = actual.copy(
                    principal = nuevoPrincipal,
                    secundarios = nuevosSecundarios,
                    menuOpcionesLogin = null,
                    selectorCalidadLogin = null,
                    panelAgregarAbierto = false,
                ),
                loginConSonido = nuevoLoginConSonido,
            )
        }
        return intercambiado
    }

    fun abrirSelectorCalidad(login: String, paraLosDemas: Boolean = false): Boolean {
        var abierto = false
        _estado.update { actual ->
            if (actual.buscarPorLogin(login) == null) return@update actual
            abierto = true
            actual.copy(
                selectorCalidadLogin = login,
                selectorParaLosDemas = paraLosDemas,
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

    fun seleccionarCalidadPrincipal(calidad: CalidadPrincipal): Boolean {
        var aplicada = false
        _estado.update { actual ->
            val principal = actual.principal ?: return@update actual
            if (calidad !in principal.calidadesPrincipalDisponibles) return@update actual
            aplicada = true
            actual.copy(
                calidadPrincipal = calidad,
                selectorCalidadLogin = null,
            )
        }
        return aplicada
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
                this[indice] = secundario.copy(calidadSecundario = calidad, sigueCalidadDemas = false)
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

    /**
     * Pone [calidad] a todos los secundarios, o la más cercana a los que no la ofrecen, y la
     * recuerda para los que lleguen después: añadidos, el principal cuando deje de serlo y los que
     * aún no conocen sus pistas. No cierra ningún menú. Devuelve los que cambian de calidad.
     */
    fun seleccionarCalidadDemas(calidad: CalidadSecundario): List<String> {
        var cambiados: List<String> = emptyList()
        _estado.update { actual ->
            cambiados = emptyList()
            if (actual.secundarios.isEmpty()) return@update actual
            calidadInicialAplicada = true
            val secundarios = actual.secundarios.map { it.conCalidadDemas(calidad) }
            cambiados = actual.secundarios.zip(secundarios)
                .filter { (antes, despues) -> antes.calidadEfectiva != despues.calidadEfectiva }
                .map { (antes, _) -> antes.login }
            actual.copy(
                principal = actual.principal?.conCalidadDemas(calidad),
                secundarios = secundarios,
                calidadDemasElegida = calidad,
            )
        }
        return cambiados
    }

    private fun RecuadroMosaico.conCalidadDemas(calidad: CalidadSecundario): RecuadroMosaico = copy(
        calidadSecundario = CalidadSecundario.masCercana(calidad, calidadesDisponibles),
        sigueCalidadDemas = true,
    )

    fun actualizarPistasDisponibles(
        login: String,
        pistas: List<PistaVideo>,
    ) {
        val disponiblesSecundario = CalidadSecundario.disponiblesDesdePistas(pistas)
        val disponiblesPrincipal = CalidadPrincipal.disponiblesDesdePistas(pistas)
        _estado.update { actual ->
            actualizarRecuadro(actual, login) { recuadro ->
                val elegidaParaTodos = actual.calidadDemasElegida?.takeIf { recuadro.sigueCalidadDemas }
                val calidadAjustada = if (elegidaParaTodos != null) {
                    CalidadSecundario.masCercana(elegidaParaTodos, disponiblesSecundario)
                } else if (recuadro.calidadSecundario in disponiblesSecundario) {
                    recuadro.calidadSecundario
                } else {
                    disponiblesSecundario
                        .filter {
                            it.altoMaximo != null &&
                                it.altoMaximo <= (recuadro.calidadSecundario.altoMaximo ?: Int.MAX_VALUE)
                        }
                        .maxByOrNull { it.altoMaximo ?: 0 }
                        ?: CalidadSecundario.AUTO
                }
                recuadro.copy(
                    calidadesDisponibles = disponiblesSecundario,
                    calidadesPrincipalDisponibles = disponiblesPrincipal,
                    calidadSecundario = calidadAjustada,
                )
            }
        }
    }

    fun actualizarAlturaRealVideo(
        login: String,
        altura: Int?,
    ) {
        val alturaLimpia = altura?.takeIf { it > 0 }
        _estado.update { actual ->
            actualizarRecuadro(actual, login) { recuadro ->
                if (recuadro.alturaRealVideo == alturaLimpia) recuadro
                else recuadro.copy(alturaRealVideo = alturaLimpia)
            }
        }
    }

    fun actualizarEstadoRecuadro(
        login: String,
        nuevoEstado: EstadoRecuadro,
    ) {
        val limpiarAltura = nuevoEstado == EstadoRecuadro.Cargando ||
            nuevoEstado == EstadoRecuadro.Desconectado ||
            nuevoEstado == EstadoRecuadro.Error
        _estado.update { actual ->
            actualizarRecuadro(actual, login) { recuadro ->
                val nuevaAltura = if (limpiarAltura) null else recuadro.alturaRealVideo
                if (recuadro.estado == nuevoEstado && recuadro.alturaRealVideo == nuevaAltura) {
                    recuadro
                } else {
                    recuadro.copy(
                        estado = nuevoEstado,
                        alturaRealVideo = nuevaAltura,
                    )
                }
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
        val candidatosActivos = estadoActual.secundarios.filterNot { it.estaCaido }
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
            causa = CausaDegradacion.Tirones,
        )
    }

    /**
     * Baja un escalón al secundario. Sin más escalones lo quita, salvo si la causa es el búfer:
     * un corte de red no es culpa del dispositivo y nunca quita recuadros.
     */
    fun manejarFalloSecundario(
        login: String,
        alturaActualVideo: Int? = null,
        marcarBuffering: Boolean = true,
        causa: CausaDegradacion = CausaDegradacion.Decodificador,
    ): ResultadoDegradacion {
        val porBuffer = causa == CausaDegradacion.BufferingProlongado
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
            val siguienteCalidad = if (porBuffer) {
                CalidadSecundario.siguienteEscalonPorBuffer(
                    actual = calidadActual,
                    disponibles = secundario.calidadesDisponibles,
                    alturaActualVideo = alturaActualVideo,
                )
            } else {
                CalidadSecundario.siguienteEscalonInferior(
                    actual = calidadActual,
                    disponibles = secundario.calidadesDisponibles,
                    alturaActualVideo = alturaActualVideo,
                )
            }

            if (siguienteCalidad == null && porBuffer) {
                resultado = ResultadoDegradacion.SinMasEscalones(login)
                return@update actual
            }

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
                        // Que unas pistas nuevas no le devuelvan la calidad que no aguantó.
                        sigueCalidadDemas = false,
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
                // Si el quitado tenía el sonido, pasa al principal.
                val nuevoLoginConSonido = if (actual.loginConSonido == login) {
                    actual.principal?.login
                } else {
                    actual.loginConSonido
                }
                val nuevoMenu = if (actual.menuOpcionesLogin == login) null else actual.menuOpcionesLogin
                sincronizarSonido(
                    actual = actual.copy(
                        secundarios = restantes,
                        menuOpcionesLogin = nuevoMenu,
                        selectorCalidadLogin = nuevoSelector,
                        avisoDegradacion = mensajeAvisoDegradacion,
                    ),
                    loginConSonido = nuevoLoginConSonido,
                )
            }
        }
        return resultado
    }

    /**
     * Baja un escalón a cada secundario en marcha para dejarle sitio al principal, sin quitar
     * ninguno. Devuelve los que cambiaron; los que ya van en lo más bajo se quedan igual.
     */
    fun bajarSecundariosUnEscalon(
        alturasActualesPorLogin: Map<String, Int> = emptyMap(),
    ): List<String> {
        var bajados: List<String> = emptyList()
        _estado.update { actual ->
            val nuevasCalidades = actual.secundarios
                .filterNot { it.estaCaido }
                .mapNotNull { secundario ->
                    CalidadSecundario.siguienteEscalonInferior(
                        actual = secundario.calidadEfectiva,
                        disponibles = secundario.calidadesDisponibles,
                        alturaActualVideo = alturasActualesPorLogin[secundario.login],
                    )?.let { secundario.login to it }
                }
                .toMap()
            bajados = nuevasCalidades.keys.toList()
            if (nuevasCalidades.isEmpty()) return@update actual
            actual.copy(
                secundarios = actual.secundarios.map { secundario ->
                    val nueva = nuevasCalidades[secundario.login] ?: return@map secundario
                    secundario.copy(calidadSecundario = nueva, sigueCalidadDemas = false)
                },
                avisoDegradacion = mensajeAvisoBajadaDemas,
            )
        }
        return bajados
    }

    fun limpiarAvisoDegradacion() {
        _estado.update { actual ->
            if (actual.avisoDegradacion == null) actual
            else actual.copy(avisoDegradacion = null)
        }
    }

    /** Deja `loginConSonido` y el `tieneSonido` de cada recuadro de acuerdo entre sí. */
    private fun sincronizarSonido(
        actual: EstadoMosaico,
        loginConSonido: String?,
    ): EstadoMosaico {
        val login = loginConSonido?.takeIf { actual.buscarPorLogin(it) != null }
        return actual.copy(
            principal = actual.principal?.let { it.copy(tieneSonido = it.login == login) },
            secundarios = actual.secundarios.map { it.copy(tieneSonido = it.login == login) },
            loginConSonido = login,
        )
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
            .distinctBy { it.login.trim().lowercase() }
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
