package dev.purpura.tv.datos.busqueda

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.helix.CanalBusqueda
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.PaginaCanalesBusqueda
import dev.purpura.tv.datos.helix.PaginaCategorias
import dev.purpura.tv.datos.helix.ResultadoHelix
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

sealed interface ResultadoBusqueda {
    data class Ok(
        val canales: List<CanalBusqueda>,
        val categorias: List<Categoria>,
    ) : ResultadoBusqueda

    data object SinSesion : ResultadoBusqueda
    data object SesionCaducada : ResultadoBusqueda
    data class Error(val mensaje: String) : ResultadoBusqueda
}

internal interface ProveedorSesionBusqueda {
    val estadoActual: EstadoSesion
    suspend fun tokenVigente(): String?
    suspend fun renovarToken(tokenRechazado: String): String?
}

internal interface FuenteBusquedaHelix {
    suspend fun buscarCanales(
        accessToken: String,
        consulta: String,
        cursor: String? = null,
        soloEnVivo: Boolean = false,
    ): ResultadoHelix<PaginaCanalesBusqueda>

    suspend fun buscarCategorias(
        accessToken: String,
        consulta: String,
        cursor: String? = null,
    ): ResultadoHelix<PaginaCategorias>
}

class RepositorioBusqueda internal constructor(
    private val proveedorSesion: ProveedorSesionBusqueda,
    private val fuenteHelix: FuenteBusquedaHelix,
    private val mensajeError: String = MENSAJE_ERROR_GENERICO,
    private val mensajeLimiteExcedido: String = MENSAJE_LIMITE_EXCEDIDO,
) {

    constructor(
        gestorSesion: GestorSesion,
        clienteHelix: ClienteHelix,
        mensajeError: String = MENSAJE_ERROR_GENERICO,
        mensajeLimiteExcedido: String = MENSAJE_LIMITE_EXCEDIDO,
    ) : this(
        proveedorSesion = object : ProveedorSesionBusqueda {
            override val estadoActual: EstadoSesion
                get() = gestorSesion.estado.value

            override suspend fun tokenVigente(): String? = gestorSesion.tokenVigente()

            override suspend fun renovarToken(tokenRechazado: String): String? =
                gestorSesion.renovarToken(tokenRechazado)
        },
        fuenteHelix = object : FuenteBusquedaHelix {
            override suspend fun buscarCanales(
                accessToken: String,
                consulta: String,
                cursor: String?,
                soloEnVivo: Boolean,
            ): ResultadoHelix<PaginaCanalesBusqueda> = clienteHelix.buscarCanales(
                accessToken = accessToken,
                consulta = consulta,
                cursor = cursor,
                soloEnVivo = soloEnVivo,
            )

            override suspend fun buscarCategorias(
                accessToken: String,
                consulta: String,
                cursor: String?,
            ): ResultadoHelix<PaginaCategorias> = clienteHelix.buscarCategorias(
                accessToken = accessToken,
                consulta = consulta,
                cursor = cursor,
            )
        },
        mensajeError = mensajeError,
        mensajeLimiteExcedido = mensajeLimiteExcedido,
    )

    suspend fun buscar(consulta: String): ResultadoBusqueda {
        if (proveedorSesion.estadoActual !is EstadoSesion.Conectado) {
            return ResultadoBusqueda.SinSesion
        }

        val consultaLimpia = consulta.trim()
        val tokenInicial = proveedorSesion.tokenVigente()
        if (tokenInicial.isNullOrBlank()) {
            return sinToken()
        }

        var resCanales: ResultadoHelix<PaginaCanalesBusqueda>
        var resCategorias: ResultadoHelix<PaginaCategorias>

        coroutineScope {
            val canalesDeferred = async {
                fuenteHelix.buscarCanales(accessToken = tokenInicial, consulta = consultaLimpia)
            }
            val categoriasDeferred = async {
                fuenteHelix.buscarCategorias(accessToken = tokenInicial, consulta = consultaLimpia)
            }
            resCanales = canalesDeferred.await()
            resCategorias = categoriasDeferred.await()
        }

        if (resCanales is ResultadoHelix.NoAutorizado || resCategorias is ResultadoHelix.NoAutorizado) {
            val tokenRenovado = proveedorSesion.renovarToken(tokenInicial)
            if (tokenRenovado.isNullOrBlank()) {
                return sinToken()
            }
            coroutineScope {
                val canalesDeferred = if (resCanales is ResultadoHelix.NoAutorizado) {
                    async {
                        fuenteHelix.buscarCanales(accessToken = tokenRenovado, consulta = consultaLimpia)
                    }
                } else {
                    null
                }
                val categoriasDeferred = if (resCategorias is ResultadoHelix.NoAutorizado) {
                    async {
                        fuenteHelix.buscarCategorias(accessToken = tokenRenovado, consulta = consultaLimpia)
                    }
                } else {
                    null
                }
                if (canalesDeferred != null) {
                    resCanales = canalesDeferred.await()
                }
                if (categoriasDeferred != null) {
                    resCategorias = categoriasDeferred.await()
                }
            }
        }

        if (resCanales is ResultadoHelix.NoAutorizado && resCategorias is ResultadoHelix.NoAutorizado) {
            return ResultadoBusqueda.SesionCaducada
        }

        val canalesOk = (resCanales as? ResultadoHelix.Ok)?.datos?.canales
        val categoriasOk = (resCategorias as? ResultadoHelix.Ok)?.datos?.categorias
        val algunaFallo = canalesOk == null || categoriasOk == null
        val hayResultados = !canalesOk.isNullOrEmpty() || !categoriasOk.isNullOrEmpty()
        // Si una petición falló y la otra vino vacía no se puede afirmar que no hay resultados.
        if ((canalesOk != null || categoriasOk != null) && (hayResultados || !algunaFallo)) {
            val canalesOrdenados = canalesOk.orEmpty()
                .distinctBy { it.login.lowercase() }
                .sortedByDescending { it.enVivo }
            val categoriasUnicas = categoriasOk.orEmpty()
                .distinctBy { it.id }
            return ResultadoBusqueda.Ok(
                canales = canalesOrdenados,
                categorias = categoriasUnicas,
            )
        }

        return if (resCanales is ResultadoHelix.LimiteExcedido || resCategorias is ResultadoHelix.LimiteExcedido) {
            ResultadoBusqueda.Error(mensajeLimiteExcedido)
        } else {
            ResultadoBusqueda.Error(mensajeError)
        }
    }

    // Sin token pero con la sesión abierta: Twitch no contestó, no es que haya caducado.
    private fun sinToken(): ResultadoBusqueda =
        if (proveedorSesion.estadoActual is EstadoSesion.Conectado) {
            ResultadoBusqueda.Error(mensajeError)
        } else {
            ResultadoBusqueda.SesionCaducada
        }

    suspend fun buscarCanalesEnVivo(consulta: String): ResultadoBusqueda {
        if (proveedorSesion.estadoActual !is EstadoSesion.Conectado) {
            return ResultadoBusqueda.SinSesion
        }

        val consultaLimpia = consulta.trim()
        val tokenInicial = proveedorSesion.tokenVigente()
        if (tokenInicial.isNullOrBlank()) {
            return sinToken()
        }

        var resCanales = fuenteHelix.buscarCanales(
            accessToken = tokenInicial,
            consulta = consultaLimpia,
            soloEnVivo = true,
        )

        if (resCanales is ResultadoHelix.NoAutorizado) {
            val tokenRenovado = proveedorSesion.renovarToken(tokenInicial)
            if (tokenRenovado.isNullOrBlank()) {
                return sinToken()
            }
            resCanales = fuenteHelix.buscarCanales(
                accessToken = tokenRenovado,
                consulta = consultaLimpia,
                soloEnVivo = true,
            )
        }

        return when (val resultado = resCanales) {
            is ResultadoHelix.Ok -> ResultadoBusqueda.Ok(
                canales = resultado.datos.canales
                    .distinctBy { it.login.lowercase() }
                    .sortedByDescending { it.enVivo },
                categorias = emptyList(),
            )
            ResultadoHelix.NoAutorizado -> ResultadoBusqueda.SesionCaducada
            is ResultadoHelix.LimiteExcedido -> ResultadoBusqueda.Error(mensajeLimiteExcedido)
            is ResultadoHelix.Error -> ResultadoBusqueda.Error(mensajeError)
        }
    }

    companion object {
        const val MENSAJE_ERROR_GENERICO = "No se pudo completar la búsqueda. Inténtalo de nuevo."
        const val MENSAJE_LIMITE_EXCEDIDO =
            "Twitch está limitando las peticiones. Inténtalo en unos momentos."
    }
}
