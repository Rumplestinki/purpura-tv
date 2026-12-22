package dev.purpura.tv.datos.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class GestorSesion(
    private val cliente: ClienteDeviceCode,
    private val almacen: AlmacenTokens,
    private val clientId: String,
    private val scope: CoroutineScope,
    private val scopes: List<String> = SCOPES_POR_DEFECTO,
    private val dispatcherIo: CoroutineDispatcher = Dispatchers.IO,
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
    private val mensajeFaltaClientId: String = MENSAJE_FALTA_CLIENT_ID,
    private val esperaMaxCodigoMs: Long = ESPERA_MAX_CODIGO_MS,
) {

    private val _estado = MutableStateFlow<EstadoSesion>(EstadoSesion.Restaurando)
    val estado: StateFlow<EstadoSesion> = _estado.asStateFlow()

    private val _estadoAmpliacion = MutableStateFlow<EstadoAmpliacion>(EstadoAmpliacion.Inactiva)
    val estadoAmpliacion: StateFlow<EstadoAmpliacion> = _estadoAmpliacion.asStateFlow()

    private val mutexToken = Mutex()
    private val bloqueoTrabajo = Any()

    // Protege generacionSesion y el guardado/borrado de tokens que debe ser atómico con ella.
    private val bloqueoSesion = Any()
    private var generacionSesion = 0L

    @Volatile
    private var expiraAccesoEnMs: Long = 0L

    private var trabajoInicio: Job? = null
    private var trabajoAmpliacion: Job? = null
    private var trabajoRestauracion: Job? = null
    private val señalReintento = Channel<Unit>(Channel.CONFLATED)

    // Bajo bloqueoSesion: hay un intento de restauración en marcha.
    private var intentoEnCurso = false

    // Ambos bajo bloqueoSesion: identifican el bucle de restauración vigente y sus fallos.
    private var epocaRestauracion = 0L
    @Volatile
    private var intentosFallidos = 0

    /**
     * Primer intento de restaurar la sesión guardada. Si Twitch no contesta (red o servidor)
     * los tokens se conservan y un bucle en [scope] sigue intentándolo: ver [esperaReintento].
     */
    suspend fun restaurar() {
        val epoca = nuevaEpocaRestauracion()
        val generacion = synchronized(bloqueoSesion) {
            intentosFallidos = 0
            _estado.value = EstadoSesion.Restaurando
            generacionSesion
        }
        if (intentarMarcado(generacion, epoca) == ResultadoIntento.SinRed) {
            seguirReintentando(generacion, epoca)
        }
    }

    /**
     * Acorta la espera del bucle y reintenta ya. Nunca cancela un intento en marcha: un refresco
     * a medias debe terminar (el refresh token de Twitch solo sirve una vez).
     */
    fun reintentarConexion() {
        val actual = _estado.value
        if (actual !is EstadoSesion.SinConexion && actual !is EstadoSesion.Restaurando) return
        synchronized(bloqueoSesion) {
            if (!intentoEnCurso) señalReintento.trySend(Unit)
        }
    }

    // Marca el intento como en curso y descarta señales viejas, de forma atómica con reintentarConexion.
    private suspend fun intentarMarcado(generacion: Long, epoca: Long): ResultadoIntento {
        synchronized(bloqueoSesion) {
            intentoEnCurso = true
            señalReintento.tryReceive()
        }
        try {
            return intentarRestaurar(generacion, epoca)
        } finally {
            synchronized(bloqueoSesion) { intentoEnCurso = false }
        }
    }

    private suspend fun intentarRestaurar(generacion: Long, epoca: Long): ResultadoIntento {
        val tokens = withContext(dispatcherIo) { almacen.leer() }
        if (tokens == null) {
            publicar(generacion, epoca) {
                expiraAccesoEnMs = 0L
                _estado.value = EstadoSesion.SinSesion()
            }
            return ResultadoIntento.Terminado
        }

        return when (val validacion = cliente.validar(tokens.access)) {
            is ResultadoValidacion.Valido -> {
                publicarConectado(validacion, generacion, epoca)
                ResultadoIntento.Terminado
            }

            ResultadoValidacion.Invalido -> refrescarAlRestaurar(tokens, generacion, epoca)
            is ResultadoValidacion.Error -> ResultadoIntento.SinRed
        }
    }

    private suspend fun refrescarAlRestaurar(
        tokens: Tokens,
        generacion: Long,
        epoca: Long,
    ): ResultadoIntento {
        if (tokens.refresh.isBlank()) {
            invalidarSiSesionVigente(generacion)
            return ResultadoIntento.Terminado
        }
        if (clientId.isBlank()) {
            publicar(generacion, epoca) { _estado.value = EstadoSesion.Error(mensajeFaltaClientId) }
            return ResultadoIntento.Terminado
        }
        return when (val refresco = cliente.refrescar(tokens.refresh)) {
            is ResultadoAutorizacion.Autorizado ->
                validarTrasRefrescar(refresco.tokens, generacion, epoca)

            ResultadoAutorizacion.SesionInvalida,
            ResultadoAutorizacion.Expirado,
            ResultadoAutorizacion.Denegado,
            -> {
                invalidarSiSesionVigente(generacion)
                ResultadoIntento.Terminado
            }

            is ResultadoAutorizacion.Error -> ResultadoIntento.SinRed
        }
    }

    private suspend fun validarTrasRefrescar(
        nuevos: Tokens,
        generacion: Long,
        epoca: Long,
    ): ResultadoIntento {
        val guardado = withContext(dispatcherIo) { guardarSiSesionVigente(nuevos, generacion, null) }
        when (guardado) {
            ResultadoGuardado.Obsoleto -> return ResultadoIntento.Terminado
            ResultadoGuardado.FalloAlmacen -> {
                publicar(generacion, epoca) { _estado.value = EstadoSesion.Error(MENSAJE_ERROR_GUARDAR) }
                return ResultadoIntento.Terminado
            }

            ResultadoGuardado.Guardado -> Unit
        }
        return when (val validacion = cliente.validar(nuevos.access)) {
            is ResultadoValidacion.Valido -> {
                publicarConectado(validacion, generacion, epoca)
                ResultadoIntento.Terminado
            }

            ResultadoValidacion.Invalido -> {
                invalidarSiSesionVigente(generacion, MENSAJE_SESION_INVALIDA)
                ResultadoIntento.Terminado
            }

            // Los tokens nuevos ya están guardados: el siguiente intento los leerá.
            is ResultadoValidacion.Error -> ResultadoIntento.SinRed
        }
    }

    private fun publicarConectado(validacion: ResultadoValidacion.Valido, generacion: Long, epoca: Long) {
        publicar(generacion, epoca) {
            registrarExpiracion(validacion.expiraEnSeg)
            _estado.value = estadoConectado(validacion)
        }
    }

    // Aplica [cambio] solo si ni la sesión ni el bucle de restauración han cambiado.
    private fun publicar(generacion: Long, epoca: Long, cambio: () -> Unit): Boolean =
        synchronized(bloqueoSesion) {
            if (generacion != generacionSesion || epoca != epocaRestauracion) return@synchronized false
            cambio()
            true
        }

    private fun nuevaEpocaRestauracion(): Long {
        val epoca = synchronized(bloqueoSesion) { ++epocaRestauracion }
        val anterior = synchronized(bloqueoTrabajo) {
            val actual = trabajoRestauracion
            trabajoRestauracion = null
            actual
        }
        anterior?.cancel()
        return epoca
    }

    private fun seguirReintentando(generacion: Long, epoca: Long) {
        if (registrarFallo(generacion, epoca)) lanzarBucle(generacion, epoca)
    }

    // Cuenta el fallo; desde el tercero pasa a SinConexion y ya no vuelve a Restaurando.
    private fun registrarFallo(generacion: Long, epoca: Long): Boolean = publicar(generacion, epoca) {
        intentosFallidos++
        if (intentosFallidos > FALLOS_ANTES_DE_SIN_CONEXION - 1) {
            _estado.value = EstadoSesion.SinConexion
        }
    }

    private fun lanzarBucle(generacion: Long, epoca: Long) {
        val trabajo = scope.launch {
            while (true) {
                // La espera termina con el plazo o con la señal de «Reintentar», lo que llegue antes.
                withTimeoutOrNull(esperaReintento(intentosFallidos)) { señalReintento.receive() }
                val vigente = synchronized(bloqueoSesion) {
                    generacion == generacionSesion && epoca == epocaRestauracion
                }
                if (!vigente) return@launch
                if (intentarMarcado(generacion, epoca) == ResultadoIntento.Terminado) return@launch
                if (!registrarFallo(generacion, epoca)) return@launch
            }
        }
        synchronized(bloqueoTrabajo) { trabajoRestauracion = trabajo }
    }

    fun iniciarSesion(): Job {
        cancelarTrabajoActual()
        nuevaEpocaRestauracion()
        synchronized(bloqueoSesion) { generacionSesion++ }
        if (clientId.isBlank()) {
            _estado.value = EstadoSesion.Error(mensajeFaltaClientId)
            return CompletableDeferred(Unit)
        }

        _estado.value = EstadoSesion.PidiendoCodigo
        val nuevoTrabajo = scope.launch {
            ejecutarInicioSesion()
        }
        synchronized(bloqueoTrabajo) {
            trabajoInicio = nuevoTrabajo
        }
        return nuevoTrabajo
    }

    fun cancelarInicio() {
        cancelarTrabajoActual()
        val actual = _estado.value
        if (actual is EstadoSesion.EsperandoAprobacion || actual is EstadoSesion.PidiendoCodigo) {
            _estado.value = EstadoSesion.SinSesion()
        }
    }

    fun cerrarSesion() {
        cancelarTrabajoActual()
        nuevaEpocaRestauracion()
        cancelarTrabajoAmpliacion()
        synchronized(bloqueoSesion) {
            generacionSesion++
            expiraAccesoEnMs = 0L
            almacen.borrar()
            _estado.value = EstadoSesion.SinSesion()
            _estadoAmpliacion.value = EstadoAmpliacion.Inactiva
        }
    }

    /**
     * Pide en Twitch los permisos por defecto (incluido escribir en el chat) sin cerrar la
     * sesión: [estado] sigue en Conectado y los tokens de antes solo se sustituyen si la
     * misma cuenta aprueba con el permiso concedido.
     */
    fun ampliarPermisos(): Job {
        val actual = _estado.value as? EstadoSesion.Conectado ?: return CompletableDeferred(Unit)
        cancelarTrabajoAmpliacion()
        if (clientId.isBlank()) {
            _estadoAmpliacion.value = EstadoAmpliacion.Error(mensajeFaltaClientId)
            return CompletableDeferred(Unit)
        }
        val generacion = synchronized(bloqueoSesion) { generacionSesion }
        val nuevoTrabajo = scope.launch {
            ejecutarAmpliacion(actual.userId, generacion)
        }
        synchronized(bloqueoTrabajo) {
            trabajoAmpliacion = nuevoTrabajo
        }
        return nuevoTrabajo
    }

    fun cancelarAmpliacion() {
        cancelarTrabajoAmpliacion()
        _estadoAmpliacion.value = EstadoAmpliacion.Inactiva
    }

    /**
     * Renueva el token tras un 401. Si otro ya lo renovó (el guardado difiere de
     * [tokenRechazado]) devuelve ese; si no, usa el refresh token.
     */
    suspend fun renovarToken(tokenRechazado: String): String? = mutexToken.withLock {
        val generacion = synchronized(bloqueoSesion) { generacionSesion }
        val tokens = withContext(dispatcherIo) { almacen.leer() } ?: return@withLock null
        if (tokens.access.isNotBlank() && tokens.access != tokenRechazado) {
            return@withLock tokens.access
        }
        if (tokens.refresh.isBlank() || clientId.isBlank()) return@withLock null

        when (val refresco = cliente.refrescar(tokens.refresh)) {
            is ResultadoAutorizacion.Autorizado -> {
                val guardado = withContext(dispatcherIo) {
                    guardarSiSesionVigente(refresco.tokens, generacion, null)
                }
                if (guardado != ResultadoGuardado.Guardado) return@withLock null
                registrarExpiracion(refresco.tokens.expiraEnSeg)
                fijarPermisoDeRefresco(refresco.tokens)
                refresco.tokens.access
            }

            ResultadoAutorizacion.SesionInvalida -> {
                invalidarSiSesionVigente(generacion)
                null
            }

            else -> null
        }
    }

    suspend fun tokenVigente(): String? = mutexToken.withLock {
        val generacion = synchronized(bloqueoSesion) { generacionSesion }
        val tokens = withContext(dispatcherIo) { almacen.leer() } ?: return@withLock null
        if (tokens.access.isNotBlank() &&
            expiraAccesoEnMs > 0L &&
            ahoraMs() + MARGEN_RENOVACION_MS < expiraAccesoEnMs
        ) {
            return@withLock tokens.access
        }

        if (tokens.access.isNotBlank()) {
            when (val validacion = cliente.validar(tokens.access)) {
                is ResultadoValidacion.Valido -> {
                    registrarExpiracion(validacion.expiraEnSeg)
                    fijarPermisoEscribir(SCOPE_ESCRIBIR_CHAT in validacion.scopes)
                    if (validacion.expiraEnSeg > MARGEN_RENOVACION_SEG) {
                        return@withLock tokens.access
                    }
                    if (tokens.refresh.isNotBlank() && clientId.isNotBlank()) {
                        when (val refresco = cliente.refrescar(tokens.refresh)) {
                            is ResultadoAutorizacion.Autorizado -> {
                                val guardado = withContext(dispatcherIo) {
                                    guardarSiSesionVigente(refresco.tokens, generacion, null)
                                }
                                if (guardado == ResultadoGuardado.Guardado) {
                                    registrarExpiracion(refresco.tokens.expiraEnSeg)
                                    fijarPermisoDeRefresco(refresco.tokens)
                                    return@withLock refresco.tokens.access
                                }
                            }

                            ResultadoAutorizacion.SesionInvalida -> {
                                invalidarSiSesionVigente(generacion)
                                return@withLock null
                            }

                            else -> return@withLock tokens.access
                        }
                    }
                    return@withLock tokens.access
                }

                ResultadoValidacion.Invalido -> Unit
                is ResultadoValidacion.Error -> return@withLock null
            }
        }

        if (tokens.refresh.isBlank()) {
            limpiarTokensLocales()
            _estado.value = EstadoSesion.SinSesion()
            return@withLock null
        }
        if (clientId.isBlank()) {
            return@withLock null
        }

        when (val refresco = cliente.refrescar(tokens.refresh)) {
            is ResultadoAutorizacion.Autorizado -> {
                val guardado = withContext(dispatcherIo) {
                    guardarSiSesionVigente(refresco.tokens, generacion, null)
                }
                if (guardado != ResultadoGuardado.Guardado) return@withLock null
                registrarExpiracion(refresco.tokens.expiraEnSeg)
                fijarPermisoDeRefresco(refresco.tokens)
                refresco.tokens.access
            }

            ResultadoAutorizacion.SesionInvalida -> {
                invalidarSiSesionVigente(generacion)
                null
            }

            else -> null
        }
    }

    private suspend fun ejecutarInicioSesion() {
        // El tiempo límite de conexión no cubre el DNS: se acota aquí toda la petición.
        // La petición bloquea un hilo de E/S sin poder cancelarse: se espera aparte (async) para
        // que el límite de tiempo pueda cortar la espera y la respuesta tardía se descarte.
        val peticion = scope.async { cliente.iniciar(scopes) }
        val inicio = try {
            if (esperaMaxCodigoMs > 0) {
                withTimeoutOrNull(esperaMaxCodigoMs) { peticion.await() }
            } else {
                peticion.await()
            }
        } finally {
            peticion.cancel()
        }
        currentCoroutineContext().ensureActive()
        when (inicio) {
            null -> {
                _estado.value = EstadoSesion.Error(MENSAJE_SIN_RESPUESTA_CODIGO)
                return
            }

            is ResultadoInicio.Error -> {
                _estado.value = EstadoSesion.Error(inicio.mensaje)
                return
            }

            is CodigoDispositivo -> {
                _estado.value = EstadoSesion.EsperandoAprobacion(
                    codigoUsuario = inicio.userCode,
                    urlVerificacion = inicio.verificationUri,
                    expiraEnSeg = inicio.expiraEnSeg,
                )

                when (val autorizacion = cliente.esperarAutorizacion(inicio)) {
                    is ResultadoAutorizacion.Autorizado -> {
                        val guardado = withContext(dispatcherIo) {
                            almacen.guardar(autorizacion.tokens)
                        }
                        if (!guardado) {
                            _estado.value = EstadoSesion.Error(MENSAJE_ERROR_GUARDAR)
                            return
                        }
                        validarYConectar(autorizacion.tokens)
                    }

                    ResultadoAutorizacion.Expirado -> {
                        _estado.value = EstadoSesion.SinSesion(mensaje = MENSAJE_CODIGO_EXPIRADO)
                    }

                    ResultadoAutorizacion.Denegado -> {
                        _estado.value = EstadoSesion.SinSesion(
                            mensaje = MENSAJE_AUTORIZACION_DENEGADA,
                        )
                    }

                    ResultadoAutorizacion.SesionInvalida -> {
                        limpiarTokensLocales()
                        _estado.value = EstadoSesion.SinSesion(mensaje = MENSAJE_SESION_INVALIDA)
                    }

                    is ResultadoAutorizacion.Error -> {
                        _estado.value = EstadoSesion.Error(autorizacion.mensaje)
                    }
                }
            }
        }
    }

    private suspend fun ejecutarAmpliacion(userIdActual: String, generacion: Long) {
        when (val inicio = cliente.iniciar(scopes)) {
            is ResultadoInicio.Error -> fallarAmpliacion(inicio.mensaje)
            is CodigoDispositivo -> {
                _estadoAmpliacion.value = EstadoAmpliacion.EsperandoAprobacion(
                    codigoUsuario = inicio.userCode,
                    urlVerificacion = inicio.verificationUri,
                    expiraEnSeg = inicio.expiraEnSeg,
                )
                when (val autorizacion = cliente.esperarAutorizacion(inicio)) {
                    is ResultadoAutorizacion.Autorizado ->
                        completarAmpliacion(autorizacion.tokens, userIdActual, generacion)

                    ResultadoAutorizacion.Expirado -> fallarAmpliacion(MENSAJE_CODIGO_EXPIRADO)
                    ResultadoAutorizacion.Denegado -> fallarAmpliacion(MENSAJE_AUTORIZACION_DENEGADA)
                    ResultadoAutorizacion.SesionInvalida -> fallarAmpliacion(MENSAJE_AMPLIACION_FALLIDA)
                    is ResultadoAutorizacion.Error -> fallarAmpliacion(autorizacion.mensaje)
                }
            }
        }
    }

    private suspend fun completarAmpliacion(tokens: Tokens, userIdActual: String, generacion: Long) {
        val validacion = when (val resultado = cliente.validar(tokens.access)) {
            is ResultadoValidacion.Valido -> resultado
            ResultadoValidacion.Invalido -> return fallarAmpliacion(MENSAJE_AMPLIACION_FALLIDA)
            is ResultadoValidacion.Error -> return fallarAmpliacion(resultado.mensaje)
        }
        if (validacion.userId != userIdActual) return fallarAmpliacion(MENSAJE_OTRA_CUENTA)
        val concedidos = validacion.scopes.ifEmpty { tokens.scopes }
        if (SCOPE_ESCRIBIR_CHAT !in concedidos) return fallarAmpliacion(MENSAJE_PERMISO_NO_CONCEDIDO)

        val resultado = mutexToken.withLock {
            currentCoroutineContext().ensureActive()
            withContext(dispatcherIo) {
                guardarSiSesionVigente(tokens, generacion, validacion)
            }
        }
        if (resultado == ResultadoGuardado.FalloAlmacen) fallarAmpliacion(MENSAJE_ERROR_GUARDAR)
    }

    /**
     * Guarda [tokens] solo si la sesión no se cerró desde que empezó la operación
     * ([generacion]); cerrarSesion y este método se excluyen con [bloqueoSesion], así una
     * respuesta tardía nunca resucita tokens borrados. Con [ampliada] también publica el
     * nuevo estado de la ampliación.
     */
    private fun guardarSiSesionVigente(
        tokens: Tokens,
        generacion: Long,
        ampliada: ResultadoValidacion.Valido?,
    ): ResultadoGuardado = synchronized(bloqueoSesion) {
        if (generacion != generacionSesion) return@synchronized ResultadoGuardado.Obsoleto
        if (!almacen.guardar(tokens)) return@synchronized ResultadoGuardado.FalloAlmacen
        if (ampliada != null) {
            registrarExpiracion(ampliada.expiraEnSeg)
            _estado.update {
                if (it is EstadoSesion.Conectado && it.userId == ampliada.userId) {
                    it.copy(puedeEscribir = true)
                } else {
                    it
                }
            }
            _estadoAmpliacion.value = EstadoAmpliacion.Concedida
        }
        ResultadoGuardado.Guardado
    }

    private suspend fun fallarAmpliacion(mensaje: String) {
        currentCoroutineContext().ensureActive()
        _estadoAmpliacion.value = EstadoAmpliacion.Error(mensaje)
    }

    private fun estadoConectado(validacion: ResultadoValidacion.Valido) = EstadoSesion.Conectado(
        login = validacion.login,
        userId = validacion.userId,
        puedeEscribir = SCOPE_ESCRIBIR_CHAT in validacion.scopes,
    )

    private fun fijarPermisoEscribir(puedeEscribir: Boolean) {
        _estado.update {
            if (it is EstadoSesion.Conectado && it.puedeEscribir != puedeEscribir) {
                it.copy(puedeEscribir = puedeEscribir)
            } else {
                it
            }
        }
    }

    // Un refresh puede no traer scopes: en ese caso no se sabe nada nuevo y se deja como está.
    private fun fijarPermisoDeRefresco(tokens: Tokens) {
        if (tokens.scopes.isNotEmpty()) {
            fijarPermisoEscribir(SCOPE_ESCRIBIR_CHAT in tokens.scopes)
        }
    }

    private suspend fun validarYConectar(tokens: Tokens) {
        when (val validacion = cliente.validar(tokens.access)) {
            is ResultadoValidacion.Valido -> {
                registrarExpiracion(validacion.expiraEnSeg)
                _estado.value = estadoConectado(validacion)
            }

            ResultadoValidacion.Invalido -> {
                limpiarTokensLocales()
                _estado.value = EstadoSesion.SinSesion(mensaje = MENSAJE_SESION_INVALIDA)
            }

            is ResultadoValidacion.Error -> {
                _estado.value = EstadoSesion.Error(validacion.mensaje)
            }
        }
    }

    // Solo borra si la sesión no cambió desde [generacion]: no pisa una sesión recién iniciada.
    private suspend fun invalidarSiSesionVigente(generacion: Long, mensaje: String? = null) {
        withContext(dispatcherIo) {
            synchronized(bloqueoSesion) {
                if (generacion != generacionSesion) return@synchronized
                generacionSesion++
                expiraAccesoEnMs = 0L
                almacen.borrar()
                _estado.value = EstadoSesion.SinSesion(mensaje)
            }
        }
    }

    private suspend fun limpiarTokensLocales() {
        expiraAccesoEnMs = 0L
        withContext(dispatcherIo) {
            synchronized(bloqueoSesion) {
                generacionSesion++
                almacen.borrar()
            }
        }
    }

    private fun registrarExpiracion(expiraEnSeg: Int) {
        expiraAccesoEnMs = if (expiraEnSeg > 0) {
            ahoraMs() + expiraEnSeg.toLong() * 1_000L
        } else {
            0L
        }
    }

    private fun cancelarTrabajoAmpliacion() {
        val anterior = synchronized(bloqueoTrabajo) {
            val actual = trabajoAmpliacion
            trabajoAmpliacion = null
            actual
        }
        anterior?.cancel()
    }

    private enum class ResultadoIntento { Terminado, SinRed }

    private enum class ResultadoGuardado { Guardado, Obsoleto, FalloAlmacen }

    private fun cancelarTrabajoActual() {
        val anterior = synchronized(bloqueoTrabajo) {
            val actual = trabajoInicio
            trabajoInicio = null
            actual
        }
        anterior?.cancel()
    }

    companion object {
        const val SCOPE_ESCRIBIR_CHAT = "user:write:chat"
        val SCOPES_POR_DEFECTO: List<String> = listOf("user:read:follows", "chat:read", SCOPE_ESCRIBIR_CHAT)
        const val MENSAJE_SIN_CONEXION =
            "Sin conexión con Twitch. Revisa la red de la tele; lo seguimos intentando."
        const val MENSAJE_SIN_RESPUESTA_CODIGO = "Error de red al iniciar el flujo de dispositivo"
        const val ESPERA_MAX_CODIGO_MS = 15_000L
        const val MENSAJE_FALTA_CLIENT_ID = "Falta configurar TWITCH_CLIENT_ID"
        const val MENSAJE_CODIGO_EXPIRADO = "El código ha caducado. Inténtalo de nuevo."
        const val MENSAJE_AUTORIZACION_DENEGADA = "Autorización cancelada o denegada en Twitch."
        const val MENSAJE_SESION_INVALIDA = "La sesión ya no es válida. Inicia sesión de nuevo."
        const val MENSAJE_OTRA_CUENTA = "Autoriza con la misma cuenta"
        const val MENSAJE_PERMISO_NO_CONCEDIDO = "No se concedió el permiso para escribir en el chat."
        const val MENSAJE_AMPLIACION_FALLIDA = "No se pudo conceder el permiso. Inténtalo de nuevo."
        private const val MENSAJE_ERROR_GUARDAR = "No se pudo guardar la sesión de forma segura."
        private const val FALLOS_ANTES_DE_SIN_CONEXION = 3
        private val ESPERAS_REINTENTO_MS = longArrayOf(2_000L, 4_000L, 8_000L, 15_000L, 30_000L)

        /** Espera tras [fallos] intentos fallidos seguidos: 2, 4, 8, 15 y luego 30 s. */
        internal fun esperaReintento(fallos: Int): Long =
            ESPERAS_REINTENTO_MS[(fallos - 1).coerceIn(0, ESPERAS_REINTENTO_MS.lastIndex)]

        private const val MARGEN_RENOVACION_SEG = 60
        private const val MARGEN_RENOVACION_MS = MARGEN_RENOVACION_SEG * 1_000L
    }
}
