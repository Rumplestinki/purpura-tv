package dev.purpura.tv.ui.canal

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.purpura.tv.PurpuraApp
import dev.purpura.tv.R
import dev.purpura.tv.datos.canal.RepositorioCanal
import dev.purpura.tv.player.ReproductorActivity
import dev.purpura.tv.player.stream.OrigenStream
import dev.purpura.tv.ui.avisos.AnfitrionAvisos
import dev.purpura.tv.ui.avisos.TarjetaAvisoDirecto
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorTamanoInterfazGuardado
import dev.purpura.tv.ui.comun.RitmoFlechas
import dev.purpura.tv.ui.comun.ignorarOkHastaNuevaPulsacion
import dev.purpura.tv.ui.theme.PurpuraTvTheme

class CanalActivity : ComponentActivity() {
    private lateinit var anfitrionAvisos: AnfitrionAvisos

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val idCanal = intent?.getStringExtra(EXTRA_ID_CANAL)?.trim().orEmpty()
        if (idCanal.isEmpty()) {
            finish()
            return
        }

        val app = application as PurpuraApp
        anfitrionAvisos = AnfitrionAvisos(
            avisos = app.vigilanteDirectos.avisos,
            onAbrir = { directo ->
                startActivity(ReproductorActivity.intent(this, directo.login))
            },
            alcance = lifecycleScope,
        )
        lifecycle.addObserver(anfitrionAvisos)

        setContent {
            PurpuraTvTheme {
                val avisoVisible by anfitrionAvisos.avisoVisible.collectAsState()
                val repositorioCanal = remember(app) {
                    RepositorioCanal(
                        gestorSesion = app.gestorSesion,
                        clienteHelix = app.clienteHelix,
                        mensajeErrorPerfil = app.getString(R.string.canal_error_perfil),
                        mensajeErrorVods = app.getString(R.string.canal_error_videos),
                        mensajeErrorClips = app.getString(R.string.canal_error_clips),
                        mensajeLimiteExcedido = app.getString(R.string.canal_error_limite),
                    )
                }
                val viewModel: CanalViewModel = viewModel(
                    key = "canal_$idCanal",
                    factory = CanalViewModel.factory(
                        idCanal = idCanal,
                        gestorSesion = app.gestorSesion,
                        repositorio = repositorioCanal,
                    ),
                )

                ProveedorTamanoInterfazGuardado {
                    ProveedorDimensionesPantalla {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // Al abrirse con OK largo el dedo sigue pulsando OK: evitamos disparar «Ver directo».
                            PantallaCanal(
                                viewModel = viewModel,
                                modifier = Modifier.ignorarOkHastaNuevaPulsacion(idCanal),
                                onVerDirecto = { login ->
                                    startActivity(ReproductorActivity.intent(this@CanalActivity, login))
                                },
                                onVerVod = { vod ->
                                    val perfilCargado = (viewModel.estado.value.perfil as? EstadoPerfilCanal.Cargado)?.perfil
                                    val nombreCanal = perfilCargado?.nombreVisible?.ifBlank { perfilCargado.login }.orEmpty()
                                    startActivity(
                                        ReproductorActivity.intent(
                                            context = this@CanalActivity,
                                            origen = OrigenStream.Vod(vod.id),
                                            titulo = vod.titulo,
                                            canal = nombreCanal,
                                            miniaturaUrl = vod.miniaturaUrl,
                                        ),
                                    )
                                },
                                onVerClip = { clip ->
                                    startActivity(
                                        ReproductorActivity.intent(
                                            context = this@CanalActivity,
                                            origen = OrigenStream.Clip(clip.id),
                                            titulo = clip.titulo,
                                        ),
                                    )
                                },
                                onIrAAjustes = {
                                    setResult(
                                        RESULT_OK,
                                        Intent().putExtra(EXTRA_IR_A_AJUSTES, true),
                                    )
                                    finish()
                                },
                            )
                            TarjetaAvisoDirecto(aviso = avisoVisible)
                        }
                    }
                }
            }
        }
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
        const val EXTRA_ID_CANAL = "id_canal"
        const val EXTRA_IR_A_AJUSTES = "ir_a_ajustes"

        fun intent(context: Context, idCanal: String): Intent =
            Intent(context, CanalActivity::class.java)
                .putExtra(EXTRA_ID_CANAL, idCanal)

        fun debeIrAAjustes(resultCode: Int, data: Intent?): Boolean =
            resultCode == Activity.RESULT_OK && data?.getBooleanExtra(EXTRA_IR_A_AJUSTES, false) == true
    }
}
