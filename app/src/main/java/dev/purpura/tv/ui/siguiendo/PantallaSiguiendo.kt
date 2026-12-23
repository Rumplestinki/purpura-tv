package dev.purpura.tv.ui.siguiendo

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.ui.comun.EstadoConAccion
import dev.purpura.tv.ui.comun.FilaDirectos
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.LocalRestauradorFoco
import dev.purpura.tv.ui.comun.RegistrarFilaFoco
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.explorar.PeticionFoco
import dev.purpura.tv.ui.explorar.aplicarPeticionFoco
import dev.purpura.tv.ui.explorar.decidirPeticionFocoAlCambiarEstado
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario
import dev.purpura.tv.ui.theme.TextoSobreAcento

private const val FILA_BOTON_MOSAICO = "siguiendo_boton_mosaico"
private const val CLAVE_BOTON_MOSAICO = "boton_mosaico"
private val CLAVES_BOTON_MOSAICO = listOf(CLAVE_BOTON_MOSAICO)

@Composable
fun PantallaSiguiendo(
    viewModel: SiguiendoViewModel,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    onClickDirecto: (Directo) -> Unit = {},
    onMantenerDirecto: ((Directo) -> Unit)? = null,
    onAbrirMosaico: () -> Unit = {},
    enfocarBotonMosaico: Boolean = false,
    onFocoMosaicoConsumido: () -> Unit = {},
    onIrAAjustes: () -> Unit = {},
) {
    val estado by viewModel.estado.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewModel) {
        val observador = LifecycleEventObserver { _, evento ->
            when (evento) {
                // También al volver del reproductor o del reposo: la lista puede ser de hace horas.
                Lifecycle.Event.ON_START -> {
                    viewModel.establecerVisible(true)
                    viewModel.alAbrirPantalla()
                }

                Lifecycle.Event.ON_STOP -> viewModel.establecerVisible(false)
                else -> Unit
            }
        }
        val yaIniciado = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        viewModel.establecerVisible(yaIniciado)
        lifecycleOwner.lifecycle.addObserver(observador)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observador)
            viewModel.establecerVisible(false)
        }
    }

    PantallaSiguiendo(
        estado = estado,
        modifier = modifier,
        focoInicial = focoInicial,
        focoEnMenu = focoEnMenu,
        onClickDirecto = onClickDirecto,
        onMantenerDirecto = onMantenerDirecto,
        onAbrirMosaico = onAbrirMosaico,
        enfocarBotonMosaico = enfocarBotonMosaico,
        onFocoMosaicoConsumido = onFocoMosaicoConsumido,
        onIrAAjustes = onIrAAjustes,
        onReintentar = viewModel::reintentar,
    )
}

@Composable
fun PantallaSiguiendo(
    estado: EstadoSiguiendo,
    modifier: Modifier = Modifier,
    focoInicial: FocusRequester = remember { FocusRequester() },
    focoEnMenu: () -> Boolean = { false },
    onClickDirecto: (Directo) -> Unit = {},
    onMantenerDirecto: ((Directo) -> Unit)? = null,
    onAbrirMosaico: () -> Unit = {},
    enfocarBotonMosaico: Boolean = false,
    onFocoMosaicoConsumido: () -> Unit = {},
    onIrAAjustes: () -> Unit = {},
    onReintentar: () -> Unit = {},
) {
    val claveEstado = when (estado) {
        EstadoSiguiendo.Cargando -> "cargando"
        EstadoSiguiendo.SinSesion -> "sin_sesion"
        EstadoSiguiendo.SesionCaducada -> "sesion_caducada"
        is EstadoSiguiendo.Error -> "error"
        is EstadoSiguiendo.Listo -> if (estado.enVivo.isEmpty() && estado.recomendados.isEmpty()) {
            "listo_vacio"
        } else {
            "listo"
        }
    }

    val focoEnMenuAlCambiarEstado = remember(claveEstado) {
        Snapshot.withoutReadObservation { focoEnMenu() }
    }
    var claveAnterior by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(claveEstado) {
        val previa = claveAnterior
        claveAnterior = claveEstado
        val peticion = decidirPeticionFocoAlCambiarEstado(
            claveAnterior = previa,
            claveNueva = claveEstado,
            focoEnMenu = focoEnMenuAlCambiarEstado,
            restaurandoFoco = enfocarBotonMosaico,
        )
        aplicarPeticionFoco(peticion, focoInicial)
    }

    when (estado) {
        EstadoSiguiendo.Cargando -> {
            val descripcion = stringResource(R.string.siguiendo_cargando)
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(FondoOled)
                    .focusRequester(focoInicial)
                    .focusable(),
                contentAlignment = Alignment.Center,
            ) {
                IndicadorCarga(descripcion = descripcion)
            }
        }

        EstadoSiguiendo.SinSesion -> {
            EstadoConAccion(
                iconoRes = R.drawable.ic_nav_siguiendo,
                titulo = stringResource(R.string.siguiendo_sin_sesion_titulo),
                descripcion = stringResource(R.string.siguiendo_sin_sesion_descripcion),
                textoBoton = stringResource(R.string.estado_iniciar_sesion),
                focoBoton = focoInicial,
                onClickBoton = onIrAAjustes,
                modifier = modifier,
            )
        }

        EstadoSiguiendo.SesionCaducada -> {
            EstadoConAccion(
                iconoRes = R.drawable.ic_estado_aviso,
                titulo = stringResource(R.string.estado_sesion_caducada_titulo),
                descripcion = stringResource(R.string.estado_sesion_caducada_descripcion),
                textoBoton = stringResource(R.string.estado_iniciar_sesion),
                focoBoton = focoInicial,
                onClickBoton = onIrAAjustes,
                modifier = modifier,
            )
        }

        is EstadoSiguiendo.Error -> {
            EstadoConAccion(
                iconoRes = R.drawable.ic_estado_aviso,
                titulo = estado.mensaje,
                textoBoton = stringResource(R.string.siguiendo_reintentar),
                focoBoton = focoInicial,
                onClickBoton = onReintentar,
                modifier = modifier,
            )
        }

        is EstadoSiguiendo.Listo -> {
            ContenidoSiguiendo(
                enVivo = estado.enVivo,
                recomendados = estado.recomendados,
                focoInicial = focoInicial,
                onClickDirecto = onClickDirecto,
                onMantenerDirecto = onMantenerDirecto,
                onAbrirMosaico = onAbrirMosaico,
                enfocarBotonMosaico = enfocarBotonMosaico,
                onFocoMosaicoConsumido = onFocoMosaicoConsumido,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun ContenidoSiguiendo(
    enVivo: List<Directo>,
    recomendados: List<Directo>,
    focoInicial: FocusRequester,
    onClickDirecto: (Directo) -> Unit,
    onMantenerDirecto: ((Directo) -> Unit)?,
    onAbrirMosaico: () -> Unit,
    enfocarBotonMosaico: Boolean,
    onFocoMosaicoConsumido: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val lifecycleOwner = LocalLifecycleOwner.current

    if (enVivo.isEmpty() && recomendados.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(FondoOled)
                .focusRequester(focoInicial)
                .focusable()
                .padding(
                    horizontal = dimensiones.margenHorizontal,
                    vertical = dimensiones.margenVertical,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.siguiendo_nadie_en_vivo),
                style = MaterialTheme.typography.headlineLarge.escalar(dimensiones.escalaTitulos),
                color = TextoSecundario,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val focoRecomendados = remember { FocusRequester() }
    val focoBotonMosaico = remember { FocusRequester() }
    var contadorReanudacion by remember { mutableIntStateOf(0) }
    val restaurador = LocalRestauradorFoco.current
    if (enVivo.isNotEmpty()) {
        RegistrarFilaFoco(
            fila = FILA_BOTON_MOSAICO,
            orden = 0,
            claves = CLAVES_BOTON_MOSAICO,
            foco = { focoBotonMosaico },
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_RESUME) {
                contadorReanudacion++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observador)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observador)
        }
    }

    LaunchedEffect(enfocarBotonMosaico, enVivo.isNotEmpty(), contadorReanudacion) {
        if (enfocarBotonMosaico && enVivo.isNotEmpty()) {
            aplicarPeticionFoco(PeticionFoco.TRAS_UN_FOTOGRAMA, focoBotonMosaico)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(FondoOled),
        contentPadding = PaddingValues(
            top = dimensiones.margenVertical,
            bottom = dimensiones.margenVertical,
        ),
        verticalArrangement = Arrangement.spacedBy(dimensiones.espaciadoSecciones),
    ) {
        if (enVivo.isEmpty()) {
            item(key = "siguiendo_vacio") {
                Text(
                    text = stringResource(R.string.siguiendo_nadie_en_vivo),
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextoSecundario,
                    modifier = Modifier.padding(
                        horizontal = dimensiones.margenHorizontal,
                        vertical = 8.dp,
                    ),
                )
            }
        } else {
            item(key = "boton_mosaico") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dimensiones.margenHorizontal),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onAbrirMosaico,
                        modifier = Modifier
                            .focusRequester(focoBotonMosaico)
                            .onFocusChanged { estadoFoco ->
                                val enResumen = lifecycleOwner.lifecycle.currentState.isAtLeast(
                                    Lifecycle.State.RESUMED,
                                )
                                if (estadoFoco.isFocused) {
                                    restaurador?.recordar(FILA_BOTON_MOSAICO, CLAVE_BOTON_MOSAICO, 0)
                                }
                                if (estadoFoco.isFocused && enfocarBotonMosaico && enResumen) {
                                    onFocoMosaicoConsumido()
                                }
                            },
                        colors = ButtonDefaults.colors(
                            containerColor = SuperficieOscura,
                            contentColor = TextoClaro,
                            focusedContainerColor = AcentoPurpura,
                            focusedContentColor = TextoSobreAcento,
                        ),
                    ) {
                        Text(text = stringResource(R.string.mosaico_boton))
                    }
                }
            }

            item(key = "fila_en_vivo") {
                FilaDirectos(
                    titulo = stringResource(R.string.siguiendo_en_vivo_ahora),
                    directos = enVivo,
                    focoPrimeraTarjeta = focoInicial,
                    onClickDirecto = onClickDirecto,
                    onMantenerDirecto = onMantenerDirecto,
                    textoAyuda = if (onMantenerDirecto != null) {
                        stringResource(R.string.canal_ayuda_mantener_ok)
                    } else {
                        null
                    },
                    idFilaFoco = "siguiendo_en_vivo",
                    ordenFilaFoco = 1,
                )
            }
        }

        if (recomendados.isNotEmpty()) {
            item(key = "fila_recomendados") {
                FilaDirectos(
                    titulo = stringResource(R.string.siguiendo_recomendados),
                    directos = recomendados,
                    focoPrimeraTarjeta = if (enVivo.isEmpty()) focoInicial else focoRecomendados,
                    onClickDirecto = onClickDirecto,
                    onMantenerDirecto = onMantenerDirecto,
                    textoAyuda = if (enVivo.isEmpty() && onMantenerDirecto != null) {
                        stringResource(R.string.canal_ayuda_mantener_ok)
                    } else {
                        null
                    },
                    idFilaFoco = "siguiendo_recomendados",
                    ordenFilaFoco = 2,
                )
            }
        }
    }
}

@Composable
private fun IndicadorCarga(
    descripcion: String,
    modifier: Modifier = Modifier,
) {
    val transicion = rememberInfiniteTransition(label = "carga_siguiendo")
    val angulo by transicion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_000, easing = LinearEasing),
        ),
        label = "angulo_carga",
    )
    val colorPista = SuperficieOscura
    val colorAcento = AcentoPurpura
    Canvas(
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = descripcion },
    ) {
        val grosor = 4.dp.toPx()
        drawArc(
            color = colorPista,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
        drawArc(
            color = colorAcento,
            startAngle = angulo,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
    }
}
