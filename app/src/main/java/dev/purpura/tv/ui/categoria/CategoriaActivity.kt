package dev.purpura.tv.ui.categoria

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.datos.catalogo.CategoriaCatalogo
import dev.purpura.tv.datos.catalogo.PreferenciaIdiomaDirectos
import dev.purpura.tv.datos.helix.Categoria
import dev.purpura.tv.datos.modelo.Directo
import dev.purpura.tv.player.ReproductorActivity
import dev.purpura.tv.ui.avisos.AnfitrionAvisos
import dev.purpura.tv.ui.avisos.TarjetaAvisoDirecto
import dev.purpura.tv.ui.canal.CanalActivity
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorTamanoInterfazGuardado
import dev.purpura.tv.ui.comun.RitmoFlechas
import dev.purpura.tv.ui.comun.ignorarOkHastaNuevaPulsacion
import dev.purpura.tv.ui.explorar.ExplorarViewModel
import dev.purpura.tv.ui.explorar.PantallaCategoria
import dev.purpura.tv.ui.explorar.aCatalogo
import dev.purpura.tv.ui.theme.PurpuraTvTheme

/** Página de una categoría sobre la app: Atrás vuelve a la pantalla de la que se vino. */
class CategoriaActivity : ComponentActivity() {
    private lateinit var anfitrionAvisos: AnfitrionAvisos

    // La página del canal, abierta desde aquí, también puede pedir ir a Ajustes.
    private val lanzadorCanal = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { resultado ->
        if (CanalActivity.debeIrAAjustes(resultado.resultCode, resultado.data)) irAAjustes()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val categoria = categoriaDeExtras { intent?.getStringExtra(it) }?.aCatalogo()
        if (categoria == null) {
            finish()
            return
        }

        val app = application as PurpuraApp
        anfitrionAvisos = AnfitrionAvisos(
            avisos = app.vigilanteDirectos.avisos,
            onAbrir = ::abrirDirecto,
            alcance = lifecycleScope,
        )
        lifecycle.addObserver(anfitrionAvisos)

        setContent {
            PurpuraTvTheme {
                val avisoVisible by anfitrionAvisos.avisoVisible.collectAsState()
                ProveedorTamanoInterfazGuardado {
                    ProveedorDimensionesPantalla {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Contenido(app, categoria)
                            TarjetaAvisoDirecto(aviso = avisoVisible)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Contenido(app: PurpuraApp, categoria: CategoriaCatalogo) {
        val viewModel: ExplorarViewModel = viewModel(
            factory = ExplorarViewModel.factory(
                gestorSesion = app.gestorSesion,
                repositorio = app.repositorioCatalogo,
                preferenciaIdioma = PreferenciaIdiomaDirectos(app),
                categoriaPropia = categoria,
            ),
        )
        // La del ViewModel se completa con espectadores y etiquetas cuando llegan.
        val completa by viewModel.categoriaSeleccionada.collectAsState()
        PantallaCategoria(
            categoria = completa ?: categoria,
            viewModel = viewModel,
            focoInicial = remember { FocusRequester() },
            focoEnMenu = { false },
            onClickDirecto = ::abrirDirecto,
            onMantenerDirecto = { directo -> abrirCanal(directo.idCanal) },
            onIrAAjustes = ::irAAjustes,
            modifier = Modifier.ignorarOkHastaNuevaPulsacion(categoria.id),
        )
    }

    private fun abrirDirecto(directo: Directo) {
        startActivity(ReproductorActivity.intent(this, directo.login))
    }

    private fun abrirCanal(idCanal: String?) {
        val idLimpio = idCanal?.trim().orEmpty()
        if (idLimpio.isNotEmpty()) lanzadorCanal.launch(CanalActivity.intent(this, idLimpio))
    }

    private fun irAAjustes() {
        setResult(RESULT_OK, Intent().putExtra(CanalActivity.EXTRA_IR_A_AJUSTES, true))
        finish()
    }

    private val ritmoFlechas = RitmoFlechas()

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (ritmoFlechas.debeConsumir(event)) return true
        if (::anfitrionAvisos.isInitialized) {
            return anfitrionAvisos.despacharTecla(event) { super.dispatchKeyEvent(it) }
        }
        return super.dispatchKeyEvent(event)
    }

    companion object {
        /** El resultado se lee con [CanalActivity.debeIrAAjustes], como el de la página de un canal. */
        fun intent(context: Context, categoria: Categoria): Intent =
            Intent(context, CategoriaActivity::class.java).apply {
                extrasDeCategoria(categoria).forEach { (clave, valor) -> putExtra(clave, valor) }
            }
    }
}
