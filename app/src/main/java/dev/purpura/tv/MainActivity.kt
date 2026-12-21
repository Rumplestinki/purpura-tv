package dev.purpura.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.purpura.tv.ui.inicio.PantallaInicio
import dev.purpura.tv.ui.theme.PurpuraTvTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PurpuraTvTheme {
                PantallaInicio()
            }
        }
    }
}
