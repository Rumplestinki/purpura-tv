package dev.purpura.tv.ui.siguiendo

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpura.tv.R
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.helix.formatearSegundosDuracion
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.datos.progreso.ProgresoVod
import dev.purpura.tv.datos.progreso.calcularFraccionProgreso
import dev.purpura.tv.datos.seguidos.CanalSeguidoEnLista
import dev.purpura.tv.datos.seguidos.CategoriaSeguida
import dev.purpura.tv.datos.seguidos.EstadoSeguidos
import dev.purpura.tv.datos.seguidos.ProximoSeguido
import dev.purpura.tv.datos.seguidos.VideoSeguido
import dev.purpura.tv.ui.comun.CanalTarjeta
import dev.purpura.tv.ui.comun.EsqueletoTarjetaDirecto
import dev.purpura.tv.ui.comun.FilaTarjetas
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.TarjetaCategoria
import dev.purpura.tv.ui.comun.TarjetaDirecto
import dev.purpura.tv.ui.comun.TarjetaVideo
import dev.purpura.tv.ui.comun.TituloFila
import kotlinx.coroutines.delay
import java.time.Instant

private const val ID_EN_VIVO = "siguiendo_en_vivo"
private const val ID_CONTINUAR = "siguiendo_continuar"
private const val ID_VIDEOS = "siguiendo_videos"
private const val ID_PROXIMOS = "siguiendo_proximos"
private const val ID_CATEGORIAS = "siguiendo_categorias"

/** Las tarjetas de «Empieza en 8 minutos» se actualizan cada minuto. */
private const val REFRESCO_RELOJ_MS = 60_000L

private fun idDeFila(fila: FilaResumen): String = when (fila) {
    FilaResumen.EN_VIVO -> ID_EN_VIVO
    FilaResumen.CONTINUAR_VIENDO -> ID_CONTINUAR
    FilaResumen.VIDEOS -> ID_VIDEOS
    FilaResumen.PROXIMOS -> ID_PROXIMOS
    FilaResumen.CATEGORIAS -> ID_CATEGORIAS
}

private fun <T> EstadoSeguidos<T>.elementos(): List<T> = (this as? EstadoSeguidos.Lista<T>)?.elementos.orEmpty()

private fun EstadoSeguidos<*>.hayMas(): Boolean = (this as? EstadoSeguidos.Lista<*>)?.hayMas == true

/**
 * Resumen: una fila por cada cosa que tenga algo (en vivo, continuar viendo, videos, próximos
 * directos y categorías) y, en las que tienen más en su pestaña, «Mostrar todo».
 *
 * [enVivo] llega ya ordenado. El foco inicial va a la primera tarjeta de la primera fila.
 */
@Composable
internal fun TabResumen(
    enVivo: List<Directo>,
    progresos: List<ProgresoVod>,
    videos: EstadoSeguidos<VideoSeguido>,
    proximos: EstadoSeguidos<ProximoSeguido>,
    categorias: EstadoSeguidos<CategoriaSeguida>,
    canales: EstadoSeguidos<CanalSeguidoEnLista>,
    memoria: MemoriaFoco,
    estadoLista: LazyListState,
    estadosFilas: Map<FilaResumen, LazyListState>,
    focoInicial: FocusRequester,
    acciones: AccionesSiguiendo,
) {
    val listaVideos = videos.elementos()
    val listaProximos = proximos.elementos()
    val listaCategorias = categorias.elementos()
    val conteo = ConteoResumen(
        enVivo = enVivo.size,
        continuarViendo = progresos.size,
        videos = listaVideos.size,
        proximos = listaProximos.size,
        categorias = listaCategorias.size,
    )
    val filas = remember(conteo) { filasDelResumen(conteo) }

    if (filas.isEmpty()) {
        val situacion = situacionResumen(conteo, canales, videos, proximos)
        SituacionSinFilas(situacion, listOf(canales, videos, proximos), focoInicial, acciones)
        return
    }

    val dimensiones = LocalDimensionesPantalla.current
    val ahora by produceState(initialValue = Instant.now()) {
        while (true) {
            delay(REFRESCO_RELOJ_MS)
            value = Instant.now()
        }
    }
    LazyColumn(
        state = estadoLista,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = dimensiones.margenVertical),
        verticalArrangement = Arrangement.spacedBy(dimensiones.espaciadoSecciones),
    ) {
        filas.forEachIndexed { indice, fila ->
            item(key = "resumen_${fila.name}", contentType = "fila_resumen") {
                val id = idDeFila(fila)
                val focoPropio = remember { FocusRequester() }
                val focoFila = if (indice == 0) focoInicial else focoPropio
                val comunes = DatosFila(id, indice + 1, focoFila, memoria, estadosFilas.getValue(fila))
                when (fila) {
                    FilaResumen.EN_VIVO -> FilaEnVivo(enVivo, comunes, acciones, conAyuda = indice == 0)
                    FilaResumen.CONTINUAR_VIENDO -> FilaContinuar(progresos, comunes, acciones)
                    FilaResumen.VIDEOS -> FilaVideos(listaVideos, videos.hayMas(), comunes, acciones)
                    FilaResumen.PROXIMOS -> FilaProximos(listaProximos, ahora, comunes, acciones)
                    FilaResumen.CATEGORIAS -> FilaCategorias(listaCategorias, comunes, acciones)
                }
            }
        }
    }
}

/** Lo que toda fila de Resumen necesita saber de su sitio en la pantalla. */
private class DatosFila(
    val id: String,
    val orden: Int,
    val focoPrimeraTarjeta: FocusRequester,
    val memoria: MemoriaFoco,
    val estado: LazyListState,
)

@Composable
private fun SituacionSinFilas(
    situacion: SituacionResumen,
    listas: List<EstadoSeguidos<*>>,
    focoInicial: FocusRequester,
    acciones: AccionesSiguiendo,
) {
    when (situacion) {
        SituacionResumen.CARGANDO, SituacionResumen.FILAS -> EsqueletoFilas { EsqueletoTarjetaDirecto() }
        SituacionResumen.ERROR -> EstadoError(
            mensaje = listas.filterIsInstance<EstadoSeguidos.Error>().first().mensaje,
            foco = focoInicial,
            onReintentar = { acciones.onReintentar(PestanaSiguiendo.RESUMEN) },
        )
        SituacionResumen.SESION_CADUCADA -> EstadoSesionCaducada(focoInicial, acciones.onIrAAjustes)
        SituacionResumen.VACIO -> MensajeVacio(stringResource(R.string.siguiendo_vacio_resumen), focoInicial)
    }
}

@Composable
private fun FilaEnVivo(
    enVivo: List<Directo>,
    datos: DatosFila,
    acciones: AccionesSiguiendo,
    conAyuda: Boolean,
) {
    val mostrados = remember(enVivo) { enVivo.take(MAXIMO_POR_FILA_RESUMEN) }
    val destino = destinoMostrarTodo(FilaResumen.EN_VIVO, enVivo.size)
    if (datos.orden == 1) SideEffect { datos.memoria.primera = mostrados.firstOrNull()?.let { UltimaTarjeta(datos.id, it.login) } }
    FilaTarjetas(
        titulo = TituloFila(stringResource(R.string.siguiendo_fila_en_vivo)),
        elementos = mostrados,
        clave = { it.login },
        idFilaFoco = datos.id,
        ordenFilaFoco = datos.orden,
        focoPrimeraTarjeta = datos.focoPrimeraTarjeta,
        textoAyuda = if (conAyuda && acciones.onMantenerDirecto != null) {
            stringResource(R.string.canal_ayuda_mantener_ok)
        } else {
            null
        },
        listState = datos.estado,
        focosTarjetas = datos.memoria.focos(datos.id),
        onTarjetaEnfocada = { datos.memoria.recordar(datos.id, it.login) },
        ultimaClaveInicial = datos.memoria.ultimaDeFila(datos.id),
        onMostrarTodo = destino?.let { { acciones.onMostrarTodo(it) } },
    ) { directo, modificador ->
        TarjetaDirecto(
            directo = directo,
            onClick = { acciones.onClickDirecto(directo) },
            onMantenerOk = acciones.onMantenerDirecto?.let { accion -> { accion(directo) } },
            modifier = modificador,
        )
    }
}

@Composable
private fun FilaContinuar(progresos: List<ProgresoVod>, datos: DatosFila, acciones: AccionesSiguiendo) {
    val mostrados = remember(progresos) { progresos.take(MAXIMO_POR_FILA_RESUMEN) }
    if (datos.orden == 1) SideEffect { datos.memoria.primera = mostrados.firstOrNull()?.let { UltimaTarjeta(datos.id, it.idVod) } }
    FilaTarjetas(
        titulo = TituloFila(stringResource(R.string.siguiendo_fila_continuar)),
        elementos = mostrados,
        clave = { it.idVod },
        idFilaFoco = datos.id,
        ordenFilaFoco = datos.orden,
        focoPrimeraTarjeta = datos.focoPrimeraTarjeta,
        listState = datos.estado,
        focosTarjetas = datos.memoria.focos(datos.id),
        onTarjetaEnfocada = { datos.memoria.recordar(datos.id, it.idVod) },
        ultimaClaveInicial = datos.memoria.ultimaDeFila(datos.id),
    ) { progreso, modificador ->
        TarjetaVideo(
            titulo = progreso.titulo,
            miniaturaUrl = progreso.miniaturaUrl,
            duracion = remember(progreso.duracionMs) { formatearSegundosDuracion(progreso.duracionMs / 1_000L) },
            vistas = "",
            hace = "",
            onClick = { acciones.onAbrirProgreso(progreso) },
            modifier = modificador,
            canal = progreso.canal.takeIf { it.isNotBlank() }?.let { CanalTarjeta(nombre = it) },
            progreso = calcularFraccionProgreso(progreso.posicionMs, progreso.duracionMs),
        )
    }
}

@Composable
private fun FilaVideos(
    videos: List<VideoSeguido>,
    hayMas: Boolean,
    datos: DatosFila,
    acciones: AccionesSiguiendo,
) {
    val mostrados = remember(videos) { videos.take(MAXIMO_POR_FILA_RESUMEN) }
    val destino = destinoMostrarTodo(FilaResumen.VIDEOS, videos.size, hayMas)
    if (datos.orden == 1) SideEffect { datos.memoria.primera = mostrados.firstOrNull()?.let { UltimaTarjeta(datos.id, it.video.vod.id) } }
    FilaTarjetas(
        titulo = TituloFila(stringResource(R.string.siguiendo_fila_videos)),
        elementos = mostrados,
        clave = { it.video.vod.id },
        idFilaFoco = datos.id,
        ordenFilaFoco = datos.orden,
        focoPrimeraTarjeta = datos.focoPrimeraTarjeta,
        listState = datos.estado,
        focosTarjetas = datos.memoria.focos(datos.id),
        onTarjetaEnfocada = { datos.memoria.recordar(datos.id, it.video.vod.id) },
        ultimaClaveInicial = datos.memoria.ultimaDeFila(datos.id),
        onMostrarTodo = destino?.let { { acciones.onMostrarTodo(it) } },
    ) { video, modificador ->
        TarjetaDeVideoSeguido(video, acciones, modificador)
    }
}

@Composable
private fun FilaProximos(
    proximos: List<ProximoSeguido>,
    ahora: Instant,
    datos: DatosFila,
    acciones: AccionesSiguiendo,
) {
    fun clave(p: ProximoSeguido) = "${p.idCanal}:${p.programado.id}"
    if (datos.orden == 1) SideEffect { datos.memoria.primera = proximos.firstOrNull()?.let { UltimaTarjeta(datos.id, clave(it)) } }
    FilaTarjetas(
        titulo = TituloFila(stringResource(R.string.siguiendo_fila_proximos)),
        elementos = proximos,
        clave = ::clave,
        idFilaFoco = datos.id,
        ordenFilaFoco = datos.orden,
        focoPrimeraTarjeta = datos.focoPrimeraTarjeta,
        listState = datos.estado,
        focosTarjetas = datos.memoria.focos(datos.id),
        onTarjetaEnfocada = { datos.memoria.recordar(datos.id, clave(it)) },
        ultimaClaveInicial = datos.memoria.ultimaDeFila(datos.id),
    ) { proximo, modificador ->
        TarjetaProximo(
            proximo = proximo,
            ahora = ahora,
            onClick = { acciones.onAbrirProximo(proximo) },
            modifier = modificador,
        )
    }
}

@Composable
private fun FilaCategorias(
    categorias: List<CategoriaSeguida>,
    datos: DatosFila,
    acciones: AccionesSiguiendo,
) {
    val mostradas = remember(categorias) { categorias.take(MAXIMO_POR_FILA_RESUMEN) }
    val destino = destinoMostrarTodo(FilaResumen.CATEGORIAS, categorias.size)
    if (datos.orden == 1) SideEffect { datos.memoria.primera = mostradas.firstOrNull()?.let { UltimaTarjeta(datos.id, claveDeCategoria(it)) } }
    FilaTarjetas(
        titulo = TituloFila(stringResource(R.string.siguiendo_fila_categorias)),
        elementos = mostradas,
        clave = ::claveDeCategoria,
        idFilaFoco = datos.id,
        ordenFilaFoco = datos.orden,
        focoPrimeraTarjeta = datos.focoPrimeraTarjeta,
        listState = datos.estado,
        focosTarjetas = datos.memoria.focos(datos.id),
        onTarjetaEnfocada = { datos.memoria.recordar(datos.id, claveDeCategoria(it)) },
        ultimaClaveInicial = datos.memoria.ultimaDeFila(datos.id),
        onMostrarTodo = destino?.let { { acciones.onMostrarTodo(it) } },
    ) { categoria, modificador ->
        TarjetaDeCategoriaSeguida(categoria, acciones, modificador)
    }
}

/** La clave estable de una categoría: su id y, si Twitch no lo dio, su nombre. */
internal fun claveDeCategoria(categoria: CategoriaSeguida): String =
    categoria.idCategoria?.let { "id:$it" } ?: "nombre:${categoria.nombre}"

internal fun categoriaParaAbrir(categoria: CategoriaSeguida): Categoria? =
    categoria.idCategoria?.takeIf { it.isNotBlank() }?.let {
        Categoria(id = it, nombre = categoria.nombre, caratulaUrl = categoria.caratulaUrl)
    }

@Composable
internal fun TarjetaDeCategoriaSeguida(
    categoria: CategoriaSeguida,
    acciones: AccionesSiguiendo,
    modifier: Modifier,
) {
    TarjetaCategoria(
        categoria = Categoria(
            id = categoria.idCategoria.orEmpty(),
            nombre = categoria.nombre,
            caratulaUrl = categoria.caratulaUrl,
        ),
        onClick = { acciones.onAbrirCategoria(categoria) },
        modifier = modifier,
        linea = stringResource(R.string.siguiendo_categoria_canales, categoria.canales),
    )
}
