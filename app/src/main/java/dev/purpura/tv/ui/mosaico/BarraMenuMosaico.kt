package dev.purpura.tv.ui.mosaico

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.player.mosaico.BotonMenuMosaico
import dev.purpura.tv.player.mosaico.CalidadPrincipal
import dev.purpura.tv.player.mosaico.CalidadSecundario
import dev.purpura.tv.player.mosaico.CanalMosaico
import dev.purpura.tv.player.mosaico.EstadoMosaico
import dev.purpura.tv.player.mosaico.EstadoRecuadro
import dev.purpura.tv.player.mosaico.GestorMosaico
import dev.purpura.tv.player.mosaico.MAX_DIRECTOS_MOSAICO
import dev.purpura.tv.player.mosaico.botonConFoco
import dev.purpura.tv.player.mosaico.botonConTiraAbierta
import dev.purpura.tv.player.mosaico.botonInicialMenu
import dev.purpura.tv.player.mosaico.botonesMenu
import dev.purpura.tv.ui.comun.ProveedorTamanoInterfaz
import dev.purpura.tv.ui.comun.TamanoInterfaz
import dev.purpura.tv.ui.comun.ignorarOkHastaNuevaPulsacion
import dev.purpura.tv.ui.theme.AcentoPurpuraClaro
import dev.purpura.tv.ui.theme.PurpuraTvTheme

private const val DURACION_PILDORA_MS = 120
private const val ALFA_APAGADO = 0.45f
private val FondoBarra = Color(0xE6101014)
private val FondoBoton = Color(0xFF2A2A31)
private val FondoPildora = Color(0xFFECEAF0)
private val TextoPildora = Color(0xFF17171B)
private val ValorPildora = Color(0xFF66666F)
private val RayaGrupos = Color(0x40FFFFFF)
private val RojoSobreOscuro = Color(0xFFFF8A80)
private val RojoSobreClaro = Color(0xFFB3261E)
private val DegradadoBarra = Brush.verticalGradient(
    listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
)

private val AnchoRaya = 1.dp
private val TamanoIcono = 20.dp
private val SeparacionTira = 9.dp
private val MargenBajoBarra = 12.dp
private val MargenTextoPildora = 16.dp
private val AltoOpcionTira = 36.dp

/** Medido en pantalla: «Calidad de los demás  480p» ocupa hasta 257 dp y con «Varias» 260. */
internal val PILDORA_COMODA = 264.dp

internal data class MedidasBarraMenu(
    val lado: Dp,
    val hueco: Dp,
    val relleno: Dp,
    val anchoMaxPildora: Dp,
)

private data class NivelBarra(val lado: Dp, val hueco: Dp, val relleno: Dp)

private val NIVELES_BARRA = listOf(
    NivelBarra(lado = 46.dp, hueco = 9.dp, relleno = 10.dp),
    NivelBarra(lado = 44.dp, hueco = 5.dp, relleno = 7.dp),
    NivelBarra(lado = 40.dp, hueco = 2.dp, relleno = 4.dp),
)

/**
 * Achica huecos y botones (nunca por debajo de 40 dp) hasta que la barra quepa dentro del video
 * grande, para no tapar los demás. Si ni así cabe, se sale lo mínimo antes que cortar el texto:
 * el límite de la píldora es siempre la zona del mosaico.
 */
internal fun calcularMedidasBarraMenu(
    anchoVideo: Dp,
    anchoZona: Dp,
    cantidadBotones: Int,
): MedidasBarraMenu {
    val nivelesConOcupado = NIVELES_BARRA.map { nivel ->
        // Un hueco entre cada par de elementos, contando la raya como uno más.
        val ocupado = nivel.relleno * 2 + nivel.lado * (cantidadBotones - 1) +
            nivel.hueco * cantidadBotones + AnchoRaya
        nivel to ocupado
    }
    val (nivel, ocupado) = nivelesConOcupado.firstOrNull { (_, ocupado) ->
        ocupado + PILDORA_COMODA <= anchoVideo
    } ?: nivelesConOcupado.last()
    return MedidasBarraMenu(
        lado = nivel.lado,
        hueco = nivel.hueco,
        relleno = nivel.relleno,
        anchoMaxPildora = (anchoZona - ocupado).coerceAtLeast(nivel.lado),
    )
}

/** Esquina de la barra: centrada abajo del video grande, sin salirse de la zona del mosaico. */
internal fun colocarBarraMenu(
    video: RectanguloMosaico,
    anchoBarra: Int,
    altoBarra: Int,
    anchoZona: Int,
    margenInferior: Int,
): IntOffset {
    val centrada = video.x + (video.ancho - anchoBarra) / 2
    return IntOffset(
        x = centrada.coerceIn(0, (anchoZona - anchoBarra).coerceAtLeast(0)),
        y = (video.abajo - margenInferior - altoBarra).coerceAtLeast(0),
    )
}

/** Sin una calidad común («Varias») el foco va a Auto, que siempre es la primera. */
internal fun indiceFocoTira(indiceSeleccionado: Int): Int = indiceSeleccionado.coerceAtLeast(0)

@Immutable
internal class AccionesMenuMosaico(
    val onBoton: (BotonMenuMosaico) -> Unit = {},
    val onCalidadPrincipal: (CalidadPrincipal) -> Unit = {},
    val onCalidadSecundario: (CalidadSecundario) -> Unit = {},
    val onCalidadDemas: (CalidadSecundario) -> Unit = {},
    val onCerrarTira: () -> Unit = {},
    val onCerrar: () -> Unit = {},
)

private class OpcionTira(val etiqueta: String, val seleccionada: Boolean, val onElegir: () -> Unit)

/**
 * Menú del recuadro [login]: botones redondos sobre la parte baja del video grande. El de
 * [botonEnfocado] se abre en píldora con su nombre y su valor, también mientras se usa su tira.
 *
 * [espaciadoPx] es el mismo que usa la disposición de los videos, para saber dónde está el grande.
 */
@Composable
internal fun BarraMenuMosaico(
    estado: EstadoMosaico,
    login: String,
    espaciadoPx: Int,
    botonEnfocado: MutableState<BotonMenuMosaico>,
    acciones: AccionesMenuMosaico,
    modifier: Modifier = Modifier,
) {
    val botones = estado.botonesMenu(login)
    val botonTira = estado.botonConTiraAbierta
    val focos = remember { BotonMenuMosaico.entries.associateWith { FocusRequester() } }

    // El foco pasa al botón antes de quitar la tira: así no salta a otro sitio por el camino.
    val cerrarTira = {
        runCatching { focos.getValue(botonEnfocado.value).requestFocus() }
        acciones.onCerrarTira()
    }

    // Foco al abrir, al cerrarse la tira y cuando desaparece el botón que lo tenía.
    LaunchedEffect(botones, botonTira) {
        if (botonTira != null) {
            if (botonTira !in botones) acciones.onCerrarTira()
            return@LaunchedEffect
        }
        botonEnfocado.value = estado.botonConFoco(login, botonEnfocado.value)
        withFrameNanos { }
        runCatching { focos.getValue(botonEnfocado.value).requestFocus() }
    }

    BackHandler {
        if (botonTira != null) cerrarTira() else acciones.onCerrar()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .ignorarOkHastaNuevaPulsacion()
            .onPreviewKeyEvent { evento ->
                if (evento.key != Key.Menu) return@onPreviewKeyEvent false
                if (evento.type == KeyEventType.KeyUp) acciones.onCerrar()
                true
            },
    ) {
        val anchoZona = constraints.maxWidth
        val densidad = LocalDensity.current
        val video = calcularDisposicionMosaico(
            anchoTotal = anchoZona,
            altoTotal = constraints.maxHeight,
            espaciado = espaciadoPx,
            cantidadSecundarios = estado.secundarios.size,
            posicion = estado.posicionEnUso,
        ).principal
        val medidas = calcularMedidasBarraMenu(
            anchoVideo = with(densidad) { video.ancho.toDp() },
            anchoZona = with(densidad) { anchoZona.toDp() },
            cantidadBotones = botones.size,
        )

        DegradadoVideo(video)

        Column(
            modifier = Modifier.layout { medible, restricciones ->
                val barra = medible.measure(restricciones.copy(minWidth = 0, minHeight = 0))
                val esquina = colocarBarraMenu(
                    video = video,
                    anchoBarra = barra.width,
                    altoBarra = barra.height,
                    anchoZona = restricciones.maxWidth,
                    margenInferior = MargenBajoBarra.roundToPx(),
                )
                layout(restricciones.maxWidth, restricciones.maxHeight) { barra.place(esquina) }
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (botonTira != null && botonTira in botones) {
                TiraCalidades(
                    opciones = opcionesTira(estado, login, botonTira, acciones) { elegir ->
                        runCatching { focos.getValue(botonTira).requestFocus() }
                        elegir()
                    },
                    onCerrar = cerrarTira,
                )
                Spacer(Modifier.height(SeparacionTira))
            }
            FilaBotones(
                estado = estado,
                login = login,
                botones = botones,
                medidas = medidas,
                focos = focos,
                botonEnfocado = botonEnfocado,
                onBoton = acciones.onBoton,
            )
        }
    }
}

@Composable
private fun DegradadoVideo(video: RectanguloMosaico) {
    val densidad = LocalDensity.current
    val alto = video.alto / 2
    Box(
        modifier = Modifier
            .offset { IntOffset(video.x, video.abajo - alto) }
            .size(
                width = with(densidad) { video.ancho.toDp() },
                height = with(densidad) { alto.toDp() },
            )
            .background(DegradadoBarra, RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)),
    )
}

@Composable
private fun FilaBotones(
    estado: EstadoMosaico,
    login: String,
    botones: List<BotonMenuMosaico>,
    medidas: MedidasBarraMenu,
    focos: Map<BotonMenuMosaico, FocusRequester>,
    botonEnfocado: MutableState<BotonMenuMosaico>,
    onBoton: (BotonMenuMosaico) -> Unit,
) {
    Row(
        modifier = Modifier
            .background(FondoBarra, CircleShape)
            .padding(medidas.relleno),
        horizontalArrangement = Arrangement.spacedBy(medidas.hueco),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        botones.forEachIndexed { indice, boton ->
            if (indice > 0 && botones[indice - 1].grupo != boton.grupo) {
                Box(
                    modifier = Modifier
                        .size(width = AnchoRaya, height = medidas.lado * 0.6f)
                        .background(RayaGrupos),
                )
            }
            key(boton) {
                BotonBarra(
                    icono = iconoBoton(boton, estado, login),
                    nombre = nombreBoton(boton),
                    valor = valorBoton(boton, estado, login),
                    abierto = boton == botonEnfocado.value,
                    apagado = boton == BotonMenuMosaico.AGREGAR && estado.estaLleno,
                    rojizo = boton == BotonMenuMosaico.QUITAR,
                    medidas = medidas,
                    onClick = { onBoton(boton) },
                    modifier = Modifier
                        .focusRequester(focos.getValue(boton))
                        .focusProperties {
                            left = botones.getOrNull(indice - 1)?.let { focos.getValue(it) } ?: FocusRequester.Cancel
                            right = botones.getOrNull(indice + 1)?.let { focos.getValue(it) } ?: FocusRequester.Cancel
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                        }
                        .onFocusChanged { if (it.isFocused) botonEnfocado.value = boton },
                )
            }
        }
    }
}

@Composable
private fun BotonBarra(
    @DrawableRes icono: Int,
    nombre: String,
    valor: String?,
    abierto: Boolean,
    apagado: Boolean,
    rojizo: Boolean,
    medidas: MedidasBarraMenu,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fondo = if (abierto) FondoPildora else FondoBoton
    val contenido = if (abierto) TextoPildora else Color.White
    val alfa = if (apagado) ALFA_APAGADO else 1f
    val colorIcono = when {
        !rojizo -> contenido
        abierto -> RojoSobreClaro
        else -> RojoSobreOscuro
    }
    val descripcion = listOfNotNull(nombre, valor).joinToString()

    Surface(
        onClick = onClick,
        modifier = modifier
            .height(medidas.lado)
            .widthIn(min = medidas.lado, max = medidas.anchoMaxPildora)
            .semantics {
                contentDescription = descripcion
                role = Role.Button
            },
        shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
        colors = coloresPlanos(fondo, contenido),
        scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
    ) {
        Row(
            modifier = Modifier
                .clearAndSetSemantics { }
                .animateContentSize(tween(DURACION_PILDORA_MS))
                .height(medidas.lado)
                .padding(start = (medidas.lado - TamanoIcono) / 2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(icono),
                contentDescription = null,
                tint = colorIcono.copy(alpha = alfa),
                modifier = Modifier.size(TamanoIcono),
            )
            if (abierto) {
                Text(
                    text = nombre,
                    color = contenido.copy(alpha = alfa),
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(start = 10.dp),
                )
                if (valor != null) {
                    Text(
                        text = valor,
                        color = ValorPildora,
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
                Spacer(Modifier.width(MargenTextoPildora))
            } else {
                Spacer(Modifier.width((medidas.lado - TamanoIcono) / 2))
            }
        }
    }
}

@Composable
private fun TiraCalidades(
    opciones: List<OpcionTira>,
    onCerrar: () -> Unit,
) {
    val etiquetas = opciones.map { it.etiqueta }
    val focos = remember(etiquetas) { etiquetas.map { FocusRequester() } }

    // Solo al abrirse o si cambian las opciones: una bajada automática no mueve el foco.
    LaunchedEffect(focos) {
        withFrameNanos { }
        val indice = indiceFocoTira(opciones.indexOfFirst { it.seleccionada })
        runCatching { focos[indice].requestFocus() }
    }

    Row(
        modifier = Modifier
            .background(FondoBarra, CircleShape)
            .padding(5.dp)
            .onPreviewKeyEvent { evento ->
                if (evento.key != Key.DirectionDown) return@onPreviewKeyEvent false
                if (evento.type == KeyEventType.KeyDown) onCerrar()
                true
            },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        opciones.forEachIndexed { indice, opcion ->
            key(opcion.etiqueta) {
                OpcionCalidadTira(
                    opcion = opcion,
                    modifier = Modifier
                        .focusRequester(focos[indice])
                        .focusProperties {
                            left = focos.getOrNull(indice - 1) ?: FocusRequester.Cancel
                            right = focos.getOrNull(indice + 1) ?: FocusRequester.Cancel
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                        },
                )
            }
        }
    }
}

@Composable
private fun OpcionCalidadTira(
    opcion: OpcionTira,
    modifier: Modifier = Modifier,
) {
    val enfocada = remember { mutableStateOf(false) }
    val color = when {
        enfocada.value -> TextoPildora
        opcion.seleccionada -> AcentoPurpuraClaro
        else -> Color.White
    }
    Surface(
        onClick = opcion.onElegir,
        modifier = modifier
            .onFocusChanged { enfocada.value = it.isFocused }
            .height(AltoOpcionTira)
            .semantics {
                selected = opcion.seleccionada
                role = Role.RadioButton
            },
        shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
        colors = coloresPlanos(if (enfocada.value) FondoPildora else Color.Transparent, color),
        scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
    ) {
        Box(
            modifier = Modifier
                .height(AltoOpcionTira)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = opcion.etiqueta,
                color = color,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = if (opcion.seleccionada) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/** Mismos colores con y sin foco: el aspecto lo decide quién está abierto, no el foco. */
@Composable
private fun coloresPlanos(fondo: Color, contenido: Color) = ClickableSurfaceDefaults.colors(
    containerColor = fondo,
    contentColor = contenido,
    focusedContainerColor = fondo,
    focusedContentColor = contenido,
    pressedContainerColor = fondo,
    pressedContentColor = contenido,
)

@Composable
private fun opcionesTira(
    estado: EstadoMosaico,
    login: String,
    boton: BotonMenuMosaico,
    acciones: AccionesMenuMosaico,
    elegir: (() -> Unit) -> Unit,
): List<OpcionTira> {
    val recuadro = estado.buscarPorLogin(login) ?: return emptyList()
    if (boton == BotonMenuMosaico.CALIDAD_DEMAS) {
        return estado.opcionesCalidadDemas.map { calidad ->
            OpcionTira(etiquetaCalidadSecundario(calidad), calidad == estado.calidadDemasComun) {
                elegir { acciones.onCalidadDemas(calidad) }
            }
        }
    }
    if (recuadro.esPrincipal) {
        // De menor a mayor, como la de los demás.
        return recuadro.calidadesPrincipalDisponibles.sortedBy { it.altoMaximo ?: 0 }.map { calidad ->
            OpcionTira(etiquetaCalidadPrincipal(calidad), calidad == estado.calidadPrincipalEfectiva) {
                elegir { acciones.onCalidadPrincipal(calidad) }
            }
        }
    }
    return recuadro.calidadesDisponibles.map { calidad ->
        OpcionTira(etiquetaCalidadSecundario(calidad), calidad == recuadro.calidadEfectiva) {
            elegir { acciones.onCalidadSecundario(calidad) }
        }
    }
}

private val EstadoMosaico.estaLleno: Boolean
    get() = todosLosRecuadros.size >= MAX_DIRECTOS_MOSAICO

@DrawableRes
private fun iconoBoton(boton: BotonMenuMosaico, estado: EstadoMosaico, login: String): Int = when (boton) {
    BotonMenuMosaico.REINTENTAR -> R.drawable.ic_mosaico_reintentar
    BotonMenuMosaico.SONIDO -> if (estado.tieneSonido(login)) {
        R.drawable.ic_control_volumen
    } else {
        R.drawable.ic_control_silenciado
    }

    BotonMenuMosaico.CALIDAD -> R.drawable.ic_control_calidad
    BotonMenuMosaico.HACER_PRINCIPAL -> R.drawable.ic_mosaico_principal
    BotonMenuMosaico.QUITAR -> R.drawable.ic_mosaico_quitar
    BotonMenuMosaico.CALIDAD_DEMAS -> R.drawable.ic_mosaico_demas
    BotonMenuMosaico.POSICION -> R.drawable.ic_mosaico_posicion
    BotonMenuMosaico.CHAT -> R.drawable.ic_control_chat
    BotonMenuMosaico.AGREGAR -> R.drawable.ic_mosaico_agregar
}

@Composable
private fun nombreBoton(boton: BotonMenuMosaico): String = stringResource(
    when (boton) {
        BotonMenuMosaico.REINTENTAR -> R.string.mosaico_opcion_reintentar
        BotonMenuMosaico.SONIDO -> R.string.mosaico_opcion_sonido
        BotonMenuMosaico.CALIDAD -> R.string.mosaico_opcion_calidad
        BotonMenuMosaico.HACER_PRINCIPAL -> R.string.mosaico_opcion_hacer_principal
        BotonMenuMosaico.QUITAR -> R.string.mosaico_opcion_quitar
        BotonMenuMosaico.CALIDAD_DEMAS -> R.string.mosaico_opcion_calidad_demas
        BotonMenuMosaico.POSICION -> R.string.mosaico_opcion_posicion
        BotonMenuMosaico.CHAT -> R.string.mosaico_opcion_chat
        BotonMenuMosaico.AGREGAR -> R.string.mosaico_opcion_agregar
    },
)

@Composable
private fun valorBoton(boton: BotonMenuMosaico, estado: EstadoMosaico, login: String): String? = when (boton) {
    BotonMenuMosaico.SONIDO -> stringResource(
        if (estado.tieneSonido(login)) R.string.mosaico_valor_activado else R.string.mosaico_valor_silenciado,
    )

    BotonMenuMosaico.CALIDAD -> estado.buscarPorLogin(login)?.let { recuadro ->
        if (recuadro.esPrincipal) {
            etiquetaCalidadPrincipal(estado.calidadPrincipalEfectiva)
        } else {
            etiquetaCalidadSecundario(recuadro.calidadEfectiva)
        }
    }

    BotonMenuMosaico.CALIDAD_DEMAS -> estado.calidadDemasComun?.let { etiquetaCalidadSecundario(it) }
        ?: stringResource(R.string.mosaico_valor_varias)

    BotonMenuMosaico.POSICION -> etiquetaPosicionSecundarios(estado.posicionEnUso)
    BotonMenuMosaico.CHAT -> stringResource(
        if (estado.chatVisible) R.string.mosaico_valor_visible else R.string.mosaico_valor_oculto,
    )

    BotonMenuMosaico.AGREGAR -> if (estado.estaLleno) {
        stringResource(R.string.mosaico_valor_lleno, MAX_DIRECTOS_MOSAICO)
    } else {
        null
    }

    BotonMenuMosaico.REINTENTAR,
    BotonMenuMosaico.HACER_PRINCIPAL,
    BotonMenuMosaico.QUITAR,
    -> null
}

@Composable
private fun VistaPreviaBarra(
    directos: Int,
    login: String = "canal1",
    boton: BotonMenuMosaico? = null,
    tamano: TamanoInterfaz = TamanoInterfaz.COMPACTO,
    preparar: GestorMosaico.() -> Unit = {},
) {
    val estado = remember {
        GestorMosaico((1..directos).map { CanalMosaico("canal$it", "Canal $it") })
            .apply {
                abrirMenuOpciones(login)
                preparar()
            }
            .estado.value
    }
    val enfocado = remember { mutableStateOf(boton ?: estado.botonInicialMenu(login)) }
    PurpuraTvTheme {
        ProveedorTamanoInterfaz(tamano) {
            Box(Modifier.fillMaxSize().background(Color(0xFF35506A))) {
                BarraMenuMosaico(
                    estado = estado,
                    login = login,
                    espaciadoPx = 12,
                    botonEnfocado = enfocado,
                    acciones = AccionesMenuMosaico(),
                )
            }
        }
    }
}

@Preview(name = "Principal, tira abierta", widthDp = 690, heightDp = 540)
@Composable
private fun PreviewPrincipalConTira() =
    VistaPreviaBarra(directos = 3, boton = BotonMenuMosaico.CALIDAD_DEMAS) {
        alternarChat()
        abrirSelectorCalidad("canal1", paraLosDemas = true)
    }

@Preview(name = "Secundario", widthDp = 690, heightDp = 540)
@Composable
private fun PreviewSecundario() = VistaPreviaBarra(directos = 3, login = "canal2") { alternarChat() }

@Preview(name = "Caído", widthDp = 690, heightDp = 540)
@Composable
private fun PreviewCaido() = VistaPreviaBarra(directos = 3, login = "canal2") {
    actualizarEstadoRecuadro("canal2", EstadoRecuadro.Error)
}

@Preview(name = "Lleno", widthDp = 690, heightDp = 540)
@Composable
private fun PreviewLleno() = VistaPreviaBarra(directos = 4, boton = BotonMenuMosaico.AGREGAR)

@Preview(name = "Sin chat", widthDp = 960, heightDp = 540)
@Composable
private fun PreviewSinChat() = VistaPreviaBarra(directos = 4)

@Preview(name = "Tamaño grande, zona estrecha", widthDp = 480, heightDp = 540)
@Composable
private fun PreviewGrande() = VistaPreviaBarra(
    directos = 4,
    boton = BotonMenuMosaico.CALIDAD_DEMAS,
    tamano = TamanoInterfaz.GRANDE,
) {
    actualizarEstadoRecuadro("canal1", EstadoRecuadro.Error)
}
