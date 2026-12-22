package dev.purpura.tv.datos.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class GestorSesion(
    private val cliente: ClienteDeviceCode,
    private val almacen: AlmacenTokens,
    private val clientId: String,
    private val scope: CoroutineScope,
    private val scopes: List<String> = SCOPES_POR_DEFECTO,
    private val dispatcherIo: CoroutineDispatcher = Dispatchers.IO,
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
    private val mensajeFaltaClientId: String = MENSAJE_FALTA_CLIENT_ID,
) {

    private val _estado = MutableStateFlow<EstadoSesion>(EstadoSesion.Restaurando)
    val estado: StateFlow<EstadoSesion> = _estado.asStateFlow()

    private val mutexToken = Mutex()
    private val bloqueoTrabajo = Any()

    @Volatile
    private var expiraAccesoEnMs: Long = 0L

    private var trabajoInicio: Job? = null

    suspend fun restaurar() {
        _estado.value = EstadoSesion.Restaurando
        val tokens = withContext(dispatcherIo) { almacen.leer() }
        if (tokens == null) {
            expiraAccesoEnMs = 0L
            _estado.value = EstadoSesion.SinSesion()
            return
        }

        when (val validacion = cliente.validar(tokens.access)) {
            is ResultadoValidacion.Valido -> {
                registrarExpiracion(validacion.expiraEnSeg)
                _estado.value = EstadoSesion.Conectado(
                    login = validacion.login,
                    userId = validacion.userId,
                )
            }

            ResultadoValidacion.Invalido -> {
                if (tokens.refresh.isBlank()) {
                    limpiarTokensLocales()
                    _estado.value = EstadoSesion.SinSesion()
                    return
                }
                if (clientId.isBlank()) {
                    _estado.value = EstadoSesion.Error(mensajeFaltaClientId)
                    return
                }
                when (val refresco = cliente.refrescar(tokens.refresh)) {
                    is ResultadoAutorizacion.Autorizado -> {
                        val guardado = withContext(dispatcherIo) { almacen.guardar(refresco.tokens) }
                        if (!guardado) {
                            _estado.value = EstadoSesion.Error(MENSAJE_ERROR_GUARDAR)
                            return
                        }
                        validarYConectar(refresco.tokens)
                    }

                    ResultadoAutorizacion.SesionInvalida,
                    ResultadoAutorizacion.Expirado,
                    ResultadoAutorizacion.Denegado,
                    -> {
                        limpiarTokensLocales()
                        _estado.value = EstadoSesion.SinSesion()
                    }

                    is ResultadoAutorizacion.Error -> {
                        _estado.value = EstadoSesion.Error(refresco.mensaje)
                    }
                }
            }

            is ResultadoValidacion.Error -> {
                _estado.value = EstadoSesion.Error(validacion.mensaje)
            }
        }
    }

    fun iniciarSesion(): Job {
        cancelarTrabajoActual()
        if (clientId.isBlank()) {
            _estado.value = EstadoSesion.Error(mensajeFaltaClientId)
            return CompletableDeferred(Unit)
        }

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
        if (_estado.value is EstadoSesion.EsperandoAprobacion) {
            _estado.value = EstadoSesion.SinSesion()
        }
    }

    fun cerrarSesion() {
        cancelarTrabajoActual()
        expiraAccesoEnMs = 0L
        almacen.borrar()
        _estado.value = EstadoSesion.SinSesion()
    }

    suspend fun tokenVigente(): String? = mutexToken.withLock {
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
                    if (validacion.expiraEnSeg > MARGEN_RENOVACION_SEG) {
                        return@withLock tokens.access
                    }
                    if (tokens.refresh.isNotBlank() && clientId.isNotBlank()) {
                        when (val refresco = cliente.refrescar(tokens.refresh)) {
                            is ResultadoAutorizacion.Autorizado -> {
                                val guardado = withContext(dispatcherIo) {
                                    almacen.guardar(refresco.tokens)
                                }
                                if (guardado) {
                                    registrarExpiracion(refresco.tokens.expiraEnSeg)
                                    return@withLock refresco.tokens.access
                                }
                            }

                            ResultadoAutorizacion.SesionInvalida -> {
                                limpiarTokensLocales()
                                _estado.value = EstadoSesion.SinSesion()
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
                val guardado = withContext(dispatcherIo) { almacen.guardar(refresco.tokens) }
                if (!guardado) return@withLock null
                registrarExpiracion(refresco.tokens.expiraEnSeg)
                refresco.tokens.access
            }

            ResultadoAutorizacion.SesionInvalida -> {
                limpiarTokensLocales()
                _estado.value = EstadoSesion.SinSesion()
                null
            }

            else -> null
        }
    }

    private suspend fun ejecutarInicioSesion() {
        when (val inicio = cliente.iniciar(scopes)) {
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

    private suspend fun validarYConectar(tokens: Tokens) {
        when (val validacion = cliente.validar(tokens.access)) {
            is ResultadoValidacion.Valido -> {
                registrarExpiracion(validacion.expiraEnSeg)
                _estado.value = EstadoSesion.Conectado(
                    login = validacion.login,
                    userId = validacion.userId,
                )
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

    private suspend fun limpiarTokensLocales() {
        expiraAccesoEnMs = 0L
        withContext(dispatcherIo) {
            almacen.borrar()
        }
    }

    private fun registrarExpiracion(expiraEnSeg: Int) {
        expiraAccesoEnMs = if (expiraEnSeg > 0) {
            ahoraMs() + expiraEnSeg.toLong() * 1_000L
        } else {
            0L
        }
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
        val SCOPES_POR_DEFECTO: List<String> = listOf("user:read:follows", "chat:read", "user:write:chat")
        const val MENSAJE_FALTA_CLIENT_ID = "Falta configurar TWITCH_CLIENT_ID"
        const val MENSAJE_CODIGO_EXPIRADO = "El código ha caducado. Inténtalo de nuevo."
        const val MENSAJE_AUTORIZACION_DENEGADA = "Autorización cancelada o denegada en Twitch."
        const val MENSAJE_SESION_INVALIDA = "La sesión ya no es válida. Inicia sesión de nuevo."
        private const val MENSAJE_ERROR_GUARDAR = "No se pudo guardar la sesión de forma segura."
        private const val MARGEN_RENOVACION_SEG = 60
        private const val MARGEN_RENOVACION_MS = MARGEN_RENOVACION_SEG * 1_000L
    }
}
