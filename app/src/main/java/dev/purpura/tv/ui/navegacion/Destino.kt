package dev.purpura.tv.ui.navegacion

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dev.purpura.tv.R

enum class Destino(
    @param:StringRes @get:StringRes val tituloRes: Int,
    @param:DrawableRes @get:DrawableRes val iconoRes: Int,
) {
    Inicio(R.string.nav_inicio, R.drawable.ic_nav_inicio),
    Siguiendo(R.string.nav_siguiendo, R.drawable.ic_nav_siguiendo),
    Explorar(R.string.nav_explorar, R.drawable.ic_nav_explorar),
    Buscar(R.string.nav_buscar, R.drawable.ic_nav_buscar),
    Ajustes(R.string.nav_ajustes, R.drawable.ic_nav_ajustes),
}

data class DestinoCanal(
    val idCanal: String,
)
