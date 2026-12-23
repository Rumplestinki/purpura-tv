package dev.purpura.tv.datos.auth

import android.os.SystemClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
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
    // Desde el arranque del aparato: cambiar la hora de la tele no altera la caducidad.
    private val ahoraMs: () -> Long = { SystemClock.elapsedRealtime() },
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

    // Bajo bloqueoSesion: lo guardado viene de un inicio de sesión que aún se puede cancelar.
    private var inicioSinConfirmar = false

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
        seguirReintentando(intentarMarcado(generacion, epoca), generacion, epoca)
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
        val tokens = try {
            withContext(dispatcherIo) { almacen.leer() }
        } catch (_: AlmacenNoDisponibleException) {
            return ResultadoIntento.SinAlmacen
        }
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

            ResultadoValidacion.Invalido -> refrescarAlRestaurar(tokens.access, generacion, epoca)
            is ResultadoValidacion.Error -> ResultadoIntento.SinRed
        }
    }

    private suspend fun refrescarAlRestaurar(
        accesoRechazado: String,
        generacion: Long,
        epoca: Long,
    ): ResultadoIntento {
        if (clientId.isBlank()) {
            publicar(generacion, epoca) { _estado.value = EstadoSesion.Error(mensajeFaltaClientId) }
            return ResultadoIntento.Terminado
        }
        val renovacion = try {
            mutexToken.withLock { renovarSiSigueRechazado(accesoRechazado, generacion) }
        } catch (_: AlmacenNoDisponibleException) {
            return ResultadoIntento.SinAlmacen
        }
        return when (renovacion) {
            is ResultadoRenovacion.Renovado -> validarTrasRefrescar(renovacion.acceso, generacion, epoca)
            ResultadoRenovacion.SinSesion -> ResultadoIntento.Terminado
            ResultadoRenovacion.NoDisponible -> ResultadoIntento.SinRed
        }
    }

    private suspend fun validarTrasRefrescar(
        acceso: String,
        generacion: Long,
        epoca: Long,
    ): ResultadoIntento = when (val validacion = cliente.validar(acceso)) {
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

    private fun publicarConectado(validacion: ResultadoValidacion.Valido, generacion: Long, epoca: Long) {
        publicar(generacion, epoca) {
            inicioSinConfirmar = false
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

    private fun seguirReintentando(resultado: ResultadoIntento, generacion: Long, epoca: Long) {
        if (resultado == ResultadoIntento.Terminado) return
        if (registrarFallo(resultado, generacion, epoca)) lanzarBucle(generacion, epoca)
    }

    // Cuenta el fallo; desde el tercero lo enseña y ya no vuelve a Restaurando. Si lo que falla es
    // el almacén se usa Error, que deja iniciar sesión de nuevo; los tokens guardados no se tocan.
    private fun registrarFallo(resultado: ResultadoIntento, generacion: Long, epoca: Long): Boolean =
        publicar(generacion, epoca) {
            intentosFallidos++
            if (intentosFallidos >= FALLOS_ANTES_DE_SIN_CONEXION) {
                _estado.value = if (resultado == ResultadoIntento.SinAlmacen) {
                    EstadoSesion.Error(MENSAJE_ALMACEN_NO_DISPONIBLE)
                } else {
                    EstadoSesion.SinConexion
                }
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
                val resultado = intentarMarcado(generacion, epoca)
                if (resultado == ResultadoIntento.Terminado) return@launch
                if (!registrarFallo(resultado, generacion, epoca)) return@launch
            }
        }
        synchronized(bloqueoTrabajo) { trabajoRestauracion = trabajo }
    }

    fun iniciarSesion(): Job {
        cancelarTrabajoActual()
        val epoca = nuevaEpocaRestauracion()
        val generacion = synchronized(bloqueoSesion) {
            _estado.value = if (clientId.isBlank()) {
                EstadoSesion.Error(mensajeFaltaClientId)
            } else {
                EstadoSesion.PidiendoCodigo
            }
            ++generacionSesion
        }
        if (clientId.isBlank()) return CompletableDeferred(Unit)

        val nuevoTrabajo = scope.launch {
            ejecutarInicioSesion(generacion, epoca)
        }
        synchronized(bloqueoTrabajo) {
            trabajoInicio = nuevoTrabajo
        }
        return nuevoTrabajo
    }

    /** Si Twitch ya había aprobado y los tokens se guardaron, cancelar también los borra. */
    fun cancelarInicio() {
        cancelarTrabajoActual()
        synchronized(bloqueoSesion) {
            val actual = _estado.value
            if (actual !is EstadoSesion.EsperandoAprobacion && actual !is EstadoSesion.PidiendoCodigo) return
            if (inicioSinConfirmar) {
                borrarSesion()
            } else {
                generacionSesion++
                _estado.value = EstadoSesion.SinSesion()
            }
        }
    }

    fun cerrarSesion() {
        cancelarTrabajoActual()
        nuevaEpocaRestauracion()
        cancelarTrabajoAmpliacion()
        synchronized(bloqueoSesion) {
            borrarSesion()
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
     * Renueva el token tras un 401; `null` con [estado] aún en Conectado significa que Twitch no
     * contestó, igual que en [tokenVigente]. Si otro ya lo renovó (el guardado difiere de
     * [tokenRechazado]) devuelve ese; si no, usa el refresh token.
     */
    suspend fun renovarToken(tokenRechazado: String): String? = mutexToken.withLock {
        val generacion = synchronized(bloqueoSesion) { generacionSesion }
        try {
            (renovarSiSigueRechazado(tokenRechazado, generacion) as? ResultadoRenovacion.Renovado)?.acceso
        } catch (_: AlmacenNoDisponibleException) {
            null
        }
    }

    suspend fun tokenVigente(): String? = mutexToken.withLock {
        val generacion = synchronized(bloqueoSesion) { generacionSesion }
        val tokens = try {
            withContext(dispatcherIo) { almacen.leer() }
        } catch (_: AlmacenNoDisponibleException) {
            return@withLock null
        }
        if (tokens == null) {
            cerrarSiFaltanLosTokens(generacion)
            return@withLock null
        }
        if (sinCaducar(tokens)) return@withLock tokens.access

        when (val validacion = cliente.validar(tokens.access)) {
            is ResultadoValidacion.Valido -> {
                registrarExpiracion(validacion.expiraEnSeg)
                fijarPermisoEscribir(SCOPE_ESCRIBIR_CHAT in validacion.scopes)
                if (validacion.expiraEnSeg > MARGEN_RENOVACION_SEG || tokens.refresh.isBlank()) {
                    return@withLock tokens.access
                }
                when (val renovacion = refrescarYGuardar(tokens, generacion)) {
                    is ResultadoRenovacion.Renovado -> renovacion.acceso
                    ResultadoRenovacion.SinSesion -> null
                    // Al de ahora aún le quedan unos segundos.
                    ResultadoRenovacion.NoDisponible -> tokens.access
                }
            }

            ResultadoValidacion.Invalido ->
                (refrescarYGuardar(tokens, generacion) as? ResultadoRenovacion.Renovado)?.acceso

            is ResultadoValidacion.Error -> null
        }
    }

    private fun sinCaducar(tokens: Tokens): Boolean =
        tokens.access.isNotBlank() &&
            expiraAccesoEnMs > 0L &&
            ahoraMs() + MARGEN_RENOVACION_MS < expiraAccesoEnMs

    // Con mutexToken tomado. Si otro ya renovó mientras se esperaba, sirve lo que dejó guardado.
    private suspend fun renovarSiSigueRechazado(
        accesoRechazado: String,
        generacion: Long,
    ): ResultadoRenovacion {
        val tokens = withContext(dispatcherIo) { almacen.leer() }
        if (tokens == null) {
            cerrarSiFaltanLosTokens(generacion)
            return ResultadoRenovacion.SinSesion
        }
        if (tokens.access.isNotBlank() && tokens.access != accesoRechazado) {
            return ResultadoRenovacion.Renovado(tokens.access)
        }
        return refrescarYGuardar(tokens, generacion)
    }

    /**
     * Único sitio que gasta el refresh token; se llama con [mutexToken] tomado. No se puede
     * cancelar a medias: Twitch invalida el anterior al contestar, así que quien pidió el token
     * puede irse, pero la respuesta se guarda igual.
     */
    private suspend fun refrescarYGuardar(tokens: Tokens, generacion: Long): ResultadoRenovacion {
        if (tokens.refresh.isBlank()) {
            invalidarSiSesionVigente(generacion)
            return ResultadoRenovacion.SinSesion
        }
        if (clientId.isBlank()) return ResultadoRenovacion.NoDisponible

        return withContext(NonCancellable) {
            when (val refresco = cliente.refrescar(tokens.refresh)) {
                is ResultadoAutorizacion.Autorizado -> {
                    val vigente = withContext(dispatcherIo) {
                        guardarSiSesionVigente(refresco.tokens, generacion)
                    }
                    if (vigente) {
                        fijarPermisoDeRefresco(refresco.tokens)
                        ResultadoRenovacion.Renovado(refresco.tokens.access)
                    } else {
                        ResultadoRenovacion.SinSesion
                    }
                }

                ResultadoAutorizacion.SesionInvalida,
                ResultadoAutorizacion.Expirado,
                ResultadoAutorizacion.Denegado,
                -> {
                    invalidarSiSesionVigente(generacion)
                    ResultadoRenovacion.SinSesion
                }

                is ResultadoAutorizacion.Error -> ResultadoRenovacion.NoDisponible
            }
        }
    }

    private suspend fun ejecutarInicioSesion(generacion: Long, epoca: Long) {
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
        val nuevoEstado = when (inicio) {
            null -> EstadoSesion.Error(MENSAJE_SIN_RESPUESTA_CODIGO)
            is ResultadoInicio.Error -> EstadoSesion.Error(inicio.mensaje)
            is CodigoDispositivo -> EstadoSesion.EsperandoAprobacion(
                codigoUsuario = inicio.userCode,
                urlVerificacion = inicio.verificationUri,
                expiraEnSeg = inicio.expiraEnSeg,
            )
        }
        val vigente = publicar(generacion, epoca) { _estado.value = nuevoEstado }
        if (vigente && inicio is CodigoDispositivo) esperarAprobacion(inicio, generacion, epoca)
    }

    private suspend fun esperarAprobacion(codigo: CodigoDispositivo, generacion: Long, epoca: Long) {
        val nuevoEstado = when (val autorizacion = cliente.esperarAutorizacion(codigo)) {
            is ResultadoAutorizacion.Autorizado -> {
                val vigente = withContext(dispatcherIo) {
                    guardarSiSesionVigente(autorizacion.tokens, generacion) { inicioSinConfirmar = true }
                }
                if (vigente) validarYConectar(autorizacion.tokens, generacion, epoca)
                return
            }

            ResultadoAutorizacion.Expirado -> EstadoSesion.SinSesion(MENSAJE_CODIGO_EXPIRADO)
            ResultadoAutorizacion.Denegado -> EstadoSesion.SinSesion(MENSAJE_AUTORIZACION_DENEGADA)
            ResultadoAutorizacion.SesionInvalida -> EstadoSesion.SinSesion(MENSAJE_SESION_INVALIDA)
            is ResultadoAutorizacion.Error -> EstadoSesion.Error(autorizacion.mensaje)
        }
        publicar(generacion, epoca) { _estado.value = nuevoEstado }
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

        mutexToken.withLock {
            currentCoroutineContext().ensureActive()
            withContext(dispatcherIo) {
                guardarSiSesionVigente(tokens, generacion) { publicarAmpliacion(validacion) }
            }
        }
    }

    // Bajo bloqueoSesion, junto al guardado de los tokens ampliados.
    private fun publicarAmpliacion(validacion: ResultadoValidacion.Valido) {
        registrarExpiracion(validacion.expiraEnSeg)
        _estado.update {
            if (it is EstadoSesion.Conectado && it.userId == validacion.userId) {
                it.copy(puedeEscribir = true)
            } else {
                it
            }
        }
        _estadoAmpliacion.value = EstadoAmpliacion.Concedida
    }

    /**
     * Guarda [tokens] solo si la sesión no se cerró desde que empezó la operación
     * ([generacion]) y devuelve si seguía vigente; cerrarSesion y este método se excluyen con
     * [bloqueoSesion], así una respuesta tardía nunca resucita tokens borrados. [alGuardar] se
     * ejecuta en el mismo bloqueo.
     *
     * Que el disco falle no cambia el resultado: los tokens de antes ya no valen y el almacén
     * mantiene los nuevos en memoria y vuelve a intentar escribirlos.
     */
    private fun guardarSiSesionVigente(
        tokens: Tokens,
        generacion: Long,
        alGuardar: () -> Unit = {},
    ): Boolean = synchronized(bloqueoSesion) {
        if (generacion != generacionSesion) return@synchronized false
        almacen.guardar(tokens)
        registrarExpiracion(tokens.expiraEnSeg)
        alGuardar()
        true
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

    private suspend fun validarYConectar(tokens: Tokens, generacion: Long, epoca: Long) {
        when (val validacion = cliente.validar(tokens.access)) {
            is ResultadoValidacion.Valido -> publicarConectado(validacion, generacion, epoca)
            ResultadoValidacion.Invalido -> invalidarSiSesionVigente(generacion, MENSAJE_SESION_INVALIDA)

            // Twitch ya aprobó y los tokens están guardados: se sigue como al arrancar sin red.
            is ResultadoValidacion.Error -> {
                publicar(generacion, epoca) {
                    inicioSinConfirmar = false
                    intentosFallidos = 0
                    _estado.value = EstadoSesion.Restaurando
                }
                seguirReintentando(ResultadoIntento.SinRed, generacion, epoca)
            }
        }
    }

    // Solo borra si la sesión no cambió desde [generacion]: no pisa una sesión recién iniciada.
    private suspend fun invalidarSiSesionVigente(generacion: Long, mensaje: String? = null) {
        withContext(dispatcherIo) {
            synchronized(bloqueoSesion) {
                if (generacion == generacionSesion) borrarSesion(mensaje)
            }
        }
    }

    // Conectado sin nada guardado no se arregla reintentando: que la interfaz pida entrar de nuevo.
    private fun cerrarSiFaltanLosTokens(generacion: Long) {
        synchronized(bloqueoSesion) {
            if (generacion == generacionSesion && _estado.value is EstadoSesion.Conectado) borrarSesion()
        }
    }

    // Siempre bajo bloqueoSesion.
    private fun borrarSesion(mensaje: String? = null) {
        generacionSesion++
        expiraAccesoEnMs = 0L
        inicioSinConfirmar = false
        almacen.borrar()
        _estado.value = EstadoSesion.SinSesion(mensaje)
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

    private enum class ResultadoIntento { Terminado, SinRed, SinAlmacen }

    private sealed interface ResultadoRenovacion {
        class Renovado(val acceso: String) : ResultadoRenovacion
        data object SinSesion : ResultadoRenovacion

        /** Twitch no contestó: los tokens guardados se conservan. */
        data object NoDisponible : ResultadoRenovacion
    }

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
        const val MENSAJE_ALMACEN_NO_DISPONIBLE =
            "Ahora no se puede leer la sesión guardada; lo seguimos intentando. También puedes iniciar sesión de nuevo."
        private const val FALLOS_ANTES_DE_SIN_CONEXION = 3
        private val ESPERAS_REINTENTO_MS = longArrayOf(2_000L, 4_000L, 8_000L, 15_000L, 30_000L)

        /** Espera tras [fallos] intentos fallidos seguidos: 2, 4, 8, 15 y luego 30 s. */
        internal fun esperaReintento(fallos: Int): Long =
            ESPERAS_REINTENTO_MS[(fallos - 1).coerceIn(0, ESPERAS_REINTENTO_MS.lastIndex)]

        private const val MARGEN_RENOVACION_SEG = 60
        private const val MARGEN_RENOVACION_MS = MARGEN_RENOVACION_SEG * 1_000L
    }
}
