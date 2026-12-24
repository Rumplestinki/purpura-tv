package dev.purpura.tv.datos.portada

import dev.purpura.tv.datos.auth.EstadoSesion
import dev.purpura.tv.datos.auth.GestorSesion
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.ClienteHelix
import dev.purpura.tv.datos.helix.ClipConIdioma
import dev.purpura.tv.datos.helix.FiltrosDirectos
import dev.purpura.tv.datos.helix.PaginaCategorias
import dev.purpura.tv.datos.helix.PaginaDirectos
import dev.purpura.tv.datos.helix.ResultadoHelix
import dev.purpura.tv.datos.helix.categoriasPorIdONombre
import dev.purpura.tv.datos.helix.clipsConIdioma
import dev.purpura.tv.datos.helix.directosFiltrados
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.perfiles.PerfilesCanales
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.Locale
import kotlin.coroutines.CoroutineContext

/**
 * Las filas de Inicio. La primera carga se publica por partes en [estado], de arriba abajo; un
 * refresco cambia el contenido de golpe, sin mover las filas.
 *
 * [contexto] no debe usar más de un hilo a la vez.
 */
class RepositorioPortada internal constructor(
    private val sesion: ProveedorSesionPortada,
    private val fuente: FuentePortadaHelix,
    private val perfiles: PerfilesCanales,
    private val contexto: CoroutineContext = Dispatchers.Default.limitedParallelism(1),
    private val regionDeZona: () -> String? = ::regionDeZonaHoraria,
    private val locale: () -> Locale = { Locale.getDefault() },
    private val ahoraMs: () -> Long = { System.currentTimeMillis() },
) {

    constructor(gestorSesion: GestorSesion, clienteHelix: ClienteHelix) : this(
        sesion = SesionDeGestor(gestorSesion),
        fuente = FuenteDeCliente(clienteHelix),
        perfiles = clienteHelix.perfiles,
    )

    private val _estado = MutableStateFlow<EstadoPortada>(EstadoPortada.Cargando)
    val estado: StateFlow<EstadoPortada> = _estado.asStateFlow()

    // Lo de abajo solo se toca con el candado.
    private val candado = Mutex()
    private val memoria = MemoriaCategorias()
    private var cuenta: String? = null
    private var cargadaEnMs: Long? = null

    /**
     * Carga o refresca la portada y vuelve al terminar. Con menos de [VIGENCIA_MS] no pide nada. Si se
     * cancela, queda lo que ya se había publicado.
     *
     * @param seguidos los canales seguidos que están en vivo ahora, de `RepositorioDirectos`.
     */
    suspend fun cargar(seguidos: List<Directo>) = candado.withLock {
        withContext(contexto) {
            val usuario = usuarioActual()
            if (usuario == null) {
                olvidar(EstadoPortada.SinSesion)
                return@withContext
            }
            if (usuario != cuenta) {
                olvidar(EstadoPortada.Cargando)
                cuenta = usuario
            }
            val previa = (_estado.value as? EstadoPortada.Lista)?.portada
            if (previa != null && estaVigente()) return@withContext
            if (previa == null) _estado.value = EstadoPortada.Cargando
            cargadaEnMs = null

            val token = sesion.tokenVigente()
            if (token.isNullOrBlank()) {
                terminar(previa, corteSinToken(sesion))
                return@withContext
            }
            try {
                cargarConToken(token, seguidos, previa)
            } finally {
                dejarDeEsperarFilas()
            }
        }
    }

    private suspend fun cargarConToken(token: String, seguidos: List<Directo>, previa: Portada?) {
        val peticiones = PeticionesPortada(sesion, token)
        val idiomaSistema = locale()
        val nueva = CargaPortada(
            peticiones = peticiones,
            fuente = fuente,
            perfiles = perfiles,
            memoria = memoria,
            datos = DatosCarga(
                seguidos = seguidos,
                idioma = idiomaTwitch(idiomaSistema),
                pais = elegirPais(regionDeZona(), idiomaSistema.country),
                categoriasPrevias = previa?.filas.orEmpty()
                    .mapNotNull { (it.motivo as? MotivoFila.DeCategoria)?.categoria },
                ahoraMs = ahoraMs(),
            ),
            publicar = { parcial -> if (previa == null) publicarParcial(parcial) },
        ).ejecutar()

        val portada = fusionarPortadas(
            previa = previa,
            nueva = nueva,
            conservar = peticiones.huboFallos,
            seguidos = seguidos.mapTo(HashSet()) { it.clave },
        )
        terminar(portada, peticiones.corte)
    }

    private fun publicarParcial(portada: Portada) {
        if (!portada.estaVacia && usuarioActual() == cuenta) {
            _estado.value = EstadoPortada.Lista(portada, faltanFilas = true)
        }
    }

    private fun terminar(portada: Portada?, corte: Corte?) {
        when {
            corte == Corte.SESION_CADUCADA -> olvidar(EstadoPortada.SesionCaducada)
            usuarioActual() != cuenta -> olvidar(EstadoPortada.SinSesion)
            portada == null || portada.estaVacia -> _estado.value = EstadoPortada.Error(
                if (corte == Corte.LIMITE) FalloPortada.LIMITE_EXCEDIDO else FalloPortada.SIN_RESPUESTA,
            )
            else -> {
                _estado.value = EstadoPortada.Lista(portada, faltanFilas = false)
                // Si se cortó a medias, la próxima vez se intenta de nuevo sin esperar.
                if (corte == null) cargadaEnMs = ahoraMs()
            }
        }
    }

    private fun dejarDeEsperarFilas() {
        val lista = _estado.value as? EstadoPortada.Lista ?: return
        if (lista.faltanFilas) _estado.value = lista.copy(faltanFilas = false)
    }

    private fun olvidar(estadoNuevo: EstadoPortada) {
        cuenta = null
        cargadaEnMs = null
        _estado.value = estadoNuevo
    }

    private fun usuarioActual(): String? = (sesion.estadoActual as? EstadoSesion.Conectado)?.userId

    private fun estaVigente(): Boolean = cargadaEnMs?.let { ahoraMs() - it in 0 until VIGENCIA_MS } ?: false

    companion object {
        const val VIGENCIA_MS = 5 * 60_000L
    }
}

private class SesionDeGestor(private val gestorSesion: GestorSesion) : ProveedorSesionPortada {
    override val estadoActual: EstadoSesion get() = gestorSesion.estado.value
    override suspend fun tokenVigente(): String? = gestorSesion.tokenVigente()
    override suspend fun renovarToken(tokenRechazado: String): String? = gestorSesion.renovarToken(tokenRechazado)
}

private class FuenteDeCliente(private val cliente: ClienteHelix) : FuentePortadaHelix {
    override suspend fun directos(
        accessToken: String,
        filtros: FiltrosDirectos,
        cursor: String?,
    ): ResultadoHelix<PaginaDirectos> = cliente.directosFiltrados(accessToken, filtros, cursor)

    override suspend fun categoriasTop(accessToken: String): ResultadoHelix<PaginaCategorias> =
        cliente.categoriasTop(accessToken)

    override suspend fun categorias(
        accessToken: String,
        ids: List<String>,
        nombres: List<String>,
    ): ResultadoHelix<List<Categoria>> = cliente.categoriasPorIdONombre(accessToken, ids, nombres)

    override suspend fun clips(
        accessToken: String,
        idCategoria: String,
        desde: Instant,
        hasta: Instant,
    ): ResultadoHelix<List<ClipConIdioma>> = cliente.clipsConIdioma(accessToken, idCategoria, desde, hasta)
}
