package dev.purpura.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.NavigationDrawer
import androidx.tv.material3.rememberDrawerState
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.player.ReproductorActivity
import dev.purpura.tv.ui.ajustes.PantallaAjustes
import dev.purpura.tv.ui.comun.PantallaProvisional
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.inicio.PantallaInicio
import dev.purpura.tv.ui.navegacion.Destino
import dev.purpura.tv.ui.navegacion.EstadoNavegacion
import dev.purpura.tv.ui.navegacion.MenuLateral
import dev.purpura.tv.ui.siguiendo.PantallaSiguiendo
import dev.purpura.tv.ui.siguiendo.SiguiendoViewModel

@Composable
fun AppPurpura(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val estadoNavegacion = remember { EstadoNavegacion() }
    var destinoActual by remember { mutableStateOf(estadoNavegacion.destinoActual) }
    var focoEnMenu by remember { mutableStateOf(false) }
    var solicitudFocoContenido by remember { mutableIntStateOf(0) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val focosPorDestino = remember { Destino.entries.associateWith { FocusRequester() } }
    val focoGrupoContenido = remember { FocusRequester() }
    val focoContenidoInicial = remember { FocusRequester() }

    LaunchedEffect(solicitudFocoContenido) {
        focoContenidoInicial.requestFocus()
    }

    BackHandler(enabled = estadoNavegacion.debeInterceptarAtras(focoEnMenu)) {
        val estabaEnMenu = focoEnMenu
        if (estadoNavegacion.atras(focoEnMenu = estabaEnMenu)) {
            val cambioDestino = destinoActual != estadoNavegacion.destinoActual
            destinoActual = estadoNavegacion.destinoActual
            if (estabaEnMenu && !cambioDestino) {
                focoGrupoContenido.requestFocus()
            } else {
                solicitudFocoContenido++
            }
        }
    }

    ProveedorDimensionesPantalla(modifier = modifier) {
        NavigationDrawer(
            modifier = Modifier.fillMaxSize(),
            drawerState = drawerState,
            drawerContent = {
                MenuLateral(
                    destinoActual = destinoActual,
                    focosPorDestino = focosPorDestino,
                    focoContenido = focoGrupoContenido,
                    onSeleccionarDestino = { destino ->
                        estadoNavegacion.ir(destino)
                        destinoActual = estadoNavegacion.destinoActual
                        solicitudFocoContenido++
                    },
                    onCambioFocoMenu = { tieneFoco ->
                        focoEnMenu = tieneFoco
                    },
                )
            },
        ) {
            key(destinoActual) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRequester(focoGrupoContenido)
                        .focusRestorer(focoContenidoInicial)
                        .focusGroup(),
                ) {
                    when (destinoActual) {
                        Destino.Inicio -> PantallaInicio(
                            focoInicial = focoContenidoInicial,
                            solicitarFocoAlIniciar = false,
                        )
                        Destino.Siguiendo -> {
                            val app = context.applicationContext as PurpuraApp
                            val viewModel: SiguiendoViewModel = viewModel(
                                factory = SiguiendoViewModel.factory(
                                    gestorSesion = app.gestorSesion,
                                    repositorio = app.repositorioDirectos,
                                ),
                            )
                            PantallaSiguiendo(
                                viewModel = viewModel,
                                focoInicial = focoContenidoInicial,
                                onClickDirecto = { directo ->
                                    context.startActivity(ReproductorActivity.intent(context, directo.login))
                                },
                                onIrAAjustes = {
                                    estadoNavegacion.ir(Destino.Ajustes)
                                    destinoActual = estadoNavegacion.destinoActual
                                    solicitudFocoContenido++
                                },
                            )
                        }
                        Destino.Ajustes -> PantallaAjustes(
                            gestorSesion = (context.applicationContext as PurpuraApp).gestorSesion,
                            focoInicial = focoContenidoInicial,
                        )
                        Destino.Explorar,
                        Destino.Buscar,
                        -> PantallaProvisional(
                            titulo = stringResource(destinoActual.tituloRes),
                            focoInicial = focoContenidoInicial,
                        )
                    }
                }
            }
        }
    }
}
