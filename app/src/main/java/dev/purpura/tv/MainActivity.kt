package dev.purpura.tv

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import dev.purpura.tv.player.ReproductorActivity
import dev.purpura.tv.ui.AppPurpura
import dev.purpura.tv.ui.avisos.AnfitrionAvisos
import dev.purpura.tv.ui.avisos.TarjetaAvisoDirecto
import dev.purpura.tv.ui.comun.ProveedorDimensionesPantalla
import dev.purpura.tv.ui.comun.ProveedorTamanoInterfazGuardado
import dev.purpura.tv.ui.comun.RitmoFlechas
import dev.purpura.tv.ui.theme.PurpuraTvTheme

class MainActivity : ComponentActivity() {
    private lateinit var anfitrionAvisos: AnfitrionAvisos

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                ProveedorTamanoInterfazGuardado {
                    ProveedorDimensionesPantalla {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AppPurpura()
                            TarjetaAvisoDirecto(aviso = avisoVisible)
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as PurpuraApp).comprobarActualizacionEnSegundoPlano()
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
}
