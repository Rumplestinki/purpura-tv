package dev.purpura.tv.ui.inicio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.Text
import dev.purpura.tv.R
import dev.purpura.tv.datos.progreso.ProgresoVod
import dev.purpura.tv.ui.comun.LocalDimensionesPantalla
import dev.purpura.tv.ui.comun.LocalRestauradorFoco
import dev.purpura.tv.ui.comun.RegistrarFilaFoco
import dev.purpura.tv.ui.comun.escalar
import dev.purpura.tv.ui.comun.ignorarOkHastaNuevaPulsacion
import dev.purpura.tv.ui.theme.AcentoPurpura
import dev.purpura.tv.ui.theme.FondoOled
import dev.purpura.tv.ui.theme.SuperficieOscura
import dev.purpura.tv.ui.theme.TextoClaro
import dev.purpura.tv.ui.theme.TextoSecundario

@Composable
internal fun FilaContinuarViendo(
    progresos: List<ProgresoVod>,
    onAbrirVod: (ProgresoVod) -> Unit,
    onAbrirOpciones: (ProgresoVod) -> Unit,
    habilitado: Boolean,
    modifier: Modifier = Modifier,
    focoPrimeraTarjeta: FocusRequester = remember { FocusRequester() },
    listState: LazyListState = rememberLazyListState(),
    focosTarjetas: MutableMap<String, FocusRequester> = remember { mutableMapOf() },
    onTarjetaEnfocada: (ProgresoVod) -> Unit = {},
    ultimoIdInicial: String? = null,
) {
    if (progresos.isEmpty()) return

    val dimensiones = LocalDimensionesPantalla.current
    var ultimoIdEnfocado by remember {
        mutableStateOf(ultimoIdInicial ?: progresos.first().idVod)
    }
    val restaurador = LocalRestauradorFoco.current
    val clavesVods = remember(progresos) { progresos.map { it.idVod } }
    RegistrarFilaFoco(
        fila = FilaInicio.CONTINUAR_VIENDO.name,
        orden = FilaInicio.CONTINUAR_VIENDO.ordinal,
        claves = clavesVods,
        foco = { id -> focosTarjetas[id] },
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensiones.margenHorizontal),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.inicio_titulo_continuar_viendo),
                color = TextoClaro,
                fontSize = (22f * dimensiones.escalaTitulos).sp,
                lineHeight = (28f * dimensiones.escalaTitulos).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.inicio_ayuda_continuar_viendo),
                color = TextoSecundario,
                fontSize = (14f * dimensiones.escalaTitulos).sp,
                lineHeight = (18f * dimensiones.escalaTitulos).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties {
                    onEnter = {
                        val destino = ultimoIdEnfocado.let { focosTarjetas[it] }
                            ?: ultimoIdInicial?.let { focosTarjetas[it] }
                            ?: focosTarjetas[progresos.first().idVod]
                            ?: focosTarjetas.values.firstOrNull()
                        destino?.requestFocus()
                    }
                }
                .focusGroup(),
            contentPadding = PaddingValues(
                horizontal = dimensiones.margenHorizontal,
                vertical = 12.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(dimensiones.separacionTarjetas),
        ) {
            itemsIndexed(
                items = progresos,
                key = { _, progreso -> progreso.idVod },
            ) { indice, progreso ->
                val focoTarjeta = remember(progreso.idVod, indice == 0, focoPrimeraTarjeta) {
                    if (indice == 0) focoPrimeraTarjeta else FocusRequester()
                }
                DisposableEffect(progreso.idVod, focoTarjeta) {
                    focosTarjetas[progreso.idVod] = focoTarjeta
                    onDispose {
                        if (focosTarjetas[progreso.idVod] === focoTarjeta) {
                            focosTarjetas.remove(progreso.idVod)
                        }
                    }
                }
                Box(
                    modifier = Modifier.onFocusChanged { estado ->
                        if (estado.hasFocus) {
                            ultimoIdEnfocado = progreso.idVod
                            restaurador?.recordar(FilaInicio.CONTINUAR_VIENDO.name, progreso.idVod, indice)
                            onTarjetaEnfocada(progreso)
                        }
                    },
                ) {
                    TarjetaContinuarViendo(
                        progreso = progreso,
                        onClick = { onAbrirVod(progreso) },
                        onAbrirOpciones = { onAbrirOpciones(progreso) },
                        habilitado = habilitado,
                        modifier = Modifier.focusRequester(focoTarjeta),
                    )
                }
            }
        }
    }
}

@Composable
internal fun DialogoQuitarDeLista(
    progreso: ProgresoVod,
    onConfirmarQuitar: () -> Unit,
    onCancelar: () -> Unit,
) {
    val dimensiones = LocalDimensionesPantalla.current
    val focoQuitar = remember { FocusRequester() }
    val formaPanel = RoundedCornerShape(16.dp)
    val anchoMaximo = (dimensiones.anchoPantalla * 0.52f).coerceIn(300.dp, 500.dp)

    LaunchedEffect(progreso.idVod) {
        withFrameNanos { }
        runCatching { focoQuitar.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FondoOled.copy(alpha = 0.72f))
            .padding(
                horizontal = dimensiones.margenHorizontal,
                vertical = dimensiones.margenVertical,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 260.dp, max = anchoMaximo)
                .background(SuperficieOscura, formaPanel)
                .border(BorderStroke(1.5.dp, AcentoPurpura.copy(alpha = 0.7f)), formaPanel)
                .ignorarOkHastaNuevaPulsacion(progreso.idVod)
                .padding(dimensiones.paddingPanel),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = stringResource(R.string.inicio_dialogo_quitar_titulo),
                color = TextoSecundario,
                fontSize = (13f * dimensiones.escalaTitulos).sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = progreso.titulo,
                color = TextoClaro,
                fontSize = (18f * dimensiones.escalaTitulos).sp,
                lineHeight = (23f * dimensiones.escalaTitulos).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (progreso.canal.isNotBlank()) {
                Text(
                    text = progreso.canal,
                    color = TextoSecundario,
                    fontSize = (14f * dimensiones.escalaTitulos).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onConfirmarQuitar,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focoQuitar)
                    .focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                        up = FocusRequester.Cancel
                    },
                colors = ButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    focusedContainerColor = MaterialTheme.colorScheme.secondary,
                    focusedContentColor = MaterialTheme.colorScheme.onSecondary,
                ),
                border = ButtonDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
                    ),
                ),
            ) {
                Text(
                    text = stringResource(R.string.inicio_opcion_quitar),
                    style = MaterialTheme.typography.labelLarge.escalar(dimensiones.escalaTitulos),
                )
            }
            OutlinedButton(
                onClick = onCancelar,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                    },
                border = OutlinedButtonDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.border),
                    ),
                ),
            ) {
                Text(
                    text = stringResource(R.string.inicio_opcion_cancelar),
                    style = MaterialTheme.typography.labelLarge.escalar(dimensiones.escalaTitulos),
                )
            }
        }
    }
}
