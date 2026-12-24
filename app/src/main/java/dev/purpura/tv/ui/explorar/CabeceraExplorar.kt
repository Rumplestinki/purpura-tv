package dev.purpura.tv.ui.explorar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.purpura.tv.R
import dev.purpura.tv.datos.catalogo.CategoriaCatalogo
import dev.purpura.tv.ui.comun.BarraPestanas
import dev.purpura.tv.ui.comun.CambioPestana
import dev.purpura.tv.ui.comun.FilaEtiquetas
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.LocalRestauradorFoco
import dev.purpura.tv.ui.comun.MAXIMO_ETIQUETAS_TARJETA
import dev.purpura.tv.ui.comun.Pestana
import dev.purpura.tv.ui.comun.RegistrarFilaFoco
import dev.purpura.tv.ui.comun.rememberEstilosTarjeta
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.AcentoTenue
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario
import dev.purpura.tv.ui.theme.TextoSobreAcento

private const val FILA_CABECERA = "explorar_cabecera"
private val FormaBoton = RoundedCornerShape(10.dp)
private val BordeBotonReposo = Color(0xFF2D2D38)
private val AnchoMaximoBoton = 320.dp

/** La etiqueta comparte la barra con otros tres botones: más corta, para que quepan todos. */
private val AnchoMaximoBotonEtiqueta = 210.dp
private val AltoCaratulaCabecera = 104.dp

/** Lo que se pulsa en la cabecera. */
internal class AccionesCabecera(
    val onAcceso: (AccesoExplorar) -> Unit = {},
    val onPestana: (PestanaExplorar) -> Unit = {},
    val onFiltro: (BotonFiltro) -> Unit = {},
)

/** Lo que enseña la barra de filtros. */
internal data class DatosFiltros(
    val botones: List<BotonFiltro>,
    val categorias: EleccionCategorias,
    val canales: EleccionCanales,
)

/** Título, accesos, pestañas y filtros. Es un solo elemento de la rejilla y se va al bajar. */
@Composable
internal fun CabeceraExplorar(
    accesos: List<AccesoExplorar>,
    pestana: PestanaExplorar,
    filtros: DatosFiltros,
    claves: List<String>,
    focos: FocosCabecera,
    acciones: AccionesCabecera,
    ayuda: String?,
) {
    SideEffect { focos.pestanaActiva = pestana }
    CuidarFocoCabecera(claves, focos)
    val textos = PestanaExplorar.entries.map { stringResource(textoPestana(it)) }
    val pestanas = remember(textos, focos) {
        PestanaExplorar.entries.mapIndexed { i, valor -> Pestana(valor, textos[i], focos.dePestana(valor)) }
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TituloExplorar(stringResource(R.string.explorar_titulo))
        FilaAccesos(accesos, abajo = focos.dePestana(pestana), focos = focos, onAcceso = acciones.onAcceso)
        BarraPestanas(
            pestanas = pestanas,
            activa = pestana,
            onSeleccionar = acciones.onPestana,
            modifier = Modifier
                .recordarFoco(CLAVE_PESTANAS, claves, focos)
                .focusProperties {
                    // A la derecha no hay nada: sin esto el foco saltaría a una tarjeta de más abajo.
                    onExit = { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() }
                }
                .focusGroup(),
            cambio = CambioPestana.AL_PULSAR,
            abajo = filtros.botones.firstOrNull()?.let { focos.de(claveFiltro(it)) } ?: FocusRequester.Default,
        )
        BarraFiltros(filtros, claves, arriba = focos.dePestana(pestana), focos = focos, onFiltro = acciones.onFiltro)
        if (ayuda != null) TextoAyuda(ayuda)
    }
}

/** Carátula pequeña, nombre, espectadores y etiquetas, con los mismos filtros de canales. */
@Composable
internal fun CabeceraCategoria(
    categoria: CategoriaCatalogo,
    filtros: DatosFiltros,
    claves: List<String>,
    focos: FocosCabecera,
    onFiltro: (BotonFiltro) -> Unit,
    ayuda: String?,
) {
    CuidarFocoCabecera(claves, focos)
    val estilos = rememberEstilosTarjeta()
    val escala = LocalDimensionesPantalla.current.escalaTitulos
    val nombres = remember(categoria.etiquetas) { categoria.etiquetas.map { it.nombre }.take(MAXIMO_ETIQUETAS_TARJETA) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!categoria.caratulaUrl.isNullOrBlank()) {
                AsyncImage(
                    model = categoria.caratulaUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .height(AltoCaratulaCabecera * escala)
                        .aspectRatio(3f / 4f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(SuperficieOscura),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TituloExplorar(categoria.nombre)
                val espectadores = textoEspectadores(categoria.espectadores)
                if (espectadores.isNotEmpty()) {
                    Text(
                        text = espectadores,
                        color = TextoSecundario,
                        fontSize = (15f * escala).sp,
                        lineHeight = (20f * escala).sp,
                        maxLines = 1,
                    )
                }
                if (nombres.isNotEmpty()) {
                    FilaEtiquetas(
                        etiquetas = nombres,
                        estilos = estilos,
                        modifier = Modifier.fillMaxWidth().height(estilos.altoEtiquetas),
                    )
                }
            }
        }
        BarraFiltros(filtros, claves, arriba = FocusRequester.Cancel, focos = focos, onFiltro = onFiltro)
        if (ayuda != null) TextoAyuda(ayuda)
    }
}

@Composable
private fun TituloExplorar(texto: String) {
    val escala = LocalDimensionesPantalla.current.escalaTitulos
    Text(
        text = texto,
        color = TextoClaro,
        fontSize = (28f * escala).sp,
        lineHeight = (34f * escala).sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun TextoAyuda(texto: String) {
    val escala = LocalDimensionesPantalla.current.escalaTitulos
    Text(
        text = texto,
        color = TextoSecundario,
        fontSize = (13f * escala).sp,
        lineHeight = (17f * escala).sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Registra la cabecera para volver del menú y mueve el foco si se esconde el botón que lo tenía. */
@Composable
private fun CuidarFocoCabecera(claves: List<String>, focos: FocosCabecera) {
    RegistrarFilaFoco(fila = FILA_CABECERA, orden = 1, claves = claves, foco = focos::de)
    // Se mira al componer: cuando corre el efecto el botón ya no está.
    val enfocadaAntes = remember(claves) { focos.enfocada }
    LaunchedEffect(claves) {
        destinoSiSeEsconde(enfocadaAntes, claves)?.let(focos::pedir)
    }
    DisposableEffect(focos) {
        onDispose { focos.enfocada = null }
    }
}

@Composable
private fun Modifier.recordarFoco(clave: String, claves: List<String>, focos: FocosCabecera): Modifier {
    val restaurador = LocalRestauradorFoco.current
    return onFocusChanged {
        focos.alCambiarFoco(clave, it.hasFocus)
        if (it.hasFocus) restaurador?.recordar(FILA_CABECERA, clave, claves.indexOf(clave).coerceAtLeast(0))
    }
}

@Composable
private fun FilaAccesos(
    accesos: List<AccesoExplorar>,
    abajo: FocusRequester,
    focos: FocosCabecera,
    onAcceso: (AccesoExplorar) -> Unit,
) {
    val escala = LocalDimensionesPantalla.current.escalaTitulos
    val claves = remember(accesos) { accesos.map(::claveAcceso) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        accesos.forEachIndexed { indice, acceso ->
            val clave = claveAcceso(acceso)
            Surface(
                onClick = { onAcceso(acceso) },
                modifier = Modifier
                    .weight(1f)
                    .recordarFoco(clave, claves, focos)
                    .focusRequester(focos.de(clave))
                    .focusProperties {
                        up = FocusRequester.Cancel
                        down = abajo
                        if (indice == accesos.lastIndex) right = FocusRequester.Cancel
                    },
                shape = ClickableSurfaceDefaults.shape(shape = FormaBoton),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = AcentoPurpura,
                    contentColor = TextoSobreAcento,
                    focusedContainerColor = AcentoPurpura,
                    focusedContentColor = TextoSobreAcento,
                    pressedContainerColor = AcentoPurpura,
                    pressedContentColor = TextoSobreAcento,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(border = BorderStroke(3.dp, Color.White), shape = FormaBoton),
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(textoAcceso(acceso)),
                        fontSize = (16f * escala).sp,
                        lineHeight = (22f * escala).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        painter = painterResource(iconoAcceso(acceso)),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp * escala),
                    )
                }
            }
        }
        // Si se esconden algunos, los que quedan no se estiran.
        val faltan = AccesoExplorar.entries.size - accesos.size
        if (faltan > 0) Spacer(modifier = Modifier.weight(faltan.toFloat()))
    }
}

@Composable
private fun BarraFiltros(
    filtros: DatosFiltros,
    claves: List<String>,
    arriba: FocusRequester,
    focos: FocosCabecera,
    onFiltro: (BotonFiltro) -> Unit,
) {
    if (filtros.botones.isEmpty()) return
    val escala = LocalDimensionesPantalla.current.escalaTitulos
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        filtros.botones.forEachIndexed { indice, boton ->
            val clave = claveFiltro(boton)
            val anchoMaximo = if (boton == BotonFiltro.ETIQUETA) AnchoMaximoBotonEtiqueta else AnchoMaximoBoton
            Box(modifier = Modifier.widthIn(max = anchoMaximo * escala)) {
                BotonBarraFiltros(
                    texto = textoBoton(boton, filtros.categorias, filtros.canales),
                    activo = estaActivo(boton, filtros.categorias, filtros.canales),
                    onClick = { onFiltro(boton) },
                    modifier = Modifier
                        .recordarFoco(clave, claves, focos)
                        .focusRequester(focos.de(clave))
                        .focusProperties {
                            up = arriba
                            if (indice == filtros.botones.lastIndex) right = FocusRequester.Cancel
                        },
                )
            }
        }
    }
}

/** Con borde morado los que cambian algo en la lista. */
internal fun estaActivo(boton: BotonFiltro, categorias: EleccionCategorias, canales: EleccionCanales): Boolean =
    when (boton) {
        BotonFiltro.ETIQUETAS -> categorias.etiquetas.isNotEmpty()
        BotonFiltro.ORDEN_CATEGORIAS -> categorias.orden != EleccionCategorias().orden
        BotonFiltro.IDIOMA -> canales.idioma != null
        BotonFiltro.ETIQUETA -> canales.etiqueta != null
        BotonFiltro.ORDEN_CANALES -> canales.orden != EleccionCanales().orden
        BotonFiltro.QUITAR -> false
    }

@Composable
private fun BotonBarraFiltros(
    texto: String,
    activo: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val escala = LocalDimensionesPantalla.current.escalaTitulos
    val fondo = if (activo) AcentoTenue else SuperficieOscura
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape = FormaBoton),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = fondo,
            contentColor = TextoClaro,
            focusedContainerColor = AcentoPurpura,
            focusedContentColor = TextoSobreAcento,
            pressedContainerColor = AcentoPurpura,
            pressedContentColor = TextoSobreAcento,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, if (activo) AcentoPurpuraClaro else BordeBotonReposo),
                shape = FormaBoton,
            ),
            focusedBorder = Border(border = BorderStroke(2.dp, Color.White), shape = FormaBoton),
        ),
    ) {
        Text(
            text = texto,
            fontSize = (14f * escala).sp,
            lineHeight = (18f * escala).sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
